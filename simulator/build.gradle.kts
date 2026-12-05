plugins {
    kotlin("jvm")
    application
}

// Compiled for Java 17 so the Android app module can use it directly.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":rules-engine"))
}

application {
    mainClass.set("com.crownloop.sim.MainKt")
}
