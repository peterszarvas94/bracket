---
title: Custom plugins
sidebar:
  order: 6
---

Built-in and app-defined plugins use the same extension points. Register each name once before rendering. Give each runtime or host its own registry; a runtime installs its plugin into that registry. Do not share a plugin instance between runtimes. XML elements and attributes match by namespace URI and local name, regardless of prefix.

## Add a native element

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

Pass the registry to `HXMLView` or `Runtime`. The children inherit the current form, styles and action dispatcher. The [Kyoto example](/examples/kyoto) registers `trip:guide` this way: its tabs, sidebar, sheets and controls are app-owned native code, while built-in HXML elements remain the renderer’s. See Book club’s [Swift](/source/examples/plain/Club.swift) and [Kotlin](/source/android/plain/src/main/java/demo/club/Club.kt) hosts for a simpler custom element.

Use `registry.container` instead of `registry.element` for a layout whose children should participate in the enclosing form. It takes the same arguments. Bindings and submission traverse those children even when the layout is collapsed.

## Connect a native field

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

An optional [Datastar](/plugins/datastar) `ds:bind` supplies the binding instead of the local draft; missing signals start empty (off for a switch), and malformed paths fall back to the local draft. `name` still controls plain form submission, while `ds:send` selects signals for JSON. A field without a name or binding only displays its initial value.

## Bind a component attribute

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

For direct access to a field, `context.binding("day")` returns a SwiftUI binding or a Compose value and edit callback. See the [SwiftUI](/source/examples/fields/DateField.swift) and [Compose](/source/examples/fields/DateField.kt) date adapters in [Book club](/examples/book-club).

## Choose an extension point

- `Registry.element` supplies a native view for a tag.
- `Registry.field` connects a native control to a single string value.
- `Registry.attribute` changes presentation or input bindings.
- `Registry.behavior` handles an action by name.
- Use `RuntimePlugin` only for protocol work. Implement just the hooks you need. For example, a JSON encoder can implement `body` alone and return `nil` or `null` for ordinary forms.
