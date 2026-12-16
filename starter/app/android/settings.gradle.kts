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
rootProject.name = "APP_NAME"
for (module in listOf("renderer", "runtime", "controls", "datastar", "richtext")) {
    include(":$module")
    project(":$module").projectDir = file("../bracket/android/$module")
}
