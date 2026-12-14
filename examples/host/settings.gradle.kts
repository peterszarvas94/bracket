pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("bracketRepository").get()) } }
            filter { includeGroup("dev.bracket") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "Reader"
