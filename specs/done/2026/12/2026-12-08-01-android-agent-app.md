# Android agent app

Status: implemented (first version). Milestones 2-4 (real-device run, signed release) and the solidping changes remain follow-ups.

## Goal

Turn an Android device, typically an old phone sitting in a drawer, into a SolidPing
**private-location agent** (a "deported agent" in the server's wiki). It runs the checks of one
private region (`@<region>`) from wherever the phone is: a home Wi-Fi, a shop, a 4G network, a
second ISP. That gives cheap extra vantage points and lets us test scenarios that a server in a
data centre cannot: flaky Wi-Fi, mobile networks, captive portals, NAT, IPv6-only carriers,
networks that go away and come back.

Non-goals for the first version: a Play Store release, a full dashboard in the app, running a
SolidPing *server* on the phone, root-only features.

## What the agent already is (solidping v0.65.0)

The agent is not a separate program: it is the normal `solidping` binary started with
`SP_NODE_ROLE=agent` (`server/internal/agentmode`, wiki `features/deported-agents.md`).

- Outbound-only WebSocket to `GET /api/v1/agent/ws`. No inbound port, no database, no HTTP
  server except a loopback health listener (`GET /api/mgmt/health` on `127.0.0.1:<port of
  SP_SERVER_LISTEN>`, 200 when connected, 503 when not).
- Enrollment once with a one-shot `SP_AGENT_ENROLLMENT_TOKEN` (`spe_...`). The agent generates an
  Ed25519 identity and an X25519/age key locally and writes them to `SP_AGENT_KEYS_FILE` (0600).
  After that every connection is signed; the token is never needed again.
- Pull model: the agent claims jobs, runs them, posts results; keepalive and reconnect with
  backoff are built in. A restart frees leases thanks to the boot ID.
- Reports capabilities (`ipv4`, `ipv6`, `icmp`, `check-type-*`) and its version.
- Self-update (`SP_AGENT_SELF_UPDATE`) and restart-to-upgrade (`SP_AGENT_IGNORE_VERSION_DRIFT`).

So the app does not need any protocol work: it needs to run that process reliably and give it
the right environment.

### Verified: it cross-compiles

`CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build -trimpath -ldflags "-s -w" .` in
`solidping/server` builds as is (2m40s cold). The result is a PIE for `/system/bin/linker64`.
Sizes, stripped: **194 MB** for the full binary, **136 MB** for a `main` that only calls
`agentmode.Run` (it still pulls `internal/db`, bun, chromedp, the SQL Server driver, ...).
Compressed in the APK this is around 40 to 50 MB per ABI. Fine for a first version, worth
slimming later (see "Changes in solidping").

## Approach: packaged binary vs gomobile

### A. Packaged binary run from a foreground service (chosen)

Ship the agent as `app/src/main/jniLibs/<abi>/libsolidping.so`. Android extracts native
libraries to `applicationInfo.nativeLibraryDir`, which is the only place an app targeting API 29+
may execute a file from (W^X: files downloaded into the app's data directory can no longer be
`exec`ed). The `lib*.so` name is just what makes the packager include it; it is an ordinary
executable. `android:extractNativeLibs="true"` (or `packaging.jniLibs.useLegacyPackaging = true`)
keeps it extracted on disk.

A foreground service starts it with `ProcessBuilder`, passes the configuration as environment
variables, reads its stdout/stderr into a ring buffer for the UI, polls the loopback health
endpoint for the notification, and restarts it with backoff when it exits.

Why this one:
- Zero change to the agent code path: the phone runs exactly what Docker and systemd run.
- Process isolation: a Go panic or OOM kills the child, not the app; the service restarts it.
- Clean stop: `Process.destroy()` sends SIGTERM, which `agentmode` already handles.
- Upgrading SolidPing is rebuilding the APK against a new tag. No Go/Kotlin API to keep in sync.
- Same pattern as Syncthing-Android and Termux, well trodden.

### B. gomobile library (rejected for now)

`gomobile bind` would expose an `agent.Start(config)` / `Stop()` API compiled into an `.aar`.

- Needs a new Go package with a gomobile-friendly API (only basic types cross the boundary),
  living in `solidping` or wrapping its `internal/` packages, which Go forbids outside the module.
  So it requires a public entry point in `solidping` first.
- The Go runtime lives inside the app process: a panic kills the app, the runtime cannot be
  restarted without restarting the process, and `os.Exit` paths (the upgrade path returns and
  the CLI exits) would kill the app.
- Signals and stdout logging need rewiring.
- Gains: one process, slightly less memory, direct status callbacks instead of polling.

Revisit only if the separate process proves to be a problem (memory on very old devices).

## Android constraints

### Keeping the process alive

| Problem | Mitigation |
|---|---|
| Background services are killed within a minute | Foreground service with a permanent notification. |
| Android 14+ requires a foreground service type | `specialUse` with a `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` explanation. `dataSync` is capped at 6 h per day on Android 15, so it does not fit. `specialUse` needs a justification at Play review, irrelevant for sideloading. |
| Doze cuts network access and defers wakeups when the screen is off | Ask for the battery-optimisation exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`); hold a partial `WakeLock` while the agent runs. A plugged-in phone never enters deep Doze, which is the expected setup. |
| Wi-Fi radio sleeps with the screen off | Hold a `WifiLock` (`WIFI_MODE_FULL_LOW_LATENCY` on API 29+, `FULL_HIGH_PERF` before). |
| Reboot | `BOOT_COMPLETED` receiver restarts the service when it was enabled. Allowed for `specialUse` on Android 15 (unlike `dataSync`). |
| OEM task killers (Xiaomi, Huawei, Samsung, ...) | Not solvable in code. The app only asks for the battery-optimisation exemption (the dontkillmyapp.com link was dropped after the first field test). |
| Notification permission (Android 13+) | Request `POST_NOTIFICATIONS`; the service still runs without it, only the notification is hidden. |

Battery and heat: an always-on phone should stay plugged in. Many old phones swell when kept at
100 %. The app should recommend a charge limiter (built in on recent Samsung/Pixel) and show the
battery temperature and level in its status screen; a later version can report them as agent
metadata.

### Networking

- **DNS is the one real blocker of a pure Go build.** With `CGO_ENABLED=0`, Go's resolver reads
  `/etc/resolv.conf`, which does not exist on Android, and falls back to `127.0.0.1:53`. Go's own
  source says it (`net/conf.go`: "DNS requests don't work on Android, so prefer the cgo
  resolver", issue golang/go#10714). Two fixes, the first one is the plan:
  1. Build with cgo through the NDK (`CC=aarch64-linux-android24-clang`). Lookups then go to
     bionic's `getaddrinfo`, which follows the system resolver, Private DNS, VPNs and per-network
     DNS. Cost: an NDK in the build, and `mattn/go-sqlite3` gets compiled in C (solidping's
     `sqlitedriver` picks it with cgo on platforms modernc does not list, android included; the
     agent never opens a database, so this only costs build time).
  2. Pure-Go fallback, if the NDK build ever gets in the way: the app reads the active
     network's DNS servers (`ConnectivityManager.getLinkProperties(network).dnsServers`) and passes
     them as `SP_AGENT_DNS_SERVERS`; the agent installs a `net.DefaultResolver` with a `Dial` that
     targets them. Needs a small change in solidping.
- **The `dns` check type** reads `/etc/resolv.conf` to find "the system resolvers" when a check
  sets no server (`checkdns/checker.go`). On Android it must fall back to something: the same
  `SP_AGENT_DNS_SERVERS`, or the cgo resolver.
- **ICMP** works without root: Android sets `net.ipv4.ping_group_range` so that apps can open
  unprivileged `SOCK_DGRAM`/`IPPROTO_ICMP` sockets, which is exactly the `udp4`/`udp6` path
  `checkicmp` tries first (`capability.go`, `burst.go`). Raw sockets stay unavailable, which only
  matters for the fallback. The agent's `icmp` capability probe will report it correctly. To be
  confirmed on a real device (some old vendor kernels shipped with a closed range).
- TLS roots: Go already reads `/system/etc/security/cacerts` and the user CA folder on Android.
- Time zones: Go has Android tzdata support built in.
- `os.Hostname()` returns `localhost` on Android 10+: the app always sets `SP_AGENT_NAME`
  (default `<manufacturer> <model>`).
- Network changes (Wi-Fi to 4G): the WebSocket drops and the agent's backoff reconnects. The app
  can also restart the agent on `ConnectivityManager` network changes to cut the gap, and the
  boot ID frees the leases immediately.
- IPv6: reported by the agent's own egress probe, nothing to do. Mobile carriers make this a nice
  test bed for IPv6-only (464XLAT) networks.

### Check types on a phone

Everything network-only works: HTTP, TCP, UDP, DNS, ICMP, SSL, SMTP/IMAP/POP3, SSH, databases,
MQTT, WebSocket, ... The ones that need a local resource will fail and should not be scheduled on
a phone region: `browser` (needs a Chrome CDP endpoint), `docker`, `systemd`, `kubernetes`.
The agent already reports `check-type-*` capabilities filtered by activation gates; an Android
build should gate those types off so the dashboard marks them as not runnable in the region.

### Storage and identity

- `SP_AGENT_KEYS_FILE=<filesDir>/agent-keys.json`: app-private storage, excluded from cloud
  backup (`dataExtractionRules`/`fullBackupContent`) because it is the agent's private key.
- The enrollment token is kept only until the first successful start that wrote the keys file,
  then wiped from preferences.
- "Reset agent" deletes the keys file; the user revokes the old agent in the dashboard.

### Updates

- `SP_AGENT_SELF_UPDATE=false`: a downloaded binary cannot be executed from app storage, so
  self-update is impossible by design.
- `SP_AGENT_IGNORE_VERSION_DRIFT=true`: restarting the process runs the same binary, so an
  `upgrade` frame must not make the agent exit for nothing.
- New SolidPing version = new APK. The app's versionName carries the SolidPing version it embeds
  (`0.65.0-1`). Distribution, in order: GitHub releases (installable with Obtainium), then
  F-Droid if it goes public. Play Store last: `specialUse` review and the 40+ MB of native code.

## Configuration passed to the agent

| Variable | Value |
|---|---|
| `SP_NODE_ROLE` | `agent` |
| `SP_AGENT_SERVER_URL` | from the setup screen (default `https://solidping.io`) |
| `SP_AGENT_ENROLLMENT_TOKEN` | from the setup screen, first start only |
| `SP_AGENT_KEYS_FILE` | `<filesDir>/agent-keys.json` |
| `SP_AGENT_NAME` | from the setup screen, default `<manufacturer> <model>` |
| `SP_AGENT_SELF_UPDATE` | `false` |
| `SP_AGENT_IGNORE_VERSION_DRIFT` | `true` |
| `SP_SERVER_LISTEN` | `127.0.0.1:47800`, the loopback health endpoint the app polls |
| `SP_AGENT_WRAPPER_NAME`, `SP_AGENT_WRAPPER_VERSION` | `android` and the app's `versionName`, shown on the agents pages (solidping spec 2026-12-09-02) |
| `SP_AGENT_OS_NAME` | `Android <release> (API <sdk>)`: the binary cannot read it (no `/etc/os-release`) |
| `HOME`, `TMPDIR` | `filesDir`, `cacheDir` (Go's `os.UserCacheDir` and temp files) |

Later: a QR code on the dashboard's "add agent" page carrying the server URL and token, scanned
by the app. That is the nicest enrollment on a phone and needs a small dash0 change.

## The app (first version)

- One activity: server URL, enrollment token, agent name, start/stop switch, status (process
  state, health, uptime, restarts), the last 200 log lines, and the battery-optimisation and
  OEM-killer hints.
- `AgentService`: foreground service, starts the binary, wake lock + Wi-Fi lock, log ring
  buffer, health polling every 10 s into the notification text, restart with exponential backoff
  (5 s to 5 min) when the process exits, `START_STICKY`.
- `BootReceiver`: restarts the service after a reboot when it was running.
- Kotlin, Android views (no Compose: smaller, faster to build, plenty for one screen).
- minSdk 24 (Android 7: Play automatic protection refuses a bundle below 24; covers practically
  every phone still in a drawer), targetSdk 36.
- ABIs: `arm64-v8a`, and `x86_64` for the emulator. `armeabi-v7a` (32-bit phones, common among
  old ones) does not compile today, see "Changes in solidping".

## Build

`make agent` checks out `fclairamb/solidping` at `SOLIDPING_VERSION` (or uses `SOLIDPING_SRC`, e.g.
`../solidping`), builds `server/` with the NDK clang of each ABI and writes
`app/src/main/jniLibs/<abi>/libsolidping.so`. `make apk` runs Gradle. CI (`.github/workflows/ci.yml`)
does both on `ubuntu-latest`, whose image ships the Android SDK and NDK, and uploads the debug
APK as an artifact.

## Changes in solidping

None is needed to start (the scaffold runs the binary of v0.65.0 as is, with the cgo build fixing
DNS). Worth doing, in order:

1. **DNS without cgo** (`SP_AGENT_DNS_SERVERS`, and the `dns` check's system-resolver fallback),
   only if the NDK build is dropped. Small.
2. **Gate host-local check types on Android**: `browser` without a CDP URL, `docker`, `systemd`,
   `kubernetes` should not report `check-type-*` when `runtime.GOOS == "android"`. Small.
3. **A lean agent build**: a `cmd/solidping-agent` (or a build tag) that links only `agentmode`
   and the checkers, without `internal/db`, handlers, the embedded dash0/status0 and the AI code.
   136 MB today for an agent-only `main`, because `agentmode` still reaches `internal/db` through
   shared packages; untangling those imports benefits Docker agents too. Medium.
4. **Runtime environment `android`** in `runtimeenv`, reported with the version, so the dashboard
   can show "Android 11, Pixel 3" next to the agent and the server never asks it to self-update.
   Small.
5. **32-bit builds** (`armeabi-v7a`, i.e. many phones from before 2017): solidping does not
   compile for `GOARCH=arm` (checked in CI on 2026-12-08). Untyped constants overflow `int` in
   `third_party/grdp/plugin/channel.go` (ours), in `github.com/sijms/go-ora/v3` `types/interval.go`
   and in `github.com/fclairamb/vortex-go` `writer.go` (ours too). Two of the three are our code;
   go-ora needs an upstream fix or a build tag that drops the Oracle checker on 32-bit. Small to
   medium, and it would fix 32-bit Linux (Raspberry Pi OS 32-bit) at the same time.
6. **QR-code enrollment** in dash0's private-locations page. Small.
7. Optional device metadata (battery level, charging, temperature, network type) sent as agent
   capabilities or labels, to filter or explain results from phones. Medium.

## Test scenarios this enables

- Same check from home Wi-Fi and from 4G: tells an ISP problem from a service problem.
- Unplugging the router, switching to airplane mode: exercises reconnect, lease freeing, and how
  incidents behave when a private location disappears.
- IPv6-only carrier (464XLAT/NAT64): real-world IPv6 egress.
- Captive portal / hotel Wi-Fi: HTTP checks behind interception.
- Low-end hardware: memory and CPU floor of the agent (an old 2 GB phone).

## Milestones

1. Scaffold builds in CI and produces an APK (this PR).
2. Run on a real device against the dev instance: enroll, run HTTP/TCP/ICMP/DNS checks, survive
   screen-off for a night on charge, survive a reboot.
3. Fix what step 2 finds; decide on the solidping changes above.
4. GitHub release with a signed APK; docs page in solidping's private-locations doc.
