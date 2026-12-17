plugins {
    id("com.android.application") version "8.13.2"
    id("com.android.library") version "8.13.2" apply false
    kotlin("android") version "2.2.21"
    kotlin("plugin.compose") version "2.2.21"
}

val bracketRelease = rootProject.file("../VERSION").readText().trim()

subprojects {
    plugins.withId("com.android.library") {
        apply(plugin = "maven-publish")
        group = "dev.bracket"
        version = providers.gradleProperty("bracketVersion").getOrElse(bracketRelease)
        extensions.configure<com.android.build.api.dsl.LibraryExtension> {
            publishing.singleVariant("release") { withSourcesJar() }
        }
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "bracket"
                    url = rootProject.layout.buildDirectory.dir("repository").get().asFile.toURI()
                }
            }
            publications.create<MavenPublication>("release") {
                afterEvaluate { from(components["release"]) }
            }
        }
    }
}

android {
    namespace = "demo.hypermedia"
    compileSdk = 36
    defaultConfig {
        applicationId = "demo.hypermedia"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = bracketRelease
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
