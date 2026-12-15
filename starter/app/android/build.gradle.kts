plugins {
    id("com.android.application") version "8.13.2"
    id("com.android.library") version "8.13.2" apply false
    kotlin("android") version "2.2.21"
    kotlin("plugin.compose") version "2.2.21"
}

android {
    namespace = "APP_ID"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    sourceSets["main"].assets.srcDir("../screens")
    buildFeatures { compose = true }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }

dependencies {
    implementation(project(":renderer"))
    implementation("androidx.activity:activity-compose:1.11.0")
}
