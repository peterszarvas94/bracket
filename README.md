<img src="assets/bracket.svg" width="80" alt="">

# Bracket

Native HXML rendering for SwiftUI and Jetpack Compose.

Start with a local document. Add the HTTP runtime for navigation and forms.
Both work without plugins. See [Compatibility](COMPATIBILITY.md) for supported
elements, actions and HTTP behavior, or [run an example](#examples).

Run `make docs` and open **Component matrix** under **Reference** at
`/reference/components` to compare SwiftUI, Android Compose and the web.
Filter Bracket support by device, open HXML examples or compare platform APIs.

| Swift package product | Android module | Adds |
| --- | --- | --- |
| `Bracket` | `:renderer` | XML parsing, native views, inputs and plugin registration |
| `BracketRuntime` | `:runtime` | Navigation, forms, HTTP and targeted updates |

## Quick setup

Create a standalone SwiftUI app and a Compose app:

```sh
curl -fsSL https://bracket.peterszarvas.hu/new/my-app | tar -xzk
```

Open `my-app/ios/App.xcodeproj` in Xcode or `my-app/android` in Android Studio
and press **Run**. Both apps bundle `my-app/screens/hello.hxml`. Edit it and
rebuild to change both screens. The folder includes Bracket's source and the
Gradle wrapper, so you can move it to its own repository. From a Bracket
checkout, `go run ./create my-app` creates the same project locally.

[Getting started](https://bracket.peterszarvas.hu/docs)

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

Add `implementation(project(":renderer"))` to the app's dependencies.
For HTTP, include `:runtime` the same way. Keep those module names.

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
`offline` (Reading list) or `plain` (Book club). For Book club, run
`go run ./examples/plain` on the simulator host.

**SwiftPM:** use Swift 5.9+, Xcode 15+ and an Apple silicon Mac. In Xcode,
add `https://github.com/peterszarvas94/bracket.git` with the
**Exact Version** `0.2.3` dependency rule and choose the products above.
From a checkout, resolve a committed revision through Git with:

```sh
BRACKET_REVISION="$(git rev-parse HEAD)" bash ios/host.sh offline
xcrun simctl install booted ios/build/Reading.app
xcrun simctl launch booted demo.reading
```

Omit `BRACKET_REVISION` to include uncommitted changes via a path dependency.
For `plain` use `Club.app` and `demo.club`.
The [host manifest](ios/Host.swift) selects products explicitly.

For a forwarded server, set `BRACKET_ORIGIN` to its base URL when launching
Book club or Live books on iOS. On Android, build with `-Ploopback=true`
(`ORG_GRADLE_PROJECT_loopback=true` for `android/host.sh`) and use
`adb reverse tcp:8790 tcp:8790` for Book club or port 8791 for Live books.

**Maven:** install Android SDK 36. The build uses Gradle 8.13, AGP 8.13.2,
JDK 21 (17 minimum), Kotlin and the Compose compiler plugin 2.2.21.

```sh
make publish-android
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- bash android/host.sh offline
adb -e install -r android/build/reading.apk
adb -e shell am start -n demo.reading/.Reading
```

For `plain` use `club.apk` and `demo.club/.Club`.
The script prints the resolved Bracket dependencies.
In your own app, add `android/build/repository` from this checkout as a
[Maven repository](examples/host/settings.gradle.kts) and depend on
`dev.bracket:renderer:0.2.3` or the [optional artifacts](examples/host/build.gradle.kts).
To upgrade, check out the new tag, run `make publish-android` and update
the app’s coordinates. For a custom build, set `ORG_GRADLE_PROJECT_bracketVersion`
when publishing and `BRACKET_VERSION` when running `android/host.sh`.

## Built-in plugins

These ship with Bracket as separate, opt-in libraries. Add the ones you need.

| Plugin | Swift product | Android module | Enable |
| --- | --- | --- | --- |
| [Controls](docs/src/content/docs/plugins/controls.md) | `BracketControls` | `:controls` | `installControls()` adds layouts, fields, presentations, scrolling, data views, navigation and feedback. Opt into media, gestures and device actions with `installDeviceControls()`. |
| [Datastar](docs/src/content/docs/plugins/datastar.md) | `BracketDatastar` | `:datastar` | Pass `Datastar()` to the runtime for signals, JSON submissions and live updates. |
| [Rich text](docs/src/content/docs/plugins/rich-text.md) | `BracketRichText` | `:richtext` | `installRichText()` adds an HTML field and reader (experimental, Xcode 16+ on iOS). |

HXML namespaces identify extensions. The app registers their behavior.
Use `Registry.element` for a native view or `Registry.field` for a control
whose value goes into a form. See [Custom plugins](docs/src/content/docs/plugins/custom-plugins.md)
and [Live books](examples/live/README.md) for the optional Datastar plugin.

## Examples

| Example | Server | Android | iOS simulator |
| --- | --- | --- | --- |
| [Reading list](examples/offline/reading.hxml) | None | `:offline:installDebug` | `bash ios/host.sh offline` |
| [Kyoto](examples/kyoto/kyoto.hxml) | None | `:kyoto:installDebug` | `bash ios/host.sh kyoto` |
| [Book club](examples/plain/shelf.templ) | `go run ./examples/plain` on 8790 | `:plain:installDebug` | `bash ios/host.sh plain` |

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
negotiates HTML and HXML.

## Documentation site

With Node.js 24 LTS, npm and Go 1.26+, run `make docs` from the repository
root. Astro reloads changes on port **4331** and proxies downloads and
redirects to Go on **4332**. Restart after changing Go code. Override `PORT`,
`API_PORT` or `DOCS_HOST` (hostname without port) as needed.

Add a Markdown file with a title and optional `sidebar.order` under
`docs/src/content/docs/`. Edit `COMPATIBILITY.md` for the three generated
reference pages. The matrix pairs platform APIs in `docs/src/platforms.ts`
with Bracket support and examples in `docs/src/coverage.ts`.
The private Starlight project pins the shared Docs preset in `docs/vendor/`.
For a subpath, run `make docs-preview BASE_PATH=/bracket` or pass
`--build-arg BASE_PATH=/bracket` to Docker. Set `DOCS_SITE` to override the
public origin used for canonical links and the starter command.
Update its tarball and `docs/package-lock.json` together.

Run `npm --prefix docs run check` to check the site. `make docs-preview`
builds the site with Pagefind and serves the embedded executable on
`PREVIEW_PORT` (**4333**). `make docs-build` builds `.bin/docs` alone.
Run it anywhere with `-addr :8788` (the default), or build the same
server with `docker build .`.

## Assets

- Browser only: stock Datastar JS 1.0.5, `ui/datastar.js` and `ui/Datastar-LICENSE.txt` (MIT).
  Source: https://github.com/starfederation/datastar/blob/v1.0.5/bundles/datastar.js
- Kyoto photos ([Unsplash License](https://unsplash.com/license)):
  [Higashiyama](https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e),
  [shrine gates](https://images.unsplash.com/photo-1478436127897-769e1b3f0f36),
  [cherry blossoms](https://images.unsplash.com/photo-1522383225653-ed111181a951)
  and [sunset](https://images.unsplash.com/photo-1545569341-9eb8b30979d9).
- Inter, converted to TrueType for the browser:
  `Inter-LICENSE.txt` (SIL Open Font License).
- Google Material Symbols Outlined, 24dp Android vectors, with Compose
  handling tint: `Material-Symbols-LICENSE.txt` (Apache 2.0).
  Source: https://fonts.google.com/icons
