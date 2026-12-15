## Built-in plugins

Bracket ships two optional plugins. Enable either, both or neither. The renderer handles bundled screens and local edits on its own. The HTTP runtime adds navigation, form submissions and fragment replacement without plugins.

| Plugin | Adds | Requires |
| --- | --- | --- |
| [Controls](/plugins/controls) | Native menus and sheets | Renderer |
| [Datastar](/plugins/datastar) | Signals, JSON submissions and live updates | HTTP runtime |

### How HXML extensions work

The app registers the behavior. The document names it with an XML namespace.

```xml
<doc xmlns="https://hyperview.org/hyperview"
     xmlns:ui="urn:bracket:controls">
  <screen><body>
    <text>Book club</text>
    <ui:sheet label="Next meeting">
      <text>Thursday at 6 pm</text>
    </ui:sheet>
  </body></screen>
</doc>
```

`text` is part of the renderer. `ui:sheet` comes from Controls. Declaring `xmlns:ui` identifies the extension; it doesn’t install it. Without Controls the title still renders, but the sheet and its children are skipped.

Your app can use the same [extension points](/plugins/custom-plugins) to add its own elements, fields, attributes and actions.

## Controls

This built-in renderer plugin adds menus and sheets. It works offline and needs no HTTP runtime.

### SwiftUI

Link `Bracket` and `BracketControls`. Create the registry once in the host.

```swift
import Bracket
import BracketControls

let registry = Registry()
registry.installControls()
```

### Compose

Add `implementation("dev.bracket:controls:0.1.0-local")` using the [local Maven setup](/docs/compose). For source builds include `:renderer` and `:controls`.

```kotlin
import dev.bracket.renderer.Registry
import dev.bracket.controls.installControls

val registry = Registry().apply { installControls() }
```

Pass the registry to `HXMLView` or `Runtime` before rendering.

### Elements

Declare `xmlns:ui="urn:bracket:controls"` on the document. A menu turns direct text actions into menu items. A sheet renders its children when opened.

```xml
<ui:menu label="Reading notes">
  <text action="show" target="note">Show note</text>
  <text action="hide" target="note">Hide note</text>
</ui:menu>
<text id="note">Read chapter three.</text>
<ui:sheet label="Next meeting">
  <text>Thursday at 6 pm</text>
</ui:sheet>
```

See [Book club](/examples/book-club) for a menu that opens remote screens.

## Datastar

Datastar is an **optional runtime plugin**. Use it for reactive values, JSON submissions or [live updates](/plugins/live-updates). For ordinary HTTP forms, use the [runtime alone](/docs/navigation-and-forms).

The Swift and Kotlin plugins implement a subset of the Datastar protocol. They read HXML and never run JavaScript. A web app can independently use stock Datastar JS with HTML.

### SwiftUI

Link `BracketRuntime` and `BracketDatastar`. In your host view:

```swift
import SwiftUI
import BracketRuntime
import BracketDatastar

struct Shelf: View {
    @StateObject private var runtime = Runtime(
        origin: URL(string: "https://example.org/books")!,
        plugin: Datastar()
    )
    var body: some View { RemoteScreen(runtime) }
}
```

### Compose

Add `implementation("dev.bracket:datastar:0.1.0-local")` using the [local Maven setup](/docs/compose). For source builds include `:renderer`, `:runtime` and `:datastar`.

```kotlin
import dev.bracket.datastar.Datastar
import dev.bracket.runtime.Runtime

class ShelfRuntime : Runtime(
    "https://example.org/books", plugin = Datastar()
)
```

### Bind and submit a value

```xml
<doc xmlns="https://hyperview.org/hyperview"
     xmlns:ds="urn:bracket:datastar"
     ds:signals='{"draft":{"edition":2,"published":true}}'>
  <screen><body>
    <form id="edit">
      <text-field name="title" value="Dune" ds:bind="$draft.title"/>
      <text ds:text="$draft.title">Title</text>
      <text action="replace" target="edit" verb="put" href="/books/42"
            ds:send="$draft" ds:disabled="$saving">Save</text>
    </form>
  </body></screen>
</doc>
```

Save sends `{"draft":{"edition":2,"published":true,"title":"Dune"}}`. A Go handler can read it with `datastar.ReadSignals`. Without `ds:send`, the runtime submits `title=Dune` as URL-encoded form data. Neither case needs a stream.

| Attribute | Behavior |
| --- | --- |
| `ds:signals` | Initialize the document’s signals or merge a JSON object from the root of a form response. |
| `ds:bind` | Bind a text field, picker or switch to a string. The field’s `value` initializes it on document load and explicit form responses. |
| `ds:text` | Display a value, falling back to the original text if missing. |
| `ds:show`, `ds:disabled` | Read a Boolean. Missing values are false. A false `ds:show` keeps an element hidden even after a local `show` action. |
| `ds:send` | Select space-separated paths for a JSON POST or PUT. |
| `ds:stream` | Open an event stream from the URL on `doc`. |

