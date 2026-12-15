---
title: Datastar
sidebar:
  order: 3
---

Datastar is an **optional runtime plugin**. Use it for reactive values, JSON submissions or [live updates](/plugins/live-updates). For ordinary HTTP forms, use the [runtime alone](/docs/navigation-and-forms). See [Live books](/plugins/live-books) for a complete example.

The Swift and Kotlin plugins implement a subset of the Datastar protocol. They read HXML and never run JavaScript. A web app can independently use stock Datastar JS with HTML.

Give each runtime its own registry and Datastar instance. Register custom elements on that registry and pass the same registry and plugin to `Runtime`; the runtime installs the plugin there. Sharing a plugin across runtimes shares and clears its signal store.

## SwiftUI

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

## Compose

Add `implementation("dev.bracket:datastar:0.1.0-local")` using the [local Maven setup](/docs/compose). For source builds include `:renderer`, `:runtime` and `:datastar`.

```kotlin
import dev.bracket.datastar.Datastar
import dev.bracket.runtime.Runtime

class ShelfRuntime : Runtime(
    "https://example.org/books", plugin = Datastar()
)
```

## Bind and submit a value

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
| `ds:bind` | Bind a text field, picker or switch to a string. A missing signal starts empty (off for a switch). On load and explicit form responses, an explicit `value` (including `value=""`) writes it; a missing `value` preserves it. |
| `ds:text` | Display a value, falling back to the original text if missing. |
| `ds:show`, `ds:disabled` | Read a Boolean. Missing values are false. A false `ds:show` keeps an element hidden even after a local `show` action. |
| `ds:send` | Select space-separated paths for a JSON POST or PUT. |
| `ds:stream` | Open an event stream from the URL on `doc`. |

Use direct paths like `$draft.title`. A malformed path is ignored for `ds:text`, `ds:show`, `ds:disabled` and `ds:bind`: text keeps its original, Booleans are false, and the field falls back to its local draft. An invalid `ds:send` path fails the submission instead. Custom views can read or write `plugin["$draft.title"]` (escape `$` in Kotlin). Swift Observation and Compose state track changes. Within one runtime, local screens share values until a new document loads or `runtime.close()` runs. Ordinary named fields need no plugin.

## Update a draft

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

The plugin replaces `order`, removes `books.b`, then applies the field’s value to `books.a.title`. Other signals survive. Only an explicit form response clears that form’s draft; sibling forms keep theirs, and background patches never clear drafts. An invalid signal object on a new document or form response leaves the current screen and draft intact.
