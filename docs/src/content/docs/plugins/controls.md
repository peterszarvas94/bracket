---
title: Controls
sidebar:
  order: 2
---

Use [the catalog](/examples/catalog) to try these controls on a simulator or emulator. The plugin works with bundled and remote HXML.

| `installControls()` | Examples |
| --- | --- |
| [Layouts](/plugins/layouts) | Grids, overlays, wrapping rows and split panels |
| [Inputs](/plugins/inputs) | Sliders, steppers, chips and search |
| [Pickers](/plugins/pickers) | Dates, times, ranges and colors |
| [Presentations](/plugins/presentations) | Menus, sheets, dialogs and inspectors |
| [Scrolling](/plugins/scrolling) | Accordions, pagers and pull to refresh |
| [Data views](/plugins/data-views) | Tables, trees, pagination and reorderable rows |
| [Navigation](/plugins/navigation) | Tabs, bars, rails and drawers |
| [Feedback](/plugins/feedback) | Rich text, badges, gauges and charts |

## SwiftUI

Link `BracketControls`, which depends on `BracketRuntime` and `Bracket`. Create the registry once in the host and use `NativeScreen` for screen-level navigation.

```swift
import Bracket
import BracketControls

let registry = Registry()
registry.installControls()
NativeScreen(runtime: runtime) { showRoot() }
```

`NativeScreen` renders a direct screen `header` as native navigation chrome and its sibling `body` as scrolling content. The optional closure handles `action="root"` items.

## Compose

Add `implementation("dev.bracket:controls:0.2.1")` using the [local Maven setup](/docs/compose). Controls expose `NativeScreen` and depend on the matching runtime artifact. For source builds include `:renderer`, `:runtime` and `:controls`.

```kotlin
import dev.bracket.renderer.Registry
import dev.bracket.controls.installControls

val registry = Registry().apply { installControls() }
NativeScreen(runtime, rootAction = ::showRoot)
```

`NativeScreen` renders a direct screen `header` as native navigation chrome and its sibling `body` as scrolling content. The optional callback handles `action="root"` items.

Pass the registry to `HXMLView` or `Runtime` before rendering. Register each group once.

## Device controls

For trusted documents, call `registry.installDeviceControls()` to enable [media](/plugins/media), [file and photo selection](/plugins/selection), [gestures and device actions](/plugins/interactions), [external links and sharing](/plugins/navigation). In Kotlin, import `dev.bracket.controls.installDeviceControls`.

This group is independent of `installControls()`. Remote images need an explicit [host allowlist](/plugins/media#remote-image). To upload a file, give `ui:file-picker` a same-origin `upload` path. Use `crop="square"` for a square image or `crop="free"` to retain the original aspect ratio. The user can pan and zoom before confirming.

## Document previews

`installControls()` registers `ui:zoom-image` and `ui:pdf-preview`. With `RemoteScreen`, both use the current session and accept only same-origin responses without redirects. A standalone `HXMLView` requires a download callback. Images are limited to 20 MB and PDFs to 30 MB. Use `error-label` to customize the failure message.

```xml
<ui:zoom-image href="/books/cover.jpg" label="Cover" />
<ui:pdf-preview href="/books/sample.pdf" previous-label="Previous" next-label="Next" />
```

## Selection totals

Set `max-selected` on a form to cap the total number of checked options across its `select-multiple` fields. `selection-total="count"` shows the count and `selection-total="amount"` adds the selected options’ integer `amount` attributes. These labels update locally. Validate the submitted selections on the server.

## Elements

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

In a `NativeScreen` header, an action menu can also copy text or open the system share sheet. Use `text` to share a message or `href` to download and share a file from the app's origin.

```xml
<ui:actions>
  <ui:menu label="More">
    <ui:copy label="Copy title" value="Reading notes" />
    <ui:share label="Share title" text="Reading notes" />
    <ui:share label="Share PDF" href="/notes.pdf" />
    <divider />
    <item label="Edit notes" icon="edit" action="push" href="/notes/edit" />
  </ui:menu>
</ui:actions>
```