Use direct paths like `$draft.title`. Custom views can read or write `plugin["$draft.title"]` (escape `$` in Kotlin). Swift Observation and Compose state track changes. Local screens share values until a new document loads or `runtime.close()` runs. Ordinary named fields need no plugin.

### Update a draft

When a POST or PUT replaces a form, the server can return updated signals with the new fields. For example, removing a book can change the reading order and drop its draft:

```xml
<form xmlns="https://hyperview.org/hyperview"
      xmlns:ds="urn:bracket:datastar" id="shelf"
      ds:signals='{"order":["a"],"books":{"b":null}}'>
  <text-field name="title" value="Dune" ds:bind="$books.a.title"/>
  <text action="replace" verb="put" href="/shelf" target="shelf"
        ds:send="$order $books">Save</text>
</form>
```

The plugin replaces `order`, removes `books.b`, then applies the field’s `value` to `books.a.title`. Other signals survive. An invalid signal object on a new document or form response leaves the current screen and draft intact.

## Live updates

The [Datastar plugin](/plugins/datastar) can subscribe to server-sent events. Set `ds:stream` on the document and give replaceable regions stable IDs.

```xml
<doc xmlns="https://hyperview.org/hyperview"
     xmlns:ds="urn:bracket:datastar" ds:stream="/live">
  <screen><body>
    <text ds:text="$count">0</text>
    <text id="book">Kindred</text>
  </body></screen>
</doc>
```

Respond to `/live` with `text/event-stream`. Separate events with a blank line.

```text
event: datastar-patch-signals
data: signals {"count":3}

event: datastar-patch-elements
data: elements <text xmlns="https://hyperview.org/hyperview" id="book">Dune</text>

```

The count now reads **3** and the book is **Dune**.

- **Signals** use JSON. Nested objects merge, arrays replace, `null` deletes keys and `onlyIfMissing true` preserves existing values.
- **Elements** replace one subtree by ID in `outer` mode. Multiline `elements` rows are joined. Other modes, selectors, missing targets and scripts are skipped. Background updates leave unrelated drafts alone.

### Broadcast a change in Go

Each open tab or phone makes its own `GET /live` request. For a public vote on the next book, every handler waits on the same Go channel. Closing it wakes **all** the handlers. Sending a value would wake only one.

Save this as `main.go` in an empty directory. This example updates just the `count` signal.

```go
package main

import (
    "log"
    "net/http"
    "sync"
    "time"

    "github.com/starfederation/datastar-go/datastar"
)

var mu sync.Mutex
var count int
var changed = make(chan struct{})

func vote(w http.ResponseWriter, r *http.Request) {
    mu.Lock()
    count++
    close(changed)
    changed = make(chan struct{})
    mu.Unlock()
    w.WriteHeader(http.StatusNoContent)
}

func live(w http.ResponseWriter, r *http.Request) {
    sse := datastar.NewSSE(w, r)
    for {
        mu.Lock()
        votes, next := count, changed
        mu.Unlock()

        signals := map[string]int{"count": votes}
        if err := sse.MarshalAndPatchSignals(signals); err != nil {
            return
        }
        select {
        case <-r.Context().Done():
            return
        case <-next:
            // Read the latest count.
        case <-time.After(15 * time.Second):
            // Resend the count to keep an idle stream open.
        }
    }
}

func main() {
    http.HandleFunc("GET /live", live)
    http.HandleFunc("POST /vote", vote)
    log.Fatal(http.ListenAndServe("127.0.0.1:8793", nil))
}
```

Start the server:

```sh
go mod init votes
go get github.com/starfederation/datastar-go/datastar@v1.2.2
go run .
```

Open this stream in two terminals:

```sh
curl -N http://127.0.0.1:8793/live
```

Cast a vote from a third terminal:

```sh
curl -X POST http://127.0.0.1:8793/vote
```

Both streams start at `0` and show `1` after the vote. Reopen either stream and it starts at `1`. The handler reads the count and channel together so a vote can’t slip between reading and subscribing. It releases the lock before writing to the network.

The count lives in one Go process. For saved data, notify readers after the database commit. For private groups, authorize each request and use a separate channel per group. The server decides who receives updates.

### Send HTML or HXML

For a book change, render the same data with [separate templates](examples/live/live.templ). Native streams advertise `application/vnd.hyperview+xml` alongside `text/event-stream`. Set `Vary` before starting SSE.

```go
w.Header().Add("Vary", "Accept")
sse := datastar.NewSSE(w, r)
views := brackethttp.Views{HTML: webBook(book), HXML: nativeBook(book)}
if err := sse.PatchElementTempl(views.Select(r)); err != nil {
    return
}
```

### Reconnection

Send current shared state on every connection and keep draft fields out of background updates. There is no replay. For larger updates, send a periodic SSE comment instead of resending the data. The Android stream read timeout and iOS request timeout are both 35 seconds.

**Reconnecting** means the subscription will retry after two seconds. `runtime.reconnecting` stays observable even when another notice is visible. The host supplies headers on each connection. A failed forward request leaves the displayed document subscribed.

