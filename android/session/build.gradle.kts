plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "demo.sessions"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        targetSdk = 36
    }
    buildFeatures { compose = true }
    sourceSets["main"].java.srcDir("../../examples/fields")
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }
dependencies {
    implementation(project(":runtime"))
    implementation(project(":datastar"))
    implementation("androidx.activity:activity-compose:1.11.0")
}
