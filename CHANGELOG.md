# Changelog

## [0.8.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.7.0...v0.8.0) (2026-12-19)


### Features

* **deps:** update dependency fclairamb/solidping to v0.71.0 ([#41](https://github.com/fclairamb/solidping-android-agent/issues/41)) ([f0a3b3a](https://github.com/fclairamb/solidping-android-agent/commit/f0a3b3a53d7319f2143e66a13766ee3b89792d11))
* **deps:** update dependency fclairamb/solidping to v0.72.0 ([#43](https://github.com/fclairamb/solidping-android-agent/issues/43)) ([f019d80](https://github.com/fclairamb/solidping-android-agent/commit/f019d8091c155e010bc848e6a45a941175fd59ab))

## [0.7.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.6.0...v0.7.0) (2026-12-17)


### Features

* the bundled SolidPing agent is now v0.70.0 ([#36](https://github.com/fclairamb/solidping-android-agent/issues/36), [#38](https://github.com/fclairamb/solidping-android-agent/issues/38), [#40](https://github.com/fclairamb/solidping-android-agent/issues/40)) ([3fe22f8](https://github.com/fclairamb/solidping-android-agent/commit/3fe22f8061ecb0a2b55c3b53c8eacbdc33d2a5a5), [dc63639](https://github.com/fclairamb/solidping-android-agent/commit/dc63639f1dcd37c936ac1f9752c425ccdb193605), [e6d693d](https://github.com/fclairamb/solidping-android-agent/commit/e6d693d15b3fd9a90a269b96a476395ef5677b47))


### Bug Fixes

* **deps:** update androidx.core:core-ktx to v1.20.0 ([#39](https://github.com/fclairamb/solidping-android-agent/issues/39)) ([85120dd](https://github.com/fclairamb/solidping-android-agent/commit/85120dd353b586cc99a9b6d2255e85abe511737b))

## [0.6.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.5.1...v0.6.0) (2026-12-14)


### Features

* the bundled SolidPing agent is now v0.69.0 ([#34](https://github.com/fclairamb/solidping-android-agent/issues/34)) ([c758452](https://github.com/fclairamb/solidping-android-agent/commit/c758452d0386b3576ea1bb16b41e255e3f41bbd6))

## [0.5.1](https://github.com/fclairamb/solidping-android-agent/compare/v0.5.0...v0.5.1) (2026-12-13)


### Bug Fixes

* new settings now restart the agent cleanly (the old one is fully stopped first), the app logs its own status lines, and the battery-optimization hint is clearer ([#31](https://github.com/fclairamb/solidping-android-agent/issues/31)) ([d984871](https://github.com/fclairamb/solidping-android-agent/commit/d98487174554c7436ed05efb07348f6ea4431211))
* the logs scroll to follow new lines (scrolling up pauses it) and the status stays pinned on top ([#33](https://github.com/fclairamb/solidping-android-agent/issues/33)) ([be9875a](https://github.com/fclairamb/solidping-android-agent/commit/be9875a3c937a8c964b068c98dd852fc90674359))

## [0.5.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.4.0...v0.5.0) (2026-12-12)


### Features

* settings screen (server URL, agent name, log level, max idle delay), Stop agent moved to the menu, shake to report a bug, and the agent and app versions in the title ([#27](https://github.com/fclairamb/solidping-android-agent/issues/27)) ([018b9c2](https://github.com/fclairamb/solidping-android-agent/commit/018b9c2bf1b4939a808969c2d20db050f4b2fbd9))
* **agent:** bundle the SolidPing agent v0.68.0 (was v0.67.0) ([#24](https://github.com/fclairamb/solidping-android-agent/issues/24), [#28](https://github.com/fclairamb/solidping-android-agent/issues/28)) ([0578657](https://github.com/fclairamb/solidping-android-agent/commit/0578657e1028751d0f18520216daa79dae48356c), [7303730](https://github.com/fclairamb/solidping-android-agent/commit/730373078bcc929df3e7cd3bc04e759d6563ff8a))

## [0.4.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.3.0...v0.4.0) (2026-12-10)


### Features

* **agent:** bundle the SolidPing agent v0.67.0 (was v0.66.0) ([#22](https://github.com/fclairamb/solidping-android-agent/issues/22)) ([0e83db3](https://github.com/fclairamb/solidping-android-agent/commit/0e83db3eee3513d476533d01b7fd3a377e75f332))

## [0.3.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.2.1...v0.3.0) (2026-12-09)


### Features

* show the real agent status and simplify the main screen ([#14](https://github.com/fclairamb/solidping-android-agent/issues/14)) ([540de79](https://github.com/fclairamb/solidping-android-agent/commit/540de7901f13a57bc9cd952321403f82fd373549))
* report the app version and Android release to the SolidPing agent ([#20](https://github.com/fclairamb/solidping-android-agent/issues/20)) ([589b4dc](https://github.com/fclairamb/solidping-android-agent/commit/589b4dc638f67100262104038efe8fb65767e185))


### Bug Fixes

* **build:** align the NDK API level with minSdk 24 ([#19](https://github.com/fclairamb/solidping-android-agent/issues/19)) ([0ab5cfe](https://github.com/fclairamb/solidping-android-agent/commit/0ab5cfebb78f078a44c931df2a8b241b640b6d3b))


### Dependencies

* Android Gradle plugin 9.5, Gradle 9.9, compileSdk 37, androidx.core 1.19, JDK 25 in CI and the GitHub Actions majors ([#18](https://github.com/fclairamb/solidping-android-agent/issues/18))

## [0.2.1](https://github.com/fclairamb/solidping-android-agent/compare/v0.2.0...v0.2.1) (2026-12-09)


### Bug Fixes

* **release:** publish to the closed test with release notes ([#15](https://github.com/fclairamb/solidping-android-agent/issues/15)) ([6625dbd](https://github.com/fclairamb/solidping-android-agent/commit/6625dbd82d18f22a19aa35f1bbfb5de6a47182b1))

## [0.2.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.1.1...v0.2.0) (2026-12-09)


### Features

* **deps:** update dependency fclairamb/solidping to v0.66.0 ([#9](https://github.com/fclairamb/solidping-android-agent/issues/9)) ([40ef799](https://github.com/fclairamb/solidping-android-agent/commit/40ef799a5d73fb538c09dccb8dc30e30aa6c91b2))
* store listing, launcher icon and privacy policy link for Play ([#6](https://github.com/fclairamb/solidping-android-agent/issues/6)) ([8a03459](https://github.com/fclairamb/solidping-android-agent/commit/8a03459bb6ad0c517877f0032e47e27a4a202e96))


### Bug Fixes

* **deps:** update gradle dependencies (non-major) ([#7](https://github.com/fclairamb/solidping-android-agent/issues/7)) ([8a81fe7](https://github.com/fclairamb/solidping-android-agent/commit/8a81fe70ddeffec9b8bb4a06a6a44f36eef021dc))
