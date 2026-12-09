# AGENTS.md

Agent instructions for every coding agent. `CLAUDE.md` is a one-line `@AGENTS.md` stub: edit this file.

Android app that runs a SolidPing private-location agent (`../solidping`, `SP_NODE_ROLE=agent`)
on a phone. The plan, its reasons and the open questions: `specs/done/2026/12/2026-12-08-01-android-agent-app.md`.

## Rules

- The app wraps the unmodified `solidping` binary. Never reimplement the agent protocol in Kotlin:
  a missing behaviour is a change in `../solidping`.
- The binary ships as `app/src/main/jniLibs/<abi>/libsolidping.so`, built by `make agent`, never
  committed. It runs from `nativeLibraryDir` (the only executable location on API 29+).
- Build it with cgo through the NDK: the pure-Go resolver cannot resolve names on Android.
- `agent-keys.json` is a private key: app-private storage, excluded from backups, never logged.
- Self-update stays off (`SP_AGENT_SELF_UPDATE=false`, `SP_AGENT_IGNORE_VERSION_DRIFT=true`):
  a new SolidPing version is a new APK. `SOLIDPING_VERSION` in `Makefile` is the version embedded.
- Kotlin with Android views, no Compose, no new dependency without a reason. minSdk 24 (Play automatic protection needs 24).
- Never name a real company: use `acme`. PR titles are conventional commits.

## Commands

- `make agent`: clone solidping at `SOLIDPING_VERSION` (or reuse `SOLIDPING_SRC=../solidping`) and
  build the binaries of every ABI (`ABIS=arm64-v8a` for one). Needs Go and `ANDROID_NDK_HOME`.
- `make apk`: `make agent`, then `./gradlew assembleDebug`.
- `make release`: signed AAB and APK, with the upload key from `ANDROID_KEYSTORE_*`.
- Releasing: merge the `chore(release): vX.Y.Z` PR of release-please (`release-please.yml`, with
  `CI_PAT`). It bumps `appVersion` in `gradle.properties` (versionName; versionCode is derived) and
  tags `vX.Y.Z`; the tag starts `release.yml`, which uploads the AAB to Google Play (internal and
  closed `alpha` tracks, `PLAY_TRACKS`; release notes from `CHANGELOG.md` by `scripts/whatsnew.py`)
  and attaches the APK to the release. Own semver, not the SolidPing version: never set it by hand.
- Install and watch: `adb install -r app/build/outputs/apk/debug/app-debug.apk`, `adb logcat`.
