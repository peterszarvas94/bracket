---
title: Controls
sidebar:
  order: 2
---

This built-in renderer plugin adds menus and sheets. It works offline and needs no HTTP runtime.

## SwiftUI

Link `Bracket` and `BracketControls`. Create the registry once in the host.

```swift
import Bracket
import BracketControls

let registry = Registry()
registry.installControls()
```

## Compose

Add `implementation("dev.bracket:controls:0.1.0-local")` using the [local Maven setup](/docs/compose). For source builds include `:renderer` and `:controls`.

```kotlin
import dev.bracket.renderer.Registry
import dev.bracket.controls.installControls

val registry = Registry().apply { installControls() }
```

Pass the registry to `HXMLView` or `Runtime` before rendering.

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
