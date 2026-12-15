plugins {
    id("com.android.library")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "dev.bracket.controls"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }
dependencies {
    api(project(":renderer"))
    implementation("androidx.activity:activity-compose:1.11.0")
}
