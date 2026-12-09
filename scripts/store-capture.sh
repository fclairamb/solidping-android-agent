#!/usr/bin/env bash
# Store screenshots and the foreground-service demo video, from the emulator of an e2e run whose
# agent is running and connected. Output: store-capture/*.png and store-capture/fgs-demo.mp4.
set -euo pipefail

OUT=${1:-store-capture}
mkdir -p "$OUT"
log() { echo "== capture: $*" >&2; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; log "$1.png"; }

# A clean status bar: fixed clock, full battery and signal, no notification icons.
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
demo enter
demo clock -e hhmm 0930
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e mobile hide
demo notifications -e visible false

# Screen size, for the swipes: "Physical size: 1080x2400".
read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
log "screen ${W}x${H}"

log "video"
adb shell screenrecord --time-limit 60 /sdcard/fgs-demo.mp4 &
REC=$!
sleep 1
# The app, agent running: status, settings and the stop button.
adb shell am start -W -n io.solidping.agent/.MainActivity >/dev/null
shot 01-agent-running 4
# Leave the app: the agent keeps running, its notification says so.
adb shell input keyevent KEYCODE_HOME
sleep 3
adb shell cmd statusbar expand-notifications
shot 02-notification 3
adb shell cmd statusbar collapse
sleep 2
# Back in the app, scrolled to the agent's log.
adb shell am start -W -n io.solidping.agent/.MainActivity >/dev/null
sleep 2
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 8)) 300
shot 03-agent-log 3
adb shell input swipe $((W / 2)) $((H / 8)) $((W / 2)) $((H * 3 / 4)) 300
sleep 3
adb shell pkill -INT screenrecord || true
wait $REC || true
sleep 2
adb pull /sdcard/fgs-demo.mp4 "$OUT/fgs-demo.mp4" >/dev/null

# Review shots (not store assets): the overflow menu, the reset confirmation and the setup form
# it brings back. They come last because the reset ends the agent's identity.
tap_text() { # tap the centre of the first node whose text or description is $1 (any case)
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  local b
  b=$(adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -iE "(text|content-desc)=\"$1\"" | head -1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
  [ -n "$b" ] || { log "no \"$1\" on screen"; return 1; }
  read -r x1 y1 x2 y2 <<<"$b"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
mkdir -p "$OUT/review"
tap_text "More options"
shot review/04-menu 2
tap_text "Reset identity"
shot review/05-reset-confirm 2
tap_text "Reset"
shot review/06-setup-form 2
tap_text "Custom server URL"
tap_text "Custom agent name"
shot review/07-setup-form-custom 2

demo exit
ls -lR "$OUT"
