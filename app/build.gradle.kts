plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The SolidPing version embedded in the APK, written by `make agent` (see Makefile).
val solidpingVersion: String = providers.gradleProperty("solidpingVersion").getOrElse("0.65.0")

android {
    namespace = "io.solidping.agent"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.solidping.agent"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "$solidpingVersion-1"
        buildConfigField("String", "SOLIDPING_VERSION", "\"$solidpingVersion\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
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

    buildTypes {
        release {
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
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.lifecycle:lifecycle-service:2.9.4")
}
