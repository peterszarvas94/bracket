plugins {
    id("com.android.application") version "8.13.2"
    id("com.android.library") version "8.13.2" apply false
    kotlin("android") version "2.2.21"
    kotlin("plugin.compose") version "2.2.21"
}

android {
    namespace = "demo.hypermedia"
    compileSdk = 36
    defaultConfig {
        applicationId = "demo.hypermedia"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.5"
        val origin = providers.gradleProperty("origin").getOrElse("http://10.0.2.2:8787/")
        buildConfigField("String", "ORIGIN", "\"$origin\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }

dependencies {
    implementation(project(":datastar"))
    implementation(project(":runtime"))
    implementation(project(":renderer"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.material3:material3:1.4.0")
}
