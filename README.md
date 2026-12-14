<img src="assets/bracket.svg" width="80" alt="">

# Bracket

Native HXML rendering for SwiftUI and Jetpack Compose.

Start with a local document. Add navigation and HTTP, native controls, or
Datastar as needed. See [Compatibility](COMPATIBILITY.md) for the HXML and
Datastar subsets, [Phase 1](PHASE-1.md) for the design, [Phase 2](PHASE-2.md)
for standalone hosts and recovery, [Phase 3](PHASE-3.md) for native forms,
[Phase 4](PHASE-4.md) for local actions, [Phase 5](PHASE-5.md) for images,
[Phase 6](PHASE-6.md) for grouped lists, [Phase 7](PHASE-7.md) for
app-owned HTTP sessions and [Phase 8](PHASE-8.md) for recording an expense
payment. The [roadmap](PLATFORM.md#roadmap) follows real Bandcash workflows.

Run `make docs` and open **Component matrix** under **Reference** at
`/reference/components` to compare SwiftUI, Android Compose and the web.
Filter by built-in platform support and current Bracket coverage.
For app integration, open **Platform map** at `/reference/platform`.
It compares [Bandcash workflows](PLATFORM.md) across the native hosts, web
and server. The [inventory](site/capabilities.go) separates framework gaps
from application code.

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
plugins from [the example build](android/build.gradle.kts).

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
| [Reading list](examples/offline/reading.hxml) | None | `:offline:installDebug` | `EXAMPLE=offline bash ios/build.sh` |
| [Book club](examples/plain/shelf.templ) | `go run ./examples/plain` on 8790 | `:plain:installDebug` | `EXAMPLE=plain bash ios/build.sh` |
| [Live books](examples/live/README.md) | `go run ./examples/live` on 8791 | Standalone `live` host | `bash ios/host.sh live` |
| [Expenses](ui/native.templ) | `make run` on 8787 | `:installDebug` | `bash ios/build.sh` |

Run each Android task from the root with
`mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android <task>`.
Open the installed app on the emulator. For `ios/build.sh`, install the resulting
`ios/build/Bandcash.app` using `xcrun simctl install booted ios/build/Bandcash.app`.
Launch `demo.reading`, `demo.club` or `demo.hypermedia` respectively.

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

Run `make docs` from the repository root and open http://asimov:8788/.
The guide and examples live in `site/`. Reference pages are generated from
`COMPATIBILITY.md`. Restart after editing Markdown. The shared stylesheet
comes from Vanilia at `site/shared/vanilia-revision`; Bracket overrides live
in `site/bracket.css`.

## Bandcash demo

One Go application, three renderers. The browser receives HTML. Android and
iOS receive the same subset of Hyperview XML (HXML). Android renders it with
Jetpack Compose and Material 3, iOS with SwiftUI.

Android uses the system typeface, Material 3 components and the phone's
light or dark theme. Its palette comes from Bandcash orange (`#FFB86A`).
The iPhone uses native tabs, lists, menus and sheets with an orange tint.
The browser uses Bandcash's typography and colors.

The dashboard links to expenses, events, wallets and settlements. Expenses,
wallet balances and dashboard totals update live. Other pages use read-only
sample data. All data is fictional, anonymous and shared in memory.
Restarting the server resets it. Recording a payment only changes the demo.

## Run

With Go 1.26+ and Make, run `make run` at the project root. The server listens
on all interfaces on port 8787. On the tailnet, open http://asimov:8787/.

With one Android emulator running, use `make install` in another terminal.
This uses mise with Java 21, Gradle 8.13.0 and android-sdk 22.0 (Android
platform 36 and build tools installed). The emulator connects through
`10.0.2.2:8787`. To build for a phone connected to the tailnet:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android assembleDebug -Porigin=http://asimov:8787/
```

Install `android/build/outputs/apk/debug/Bracket-debug.apk`.
Only the debug build allows HTTP.

For an Apple silicon Mac with Xcode and a booted iPhone simulator (iOS 17+),
run the Go server on that Mac, then:

```sh
bash ios/build.sh
xcrun simctl install booted ios/build/Bandcash.app
xcrun simctl launch booted demo.hypermedia
```

### Revyl

During development, build and test Android locally on Asimov. Use Revyl
for iOS. Reuse installed apps for server and remote HXML changes; rebuild
when native code, dependencies or bundled assets change.

Start the Go server first. The `preview` profile builds Bandcash:

```sh
revyl build --build-profile preview --platform ios --remote
revyl device start --platform ios --build-version-id <build-id> --no-open
revyl device tunnel --session-id <session-id> 8787
```

Keep the tunnel running and tap **Retry** in the app. Each simulator needs
its own tunnel. When finished, run `revyl device stop --session-id <session-id>`.
For `reading`, `club` and `live`, use the corresponding build profile and
respectively no tunnel, port 8790 or port 8791.

After each public release, repeat the full matrix on **both** released apps
in Revyl. For the Android Bandcash run, substitute `android` for `ios`.

## Try it

1. Choose **Unpaid expenses** on the dashboard. Open **Van hire** to see a
   partly paid expense. **Record payment** offers the remaining balance.
2. Leave **Summary** open on the other client. Confirm the payment and watch
   the totals change. The expense leaves the outstanding list.
3. Use **Add expense**, choose a wallet and submit `0`. Correct the amount
   and submit again. Only the submitting client gets validation feedback.
4. Open **Events** from the phone dock. Use the menu for **Expenses** and **Wallets**.

## Rendering contract

`brackethttp` chooses the representation from `Accept`. Go supplies the rows,
totals, available actions, confirmation text, filter and sort links, form
fields and validation. `pages.go` defines shared navigation and preview data.
`ui/screen.go` is the presentation model for `ui/web.templ` and `ui/native.templ`.

```sh
curl -H 'Accept: application/vnd.hyperview+xml' http://asimov:8787/
curl -N -H 'Accept: text/event-stream, application/vnd.hyperview+xml' http://asimov:8787/live
```

Omit the XML media type for HTML. Stock `datastar-go` sends the result count as
a signal and updates `entries` and `summary` on connection and after each write.
The browser uses Datastar JS. Native clients subscribe via `ds:stream`, bind
the form to `$draft` and submit only the selected fields to `datastar.ReadSignals`.
The same handlers accept ordinary form POSTs. Validation stays with the sender.

The app shells in `ios/` and `android/src/` own the `urn:bandcash` presentation
roles. They use Bracket for documents, interactive forms, alerts and live state.

Icons are renderer-owned. A role such as `calendar` maps to an outline in
`ui/icons.svg` on the web, a Material Symbol via `Glyph.kt` on Android,
and an SF Symbol via `ios/Bandcash.swift` on iOS.

## Assets

- Stock Datastar JS 1.0.5: `ui/datastar.js` and `ui/Datastar-LICENSE.txt` (MIT).
  Source: https://github.com/starfederation/datastar/blob/v1.0.5/bundles/datastar.js
- Inter from the Bandcash UI, converted to TrueType for the browser:
  `Inter-LICENSE.txt` (SIL Open Font License).
- Google Material Symbols Outlined, 24dp Android vectors, with Compose
  handling tint: `Material-Symbols-LICENSE.txt` (Apache 2.0).
  Source: https://fonts.google.com/icons
