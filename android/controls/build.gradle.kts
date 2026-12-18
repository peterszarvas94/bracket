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
    api(project(":runtime"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
}
