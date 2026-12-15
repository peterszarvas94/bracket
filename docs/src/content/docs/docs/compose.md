---
title: Compose
sidebar:
  order: 3
---

Start with a Compose app targeting Android API 26 or later. The [example build](/source/examples/host/build.gradle.kts) uses SDK 36, Gradle 8.13, Android Gradle Plugin 8.13.2, Kotlin 2.2.21 and the matching Compose plugin. Use JDK 17 or later.

Run `make publish-android` from the Bracket checkout. Add its local Maven directory to `dependencyResolutionManagement.repositories` in your app’s `settings.gradle.kts` alongside Google and Maven Central. Adjust the path to your checkout.

```kotlin
maven {
    url = uri("../bracket/android/build/repository")
    content { includeGroup("dev.bracket") }
}
```

In the app’s `build.gradle.kts`:

```kotlin
dependencies {
    implementation("dev.bracket:renderer:0.1.0-local")
}
```

Put [hello.hxml](/docs) in `src/main/assets`. Parse it once in the activity before calling `setContent`.

```kotlin
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import dev.bracket.renderer.*

// Inside onCreate, after super.onCreate:
val xml = assets.open("hello.hxml").bufferedReader().use { it.readText() }
val document = parseDocument(xml)
setContent {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        HXMLView(document)
    }
}
```

For HTTP, use `runtime` in place of `renderer`. Gradle includes the renderer automatically. See [Reading.kt](/source/android/offline/src/main/java/demo/reading/Reading.kt) for a complete activity.

To upgrade, publish a new version with `ORG_GRADLE_PROJECT_bracketVersion=0.1.0-local.2 make publish-android`, then update the app’s coordinates.
