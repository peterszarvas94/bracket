plugins {
    id("com.android.library")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "dev.bracket.richtext"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }
dependencies {
    api(project(":renderer"))
    implementation("androidx.core:core:1.17.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("org.jsoup:jsoup:1.24.1")
    implementation("com.mohamedrejeb.richeditor:richeditor-compose:1.0.0-rc14")
}
