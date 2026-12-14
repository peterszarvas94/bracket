## Getting started

Bracket turns Hyperview XML (HXML) into SwiftUI views on iOS and Compose controls on Android. A document can live in your app bundle, on a server, or both.

### Write a screen

Save this UTF-8 document as `hello.hxml`. The namespace identifies the elements as Hyperview. The first screen opens by default.

```xml
<doc xmlns="https://hyperview.org/hyperview">
  <screen id="welcome">
    <body>
      <header><text>Book club</text></header>
      <text>This month: Solaris</text>
      <form id="notes">
        <text-field name="note" placeholder="Reading notes"/>
      </form>
    </body>
  </screen>
</doc>
```

Follow the [SwiftUI](/docs/swiftui) or [Compose](/docs/compose) setup to render it. You can type in the field without a network connection. The draft lasts as long as the view’s draft store.

### Choose the libraries you need

| Capability | Swift product | Android module |
| --- | --- | --- |
| Parse HXML and render native views | `Bracket` | `:renderer` |
| Fetch screens and submit forms | `BracketRuntime` | `:runtime` |
| Add menus and sheets | `BracketControls` | `:controls` |
| Subscribe to live updates | `BracketDatastar` | `:datastar` |

Controls depend only on the renderer. Datastar uses the HTTP runtime. Neither requires the other. See [HXML](/reference) for the supported elements and platform differences.

## SwiftUI

Use iOS 17 or later. In Xcode, choose **File**, **Add Package Dependencies**, then **Add Local**. Select the Bracket checkout and link the `Bracket` product to your app.

Add [hello.hxml](/docs) to the app target’s **Copy Bundle Resources**. Load it once and pass the parsed document to `HXMLView`.

```swift
import SwiftUI
import Bracket

struct Welcome: View {
    private let document: Element? = {
        guard let url = Bundle.main.url(
            forResource: "hello", withExtension: "hxml"
        ) else { return nil }
        return try? Document.parse(Data(contentsOf: url))
    }()

    var body: some View {
        if let document {
            ScrollView { HXMLView(document).padding() }
        } else {
            Text("Couldn’t open hello.hxml.")
        }
    }
}
```

The host provides scrolling, padding and navigation. To embed just one screen, pass its element instead of the document. For a complete app, see [Reading.swift](/source/examples/offline/Reading.swift).

## Compose

Use Android API 26 or later. Start with a Compose app. Configure the Android library, Kotlin Android and Compose plugins as in the [example build](android/build.gradle.kts).

Add the renderer to `settings.gradle.kts`. Adjust the relative path to your checkout.

```kotlin
include(":renderer")
project(":renderer").projectDir = file("../bracket/android/renderer")
```

In the app’s `build.gradle.kts`:

```kotlin
dependencies {
    implementation(project(":renderer"))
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

For optional libraries, include each module the same way, keeping its module name. See [Reading.kt](android/offline/src/main/java/demo/reading/Reading.kt) for a complete activity with Material theming.

## Navigation and forms

Add `BracketRuntime` or `:runtime` for HTTP. Create a runtime for the initial URL and pass it to `RemoteScreen`. Keep it alive across redraws with `@StateObject` or an Android `ViewModel`.

### SwiftUI

```swift
import SwiftUI
import BracketRuntime

struct Shelf: View {
    @StateObject private var runtime = Runtime(
        origin: URL(string: "https://example.org/books")!
    )
    var body: some View { RemoteScreen(runtime) }
}
```

### Compose

```kotlin
import dev.bracket.runtime.RemoteScreen
import dev.bracket.runtime.Runtime

class ShelfRuntime : Runtime("https://example.org/books")

// In a ComponentActivity:
private val runtime by viewModels<ShelfRuntime>()
// Inside setContent:
RemoteScreen(runtime)
```

### Submit and replace a form

The runtime requests `application/vnd.hyperview+xml`. Put this form inside the screen’s `body`:

```xml
<form id="pick">
  <text-field name="title" placeholder="Book title"/>
  <text action="replace" verb="post" href="/preview"
        target="pick">Preview</text>
</form>
```

Entering **Dune** and tapping **Preview** posts `title=Dune`. Return a standalone fragment with the same ID and the media type `application/vnd.hyperview_fragment+xml`.

```xml
<form xmlns="https://hyperview.org/hyperview" id="pick">
  <text-field name="title" value="Dune" placeholder="Book title"/>
  <text>Next pick: Dune</text>
  <text action="replace" verb="post" href="/preview"
        target="pick">Preview</text>
</form>
```

For local navigation, use `action="push" href="#details"` with a sibling screen named `details` and `action="back"` to return. Use `action="navigate"` for a fresh document. See [Book club](/examples/book-club) for a working server.

## Live updates

Add `BracketDatastar` or `:datastar`. Pass `plugin: Datastar()` in Swift or `plugin = Datastar()` in Kotlin when creating your runtime.

Declare the stream on the root document. Give replaceable regions stable IDs.

```xml
<doc xmlns="https://hyperview.org/hyperview"
     xmlns:ds="urn:bracket:datastar" ds:stream="/live">
  <screen><body>
    <text ds:text="$count">0</text>
    <text id="book">Kindred</text>
  </body></screen>
</doc>
```

Respond to `/live` with `text/event-stream`. Send the current state on each connection. Separate events with a blank line.

```text
event: datastar-patch-signals
data: signals {"count":3}

event: datastar-patch-elements
data: elements <text xmlns="https://hyperview.org/hyperview" id="book">Dune</text>

```

The label now reads **3** and the book is **Dune**. Native clients observe values directly. They never evaluate JavaScript. See the [Datastar reference](/reference/datastar) for binding, submission and merge rules.
