<img src="assets/bracket.svg" width="80" alt="">

# Bracket

Native HXML rendering for SwiftUI and Jetpack Compose.

Start with a local document. Add navigation and HTTP, native controls, or
Datastar as needed. See [Compatibility](COMPATIBILITY.md) for supported
elements, actions, extensions and HTTP behavior, or [run an example](#examples).

Run `make docs` and open **Component matrix** under **Reference** at
`/reference/components` to compare SwiftUI, Android Compose and the web.
Filter by built-in platform support and current Bracket coverage.

| Swift package product | Android module | Adds |
| --- | --- | --- |
| `Bracket` | `:renderer` | XML parsing, native views, inputs and plugin registration |
| `BracketRuntime` | `:runtime` | Navigation, forms, HTTP and targeted updates |
| `BracketControls` | `:controls` | Optional native menus and sheets |
| `BracketDatastar` | `:datastar` | Live elements and reactive signals |

## Render a document

**SwiftUI (iOS 17+):** add the repository root as a local package in Xcode.
Link `Bracket` and pass UTF-8 data to the parser:

```swift
import SwiftUI
import Bracket

func page(_ xml: Data) throws -> some View {
    let document = try Document.parse(xml)
    return ScrollView { HXMLView(document).padding() }
}
```

**Compose (Android 26+):** include the source modules you need in your
`settings.gradle.kts`. Use the Android library, Kotlin Android and Compose
plugins from [the example build](examples/host/build.gradle.kts).

```kotlin
include(":renderer")
project(":renderer").projectDir = file("../bracket/android/renderer")
```

Add `implementation(project(":renderer"))` to the app's dependencies. For
controls include `:controls` the same way. For HTTP include `:runtime`; for
Datastar include both `:runtime` and `:datastar`. Keep those module names.

```kotlin
import androidx.compose.runtime.*
import dev.bracket.renderer.*

@Composable fun Page(xml: String) {
    val document = remember(xml) { parseDocument(xml) }
    HXMLView(document)
}
```

## Standalone hosts

The host scripts copy the chosen example into a temporary project. Use
`offline` (Reading list), `plain` (Book club) or `live` (Live books).
The latter two need `go run ./examples/plain` or `go run ./examples/live`
running on the simulator host.

**SwiftPM:** use Swift 5.9+, Xcode 15+ and an Apple silicon Mac. In Xcode,
add `https://github.com/peterszarvas94/bracket.git` with the **Commit**
dependency rule and choose the products above. Update the pin to upgrade.
From a checkout, resolve a committed revision through Git with:

```sh
BRACKET_REVISION="$(git rev-parse HEAD)" bash ios/host.sh offline
xcrun simctl install booted ios/build/Reading.app
xcrun simctl launch booted demo.reading
```

Omit `BRACKET_REVISION` to include uncommitted changes via a path dependency.
For `plain` use `Club.app` and `demo.club`; for `live` use `Live.app` and
`demo.live`. The [host manifest](ios/Host.swift) selects products explicitly.

**Maven:** install Android SDK 36. The build uses Gradle 8.13, AGP 8.13.2,
JDK 21 (17 minimum), Kotlin and the Compose compiler plugin 2.2.21.

```sh
make publish-android
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- bash android/host.sh offline
adb -e install -r android/build/reading.apk
adb -e shell am start -n demo.reading/.Reading
```

For `plain` use `club.apk` and `demo.club/.Club`; for `live` use `live.apk`
and `demo.live/.Live`. The script prints the resolved Bracket dependencies.
In your own app, add `android/build/repository` from this checkout as a
[Maven repository](examples/host/settings.gradle.kts) and depend on
`dev.bracket:renderer:0.1.0-local` or the [optional artifacts](examples/host/build.gradle.kts).
To upgrade, publish a new local version with
`ORG_GRADLE_PROJECT_bracketVersion=0.1.0-local.2 make publish-android`,
then use that version in the app or set `BRACKET_VERSION` for `android/host.sh`.

For a host-owned view, register the element's URI and local name with
[`Registry.element`](COMPATIBILITY.md#extensions) before rendering.

## Examples

| Example | Server | Android | iOS simulator |
| --- | --- | --- | --- |
| [Reading list](examples/offline/reading.hxml) | None | `:offline:installDebug` | `bash ios/host.sh offline` |
| [Book club](examples/plain/shelf.templ) | `go run ./examples/plain` on 8790 | `:plain:installDebug` | `bash ios/host.sh plain` |
| [Live books](examples/live/README.md) | `go run ./examples/live` on 8791 | Standalone `live` host | `bash ios/host.sh live` |

Run each Android task from the root with
`mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android <task>`.
Open the installed app on the emulator. For iOS installation and launch
commands, see [Standalone hosts](#standalone-hosts).

Reading list bundles one document and three covers. Tap a cover to reveal
the publication year offline. Book club sends its featured cover inline with
the HXML and demonstrates a custom element, the optional controls, local
navigation and a plain form POST.
Try **Choose a book**, **Next meeting** and **Suggest a title**. Submit an empty
title to see a server-rendered error, then enter a book and select both
discussion topics to preview the repeated form values.

Go templates are checked in with their generated Go files. Run `make generate`
after changing a `.templ` file. The optional [brackethttp](brackethttp) package
has no Datastar dependency.

## Documentation site

Run `make docs` from the repository root and open http://localhost:8788/.
The guide and examples live in `site/`. Reference pages are generated from
`COMPATIBILITY.md`. Restart after editing Markdown. The shared stylesheet
comes from Vanilia at `site/shared/vanilia-revision`; Bracket overrides live
in `site/bracket.css`.

## Assets

- Stock Datastar JS 1.0.5: `ui/datastar.js` and `ui/Datastar-LICENSE.txt` (MIT).
  Source: https://github.com/starfederation/datastar/blob/v1.0.5/bundles/datastar.js
- Inter, converted to TrueType for the browser:
  `Inter-LICENSE.txt` (SIL Open Font License).
- Google Material Symbols Outlined, 24dp Android vectors, with Compose
  handling tint: `Material-Symbols-LICENSE.txt` (Apache 2.0).
  Source: https://fonts.google.com/icons
