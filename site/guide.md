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
        <text-field name="note" multiline="true"
                    placeholder="Reading notes"/>
      </form>
    </body>
  </screen>
</doc>
```

Follow the [SwiftUI](/docs/swiftui) or [Compose](/docs/compose) setup to render it. You can type in the field without a network connection. The draft lasts as long as the view’s draft store.

### Add a cover

Put `covers/solaris.png` in the iOS app bundle or Android `src/main/assets`, keeping the `covers` directory. Reference the file from the resource root with `./` and set both dimensions in a style.

```xml
<screen xmlns="https://hyperview.org/hyperview">
  <styles>
    <style id="cover" width="80" height="112" resizeMode="contain"/>
  </styles>
  <body>
    <image source="./covers/solaris.png" style="cover"/>
  </body>
</screen>
```

For a small image that changes with the document, send a base64 data URI in `source`. [Book club](/examples/book-club) includes its cover in the HXML response.

### Choose the libraries you need

| Capability | Swift product | Android module |
| --- | --- | --- |
| Parse HXML and render native views | `Bracket` | `:renderer` |
| Fetch screens and submit forms | `BracketRuntime` | `:runtime` |
| Add menus and sheets | `BracketControls` | `:controls` |
| Subscribe to live updates | `BracketDatastar` | `:datastar` |

Controls depend only on the renderer. Datastar uses the HTTP runtime. Neither requires the other. Compare controls in the [component matrix](/reference/components) or check the [HXML reference](/reference).

### When do I rebuild?

For remote screens, change the HXML or server logic and reload the screen. A live patch can update an open screen immediately. With Go and templ, run `make generate` after template edits and restart the server.

Rebuild the affected app when you change bundled files, the native shell, or the renderer and its plugins. Ship support for new elements before serving them to clients that need them.

## SwiftUI

Use iOS 17+, Swift 5.9+ and Xcode 15+. Choose **File**, **Add Package Dependencies** and enter `https://github.com/peterszarvas94/bracket.git`. Select **Commit**, pin a full Git revision and link `Bracket`. To upgrade, update the revision and resolve packages again.

For local development, choose **Add Local** and select the checkout instead. The [package manifest](/source/Package.swift) lists the optional products.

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

Start with a Compose app targeting Android API 26 or later. The [example build](examples/host/build.gradle.kts) uses SDK 36, Gradle 8.13, Android Gradle Plugin 8.13.2, Kotlin 2.2.21 and the matching Compose plugin. Use JDK 17 or later.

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

Use `runtime`, `controls` or `datastar` in place of `renderer` for optional libraries. Gradle resolves their dependencies. See [Reading.kt](android/offline/src/main/java/demo/reading/Reading.kt) for a complete activity.

To upgrade, publish a new version with `ORG_GRADLE_PROJECT_bracketVersion=0.1.0-local.2 make publish-android`, then update the app’s coordinates.

## Navigation and forms

### Change a screen offline

Give the element an `id` and use it as the action’s `target`. These actions need only the renderer.

```xml
<text action="toggle" target="prompt">Writing prompt</text>
<text id="prompt" hide="true">Which scene stayed with you?</text>
<form id="notes">
  <text-field id="note" name="note" placeholder="Notes"/>
</form>
<text action="set-value" target="note" new-value="">Clear note</text>
```

**Writing prompt** shows or hides the question. Use `show` and `hide` for separate buttons. **Clear note** edits the field without submitting the form.

### Load a remote screen

Add `BracketRuntime` or `:runtime` for HTTP. Create a runtime for the initial URL and pass it to `RemoteScreen`. Keep it alive across redraws with `@StateObject` or an Android `ViewModel`.

**SwiftUI**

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

**Compose**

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

Use `verb="put"` to update an existing resource. To show a new page after saving, return `303 See Other` with a same-origin `Location`. Bracket requests that document with a GET.

### Return to a list

Use `navigate` for filters and page links. Use `push` for a book. Put the full query in each page link so Back can fetch the same results.

```xml
<text action="navigate" href="/books?genre=fiction&amp;page=2">Next page</text>
<text action="push" href="/books/42">Kindred</text>
```

On the book screen, add `<text action="back">Books</text>`. `RemoteScreen` reloads the list and restores its scroll position. To keep drafts in the same document, use `action="push" href="#details"` with a sibling screen named `details`. See [Book club](/examples/book-club).

### Submit multiple choices

Add a group like this inside the form. To keep the choices after a preview, return the group in the replacement form with `selected="true"` on the submitted options.

```xml
<view>
  <text>Discuss</text>
  <text action="select-all" target="topics">All</text>
  <text action="unselect-all" target="topics">None</text>
  <select-multiple id="topics" name="topic">
    <option value="Story" selected="true"><text>Story</text></option>
    <option value="Characters"><text>Characters</text></option>
  </select-multiple>
</view>
```

Selecting both sends `topic=Story&topic=Characters`. Clearing both omits `topic`. In Go, call `r.ParseForm()` and read `r.PostForm["topic"]` to get all the values. Use `select-single` when only one choice is allowed.

### Recover from a failed request

`RemoteScreen` shows recovery actions. In a custom host, add `RuntimeNotice(runtime)` or switch on `runtime.issue`.

- **Retry** repeats the failed GET. The current page keeps its drafts and relative links until a valid document arrives.
- **Not saved** means the server rejected the write with `422`. Correct the draft and submit again. For field errors, return a `200` form fragment with the draft and messages instead.
- **Dismiss** clears a write notice without resubmitting. If the result is unknown, check the server’s state first.
- **Reconnecting** means the stream will reopen automatically. Send the latest shared state on connect and leave draft fields out of background updates.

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

Try [Live books](/examples/live-books) to see all three clients respond to one signal.
