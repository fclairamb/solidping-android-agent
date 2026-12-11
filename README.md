# SolidPing Android agent

Runs a [SolidPing](https://github.com/fclairamb/solidping) private-location agent on an Android
device, so an old phone becomes a monitoring probe: home Wi-Fi, a 4G network, a second ISP, an
IPv6-only carrier.

The app wraps the regular `solidping` binary in agent mode (`SP_NODE_ROLE=agent`) and keeps it
running from a foreground service. No root needed, ICMP included.

Status: early. The plan is in [`specs/done/2026/12/2026-12-08-01-android-agent-app.md`](specs/done/2026/12/2026-12-08-01-android-agent-app.md).

## Use

1. In the SolidPing dashboard, create a private location and copy its enrollment token (`spe_...`).
2. Install the APK, enter the token, press "Start agent". For a server other than solidping.io,
   set its URL first in ⋮ → Settings.
3. Disable battery optimisation when asked, and keep the phone plugged in.

The agent is stopped from ⋮ → Stop agent. ⋮ → Settings holds the server URL, the agent name, the
log level (`SP_LOG_LEVEL`) and the max idle delay (`SP_AGENT_MAX_IDLE`). Shaking the phone opens a
bug report (screenshot, comment, logs), sent to the server's bug report API when it offers one,
by email to support@solidping.io otherwise.

## Build

Needs Go, a JDK 25, the Android SDK and NDK.

```bash
make apk                          # clones solidping at SOLIDPING_VERSION, builds arm64 and x86_64, then the APK
make apk SOLIDPING_SRC=../solidping ABIS=arm64-v8a   # faster: local checkout, one ABI
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Release

release-please keeps a `chore(release): vX.Y.Z` pull request open with the changelog and the new
`appVersion` in `gradle.properties`. Merging it tags `vX.Y.Z`, and the tag starts
`.github/workflows/release.yml`: it builds the signed bundle, uploads it to the Google Play internal
testing and closed testing (alpha) tracks with the changelog as release notes, and attaches the APK to the GitHub release.
PR titles are conventional commits (`feat:`, `fix:`...): they decide the next version.
Repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` (the upload key), `PLAY_SERVICE_ACCOUNT_JSON`, and
`CI_PAT` (release-please's token: a tag pushed with `GITHUB_TOKEN` would not start the release).
