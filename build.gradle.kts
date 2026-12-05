// The Android Gradle plugin must sit on the root classpath next to the Kotlin plugin,
// or the Kotlin Android plugin cannot see it. It is skipped when SKIP_ANDROID is set,
// so the engine and simulator still build where the Android SDK and Google's Maven are unavailable.
buildscript {
    if (System.getenv("SKIP_ANDROID") == null) {
        repositories {
            google()
            mavenCentral()
        }
        dependencies {
            classpath("com.android.tools.build:gradle:8.13.0")
        }
    }
}

plugins {
    kotlin("jvm") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("org.jetbrains.compose") version "1.9.3" apply false
}
