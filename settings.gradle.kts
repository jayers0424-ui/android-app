rootProject.name = "crownloop"

pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":rules-engine")
include(":simulator")

// The Android and desktop apps need Google's Maven repository (and the Android app the Android SDK).
// Set SKIP_ANDROID=1 to build only the engine and simulator.
if (System.getenv("SKIP_ANDROID") == null) {
    include(":app")
    include(":desktop")
}