Try [Live books](/plugins/live-books) or see the [Datastar event reference](https://data-star.dev/reference/sse_events).

## Live books

This example uses the **Datastar plugin** on iOS and Android and stock Datastar JS in the browser. The server renders [separate HTML and HXML templates](examples/live/live.templ) from shared data.

Start the server with `go run ./examples/live`. Open `http://localhost:8791/books/a` in a browser. Install either standalone host in another terminal.

### Android

```sh
make publish-android
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- bash android/host.sh live
adb -e install -r android/build/live.apk
adb -e shell am start -n demo.live/.Live
```

### iOS

```sh
bash ios/host.sh live
xcrun simctl install booted ios/build/Live.app
xcrun simctl launch booted demo.live
```

### Try a signal

Type a different title on each client. Click **Pause previews** in the browser. **Preview** becomes unavailable everywhere. Click **Resume**, then preview one title. Only that client sees its result.

Stop and restart the server. The native apps reconnect and keep their drafts. The [walkthrough](examples/live/README.md) also covers failed navigation, malformed responses and dropped submissions.

Source: [Go handlers](examples/live/main.go), [SwiftUI](examples/live/Live.swift) and [Compose](examples/live/Live.kt).

## Custom plugins

Built-in and app-defined plugins use the same extension points. Register each name once before rendering. XML elements and attributes match by namespace URI and local name, regardless of prefix.

### Add a native element

```xml
<doc xmlns="https://hyperview.org/hyperview" xmlns:books="urn:example:shelf">
  <screen><body>
    <books:featured><text>Kindred</text></books:featured>
  </body></screen>
</doc>
```

**SwiftUI**

```swift
let registry = Registry()
registry.element("urn:example:shelf", "featured") { node, context in
    AnyView(GroupBox { context.children(node) })
}
```

**Compose**

```kotlin
val registry = Registry().apply {
    element("urn:example:shelf", "featured") { node ->
        Card { Children(node) }
    }
}
```

Pass the registry to `HXMLView` or `Runtime`. The children inherit the current form, styles and action dispatcher. See the [Swift](examples/plain/Club.swift) and [Kotlin](android/plain/src/main/java/demo/club/Club.kt) hosts.

### Connect a native field

Use `Registry.field` when a control contributes a value to a form. The control receives a normal SwiftUI binding or a Compose value and callback. It can keep focus, selection and other private state locally.

```xml
<form xmlns="https://hyperview.org/hyperview"
      xmlns:books="urn:example:shelf" id="review">
  <books:notes name="notes" value="Discuss the ending"/>
  <text action="replace" verb="post"
        href="/preview" target="review">Preview</text>
</form>
```

**SwiftUI**

```swift
registry.field("urn:example:shelf", "notes") { _, text, _ in
    TextEditor(text: text)
        .frame(minHeight: 100)
        .accessibilityLabel("Notes")
}
```

**Compose**

```kotlin
registry.field("urn:example:shelf", "notes") { _, text, edit ->
    OutlinedTextField(
        value = text, onValueChange = edit,
        label = { Text("Notes") },
        minLines = 3, enabled = enabled
    )
}
```

`value` supplies the initial text. Edits and `set-value` update the same draft. **Preview** submits `notes` as one URL-encoded string. For a typed control such as a date picker, convert between the string and the native type in the registration.

For events, pass a closure to your control. It can call app code directly or dispatch an HXML action with `context.send(action)` in Swift or `send(action)` in Compose. The Swift context is the third closure argument; Compose supplies it as the receiver.

An optional [Datastar](/plugins/datastar) `ds:bind` supplies the binding instead of the local draft. `name` still controls plain form submission, while `ds:send` selects signals for JSON. A field without a name or binding only displays its initial value.

### Bind a component attribute

```xml
<form xmlns="https://hyperview.org/hyperview"
      xmlns:fields="urn:example:fields"
      xmlns:bind="urn:bracket:bind" id="meeting">
  <text-field name="title" value="Book club"/>
  <fields:date name="day" value="2027-01-08"
               bind:label="title" label="Meeting date"/>
  <text bind="day"/>
</form>
```

Editing the title changes the picker label. Choosing a day updates the text. Read the label with `context.attribute(node, "label")` in Swift or `attribute(node, "label")` in Compose. If the field is missing, the picker uses **Meeting date**.

For direct access to a field, `context.binding("day")` returns a SwiftUI binding or a Compose value and edit callback. See the [SwiftUI](examples/fields/DateField.swift) and [Compose](examples/fields/DateField.kt) date adapters in [Book club](/examples/book-club).

### Choose an extension point

- `Registry.element` supplies a native view for a tag.
- `Registry.field` connects a native control to a single string value.
- `Registry.attribute` changes presentation or input bindings.
- `Registry.behavior` handles an action by name.
- Use `RuntimePlugin` only for protocol work. Implement just the hooks you need. For example, a JSON encoder can implement `body` alone and return `nil` or `null` for ordinary forms.
