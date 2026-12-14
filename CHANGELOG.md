# Changelog

## [0.6.0](https://github.com/fclairamb/solidping-android-agent/compare/v0.5.1...v0.6.0) (2026-12-14)


### Features

* **deps:** update dependency fclairamb/solidping to v0.69.0 ([#34](https://github.com/fclairamb/solidping-android-agent/issues/34)) ([c758452](https://github.com/fclairamb/solidping-android-agent/commit/c758452d0386b3576ea1bb16b41e255e3f41bbd6))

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
