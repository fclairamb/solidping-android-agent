#!/usr/bin/env bash
# End-to-end test: a SolidPing server in test mode on the host, the debug APK on an emulator.
# The agent enrolls into a private region and must run its checks: HTTP by hostname (DNS through
# the cgo resolver), HTTP to the host, ICMP (unprivileged ping socket).
#
# Needs: a server on localhost:4000 (SP_RUNMODE=test), a booted emulator on adb, APK in $1.
set -euo pipefail

APK=${1:?usage: e2e.sh app-debug.apk}
API=${SOLIDPING_TEST_URL:-http://localhost:4000}
# What the emulator sees as the host's loopback.
AGENT_SERVER_URL=${AGENT_SERVER_URL:-http://10.0.2.2:4000}
ORG=test
REGION=phone
DEADLINE_SECONDS=${DEADLINE_SECONDS:-300}
# ICMP is informational: once the required checks have answered, wait this long for it at most.
# Where it works (API 29, 34) it answers in the same 20 s cycle as HTTP. On API 24 no ICMP result
# ever arrives (most likely no ping socket for apps there), and waiting the full deadline for it
# made that job 5 minutes slower than the others, which read as a hang.
ICMP_GRACE_SECONDS=${ICMP_GRACE_SECONDS:-45}
# The store screenshots show it: CI sets a realistic one where it captures them.
AGENT_NAME=${AGENT_NAME:-e2e-emulator}

log() { echo "== $*" >&2; }

api() { # api METHOD PATH [JSON]
  curl -fsS -X "$1" "$API$2" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' ${3:+-d "$3"}
}

log "login"
TOKEN=$(curl -fsS -X POST "$API/api/v1/auth/login" -H 'Content-Type: application/json' \
  -d "{\"org\":\"$ORG\",\"email\":\"test@test.com\",\"password\":\"test\"}" | jq -r .accessToken)
test -n "$TOKEN" && test "$TOKEN" != null

log "private region @$REGION and enrollment token"
api POST "/api/v1/orgs/$ORG/private-regions" "{\"slug\":\"$REGION\",\"name\":\"Phone\"}" >/dev/null
ENROLL=$(api POST "/api/v1/orgs/$ORG/agent-enrollment-tokens" "{\"regionSlug\":\"$REGION\"}" | jq -r .token)
case "$ENROLL" in spe_*) ;; *) echo "no enrollment token: $ENROLL"; exit 1 ;; esac

log "install and start the app"
# sys.boot_completed=1 does not mean the package manager answers yet: an install right after
# boot can fail with "Failure calling service package: Broken pipe". Wait for it, then retry.
# Every adb call gets a timeout: on the API 24 image an install has hung once with no output
# until the job's 40-minute limit cancelled it. A hung call is killed and retried instead.
for _ in $(seq 60); do
  timeout 10 adb shell pm path android 2>/dev/null | grep -q '^package:' && break
  sleep 2
done
for attempt in 1 2 3; do
  timeout 180 adb install -r "$APK" && break
  [ "$attempt" = 3 ] && exit 1
  log "install failed or timed out (attempt $attempt), retrying"
  timeout 30 adb reconnect offline >/dev/null 2>&1 || true
  timeout 120 adb wait-for-device || true
  sleep 10
done
timeout 30 adb shell pm grant io.solidping.agent android.permission.POST_NOTIFICATIONS 2>/dev/null || true
timeout 30 adb logcat -c
adb logcat -v time -s SolidPingAgent:V > agent-logcat.txt &
LOGCAT_PID=$!
trap 'kill $LOGCAT_PID 2>/dev/null || true' EXIT
timeout 120 adb shell am start -W -n io.solidping.agent/.MainActivity \
  --es serverUrl "$AGENT_SERVER_URL" --es token "$ENROLL" --es name "$(printf %s "$AGENT_NAME" | sed 's/ /\\ /g')" --ez start true

log "wait for the agent to enroll"
for _ in $(seq 60); do
  N=$(api GET "/api/v1/orgs/$ORG/agents" | jq --arg n "$AGENT_NAME" '[.data[]? | select(.name == $n)] | length')
  [ "$N" -ge 1 ] && break
  sleep 5
done
api GET "/api/v1/orgs/$ORG/agents" | jq --arg n "$AGENT_NAME" '.data[]? | select(.name == $n)'
[ "${N:-0}" -ge 1 ] || { echo "agent did not enroll"; cat agent-logcat.txt; exit 1; }

# A private-region-only check needs an enrolled agent to seal to: create the checks now.
create_check() { # name type config
  api POST "/api/v1/orgs/$ORG/checks" \
    "{\"name\":\"$1\",\"type\":\"$2\",\"config\":$3,\"regions\":[\"@$REGION\"],\"period\":\"00:00:20\"}" | jq -r .uid
}
declare -A CHECKS
CHECKS[http-dns]=$(create_check "e2e http by hostname" http '{"url":"https://www.google.com/"}')
CHECKS[http-host]=$(create_check "e2e http to host" http "{\"url\":\"$AGENT_SERVER_URL/api/mgmt/health\"}")
CHECKS[icmp]=$(create_check "e2e icmp" icmp '{"host":"10.0.2.2"}')
for k in "${!CHECKS[@]}"; do log "check $k = ${CHECKS[$k]}"; done

log "wait for results from @$REGION"
declare -A STATUS
end=$((SECONDS + DEADLINE_SECONDS))
while [ $SECONDS -lt $end ]; do
  pending=0
  for k in "${!CHECKS[@]}"; do
    [ -n "${STATUS[$k]:-}" ] && continue
    # "created" is the placeholder written when the check is scheduled: wait for a real run.
    r=$(api GET "/api/v1/orgs/$ORG/results?checkUid=${CHECKS[$k]}&limit=5" \
      | jq -c '[.data[]? | select(.status != "created")][0] // empty')
    if [ -n "$r" ]; then STATUS[$k]=$(jq -r .status <<<"$r"); log "$k: $r"; else pending=1; fi
  done
  [ $pending -eq 0 ] && break
  # Only ICMP left: shorten the deadline to the grace period, once.
  if [ -n "${STATUS[http-dns]:-}" ] && [ -n "${STATUS[http-host]:-}" ] && [ -z "${icmp_grace:-}" ]; then
    icmp_grace=1
    end=$((SECONDS + ICMP_GRACE_SECONDS < end ? SECONDS + ICMP_GRACE_SECONDS : end))
    log "required checks answered, waiting ${ICMP_GRACE_SECONDS}s at most for icmp"
  fi
  sleep 10
done

log "agent log"
cat agent-logcat.txt

fail=0
for k in http-dns http-host; do
  case "${STATUS[$k]:-none}" in up|UP) log "$k: up" ;; *) log "FAIL $k: ${STATUS[$k]:-no result}"; fail=1 ;; esac
done
# The app's own health probe (cleartext to 127.0.0.1) must see the agent connected.
if grep -q "health: connected" agent-logcat.txt; then log "app health probe: connected"; else log "FAIL app health probe never saw the agent connected"; fail=1; fi
# ICMP from the emulator depends on the emulator's user-mode network: reported, not required.
log "icmp: ${STATUS[icmp]:-no result} (informational)"
if [ $fail -eq 0 ] && [ "${STORE_CAPTURE:-}" = 1 ]; then
  "$(dirname "$0")/store-capture.sh" store-capture || log "store capture failed (informational)"
fi
exit $fail
