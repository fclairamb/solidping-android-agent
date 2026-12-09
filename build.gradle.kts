// AGP 9 compiles Kotlin itself (built-in Kotlin): the org.jetbrains.kotlin.android plugin is gone.
// The Kotlin Gradle plugin on the classpath picks the Kotlin version AGP uses.
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
}
