plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "demo.catalog"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        targetSdk = 36
    }
    buildFeatures { compose = true }
    sourceSets["main"].assets.srcDir("../../examples/catalog/assets")
    sourceSets["debug"].manifest.srcFile("../plain/src/debug/AndroidManifest.xml")
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }
dependencies {
    implementation(project(":runtime"))
    implementation(project(":controls"))
    implementation(project(":richtext"))
    implementation("androidx.activity:activity-compose:1.11.0")
}
