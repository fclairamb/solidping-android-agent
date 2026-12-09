# SolidPing version embedded in the APK. Bumped by hand (or Renovate) when a server release ships.
SOLIDPING_VERSION ?= 0.66.0
# Where the solidping sources come from: a checkout to reuse (e.g. ../solidping), else a clone.
SOLIDPING_SRC ?= .solidping-src
# Lowest Android API level, must match minSdk in app/build.gradle.kts.
ANDROID_API ?= 24
# armeabi-v7a is left out: solidping does not compile for 32-bit targets yet (see the plan).
ABIS ?= arm64-v8a x86_64

ANDROID_NDK_HOME ?= $(ANDROID_NDK_LATEST_HOME)
NDK_HOST := $(shell uname -s | tr A-Z a-z)-x86_64
NDK_BIN := $(ANDROID_NDK_HOME)/toolchains/llvm/prebuilt/$(NDK_HOST)/bin
JNILIBS := app/src/main/jniLibs

LDFLAGS := -s -w -X github.com/fclairamb/solidping/server/internal/version.Version=$(SOLIDPING_VERSION)

.PHONY: all agent apk release clean source $(ABIS)

all: apk

# Clones solidping at the tag, unless SOLIDPING_SRC points at an existing checkout.
source:
	@if [ ! -d "$(SOLIDPING_SRC)/server" ]; then \
		git clone --depth 1 --branch v$(SOLIDPING_VERSION) https://github.com/fclairamb/solidping.git $(SOLIDPING_SRC); \
	fi

agent: source $(ABIS)

# cgo through the NDK: Go's pure resolver cannot resolve names on Android (no /etc/resolv.conf),
# bionic's getaddrinfo can. See specs/done/2026/12/2026-12-08-01-android-agent-app.md.
arm64-v8a: GOARCH := arm64
arm64-v8a: CLANG := aarch64-linux-android$(ANDROID_API)-clang
armeabi-v7a: GOARCH := arm
armeabi-v7a: CLANG := armv7a-linux-androideabi$(ANDROID_API)-clang
x86_64: GOARCH := amd64
x86_64: CLANG := x86_64-linux-android$(ANDROID_API)-clang

$(ABIS):
	@test -x "$(NDK_BIN)/$(CLANG)" || { echo "NDK clang not found: $(NDK_BIN)/$(CLANG). Set ANDROID_NDK_HOME."; exit 1; }
	@mkdir -p $(JNILIBS)/$@
	cd $(SOLIDPING_SRC)/server && \
		CGO_ENABLED=1 GOOS=android GOARCH=$(GOARCH) GOARM=7 CC="$(NDK_BIN)/$(CLANG)" \
		go build -trimpath -ldflags "$(LDFLAGS)" -o $(CURDIR)/$(JNILIBS)/$@/libsolidping.so .

apk: agent
	./gradlew assembleDebug -PsolidpingVersion=$(SOLIDPING_VERSION)

# Signed release AAB (for Play) and APK (for GitHub releases). Signing comes from the
# ANDROID_KEYSTORE_* environment variables (see .github/workflows/release.yml).
# The app version, from gradle.properties (bumped by release-please).
APP_VERSION ?= $(shell sed -n 's/^appVersion=//p' gradle.properties)
release: agent
	./gradlew bundleRelease assembleRelease -PsolidpingVersion=$(SOLIDPING_VERSION) -PappVersion=$(APP_VERSION)

clean:
	rm -rf $(JNILIBS) app/build build
