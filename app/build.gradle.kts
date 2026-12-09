plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The SolidPing version embedded in the APK, passed by `make` (see Makefile).
val solidpingVersion: String = providers.gradleProperty("solidpingVersion").getOrElse("0.65.0")

// The app's own version: `appVersion` in gradle.properties, bumped by release-please. The release
// workflow passes the tag's version (`-PappVersion=X.Y.Z`), which is the same value.
val appVersion: String = providers.gradleProperty("appVersion").get()
val appVersionCode: Int = appVersion.substringBefore("-").split(".").map { it.toInt() }
    .let { (major, minor, patch) -> major * 1_000_000 + minor * 1_000 + patch }
    .coerceAtLeast(1)

// Upload key for Play (Play App Signing holds the real signing key). Set by the release
// workflow from repository secrets; absent locally, where release builds stay unsigned.
val uploadKeystore: String? = System.getenv("ANDROID_KEYSTORE_FILE")

android {
    namespace = "io.solidping.agent"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.solidping.agent"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        buildConfigField("String", "SOLIDPING_VERSION", "\"$solidpingVersion\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    // The agent is an executable shipped as lib/<abi>/libsolidping.so: it must stay extracted
    // on disk, in nativeLibraryDir, the only place an app may exec a file from (API 29+).
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        if (uploadKeystore != null) {
            create("upload") {
                storeFile = file(uploadKeystore)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (uploadKeystore != null) {
                signingConfig = signingConfigs.getByName("upload")
            }
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.lifecycle:lifecycle-service:2.11.1")

    // Plain JVM tests of the pure logic (status text, health probe, setup form).
    testImplementation("junit:junit:4.13.2")
}
