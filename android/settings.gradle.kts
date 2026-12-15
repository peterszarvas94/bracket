pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Bracket"
include(":renderer", ":runtime", ":controls", ":datastar", ":offline", ":kyoto", ":plain", ":catalog", ":session")
