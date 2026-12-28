plugins {
    id("com.android.application") version "8.13.2"
    kotlin("android") version "2.2.21"
    kotlin("plugin.compose") version "2.2.21"
}

android {
    namespace = "demo.${providers.gradleProperty("example").get()}"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        targetSdk = 36
        val host = if (providers.gradleProperty("loopback").orNull == "true") "127.0.0.1" else "10.0.2.2"
        buildConfigField("String", "HOST", "\"$host\"")
    }
    buildFeatures { compose = true; buildConfig = true }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) }

dependencies {
    val version = providers.gradleProperty("bracketVersion").get()
    val modules = when (android.namespace) {
        "demo.reading" -> listOf("renderer")
        "demo.club" -> listOf("runtime", "controls")
        "demo.live" -> listOf("datastar")
        else -> error("Unknown example")
    }
    for (module in modules) implementation("dev.bracket:$module:$version")
    if (android.namespace == "demo.reading") {
        implementation("androidx.compose.material:material-icons-core:1.7.8")
    }
    implementation("androidx.activity:activity-compose:1.11.0")
}
