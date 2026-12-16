---
title: Rich text
sidebar:
  order: 7
---

Use the experimental Rich text plugin to edit short formatted notes or display an HTML fragment. Try **Rich text** in the [catalog](/examples/catalog).

```xml
<form xmlns="https://hyperview.org/hyperview"
      xmlns:rich="urn:bracket:rich-text" xmlns:bind="urn:bracket:bind" id="book">
  <rich:editor name="notes" label="Notes" placeholder="Write a note…"
               value="&lt;p&gt;Meet on &lt;strong&gt;Friday&lt;/strong&gt;.&lt;/p&gt;"/>
  <rich:text bind:value="notes"/>
</form>
```

Tap the field to edit full-screen. **Done** updates the form draft. **Cancel** discards the local changes. The form submits one HTML string under `name`. For a standalone reader, set `value` instead of `bind:value`. Escape HTML as an XML attribute.

The default toolbar offers paragraph, heading and subheading, bold, italic, underline, strikethrough, bulleted and numbered lists and links. Set `toolbar="compact"` for just bold, italic and links. Both have undo and redo. The compact toolbar limits commands, not the formatting of existing content.

Localize editor actions with `*-label` attributes, for example `done-label="Listo"` and `cancel-label="Cancelar"`. The supported names are `edit`, `done`, `cancel`, `undo`, `redo`, `style`, `paragraph`, `heading`, `subheading`, `bold`, `italic`, `underline`, `strike`, `bullets`, `numbered`, `link`, `address`, `apply` and `remove`. Omitted labels use English.

Use paragraphs, line breaks, `h2`, `h3`, single-level lists, basic inline formatting and links. The native editors can normalize markup differently. Sanitize submitted HTML on the server before storing or displaying it. For a specialized document format, register a [custom field](/plugins/custom-plugins#connect-a-native-field).

## Install

**SwiftUI:** Add `BracketRichText` with Xcode 16 or later. It uses [TextEditor](https://github.com/nothingsh/TextEditor) (MIT).

```swift
import Bracket
import BracketRichText

let registry = Registry()
registry.installRichText()
```

**Compose:** Include `:renderer` and `:richtext`, then add `implementation(project(":richtext"))` or use the [local Maven setup](/docs/compose) with `dev.bracket:richtext:0.1.0-local`. The module uses [Compose Rich Editor](https://github.com/MohamedRejeb/compose-rich-editor) (Apache-2.0) and [jsoup](https://jsoup.org/) (MIT) for HTML compatibility.

```kotlin
import dev.bracket.renderer.Registry
import dev.bracket.richtext.installRichText

val registry = Registry().apply { installRichText() }
```

Pass the registry to your renderer or runtime. Include the license notices from `ThirdParty` when distributing the editors.
