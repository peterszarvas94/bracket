plugins {
    id("com.android.library")
    kotlin("android")
}
android {
    namespace = "dev.bracket.datastar"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }
dependencies { api(project(":runtime")) }
