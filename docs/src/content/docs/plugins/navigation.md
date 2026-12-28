---
title: Navigation controls
sidebar:
  order: 17
---

Use `NativeScreen` from [Controls](/plugins/controls) for screen-level navigation. Put a `header` directly under `screen`, beside `body`; the host renders the header as native chrome and the body as scrolling content.

```xml
<header title="Lantern Books" stack="/books">
  <ui:menu label="Lantern Books">
    <item label="Switch shop" action="reset" href="/shops"/>
  </ui:menu>
  <ui:actions>
    <item label="Settings" icon="settings" action="present" href="/settings"/>
    <ui:menu label="More">
      <item label="Reading history" action="push" href="/books/history"/>
    </ui:menu>
  </ui:actions>
  <ui:bottom-bar selected="discover">
    <item name="discover" label="Discover" icon="book" action="tab" href="/books"/>
    <item name="saved" label="Saved" icon="heart" action="tab" href="/saved"/>
  </ui:bottom-bar>
  <ui:drawer label="Browse" close-label="Close">
    <item name="all-books" label="All books" icon="list" action="root"/>
  </ui:drawer>
</header>
<body>
  <text action="push" href="/books/42">The Wind in the Willows</text>
  <text action="present" href="/settings">Preferences</text>
</body>
```

## Tab history

Repeat the bottom bar on every root and detail. Set `selected` to the active item's `name` and `header stack` to its exact `href`. For example, `/books/42` still uses `stack="/books"` and `selected="discover"`.

Switching tabs remembers the route stack. Returning fetches the last screen again, without restoring form drafts. Tap the active tab to return to its root. To open another tab at its root, use `<text action="tab" href="/saved" root="true">All saved books</text>`.

Use `reset` when switching shops. It dismisses any modal and starts a new history for all tabs.

## Toolbar and modals

The header's `ui:menu` opens from the title. Inside `ui:actions`, an `item` is a toolbar button and a `ui:menu` opens its options. `icon` names map to platform symbols.

Use `present` on a toolbar item or row to open a native modal. Return a screen with `<header title="Settings" close-label="Close settings"/>`. Inside the modal, `push` opens a detail and Back returns to Settings. Close or `action="back"` at the modal root returns to the underlying screen.

The drawer lists tabs and its own items; `rootAction` handles items with `action="root"`. Inline `ui:tabs` uses a segmented picker on iOS and Material tabs on Android; `ui:rail` is Android-only.

Bracket controls should use platform-native components that fit their semantics. Prefer native navigation, menus, sheets, lists and controls over custom replicas; keep styling minimal and avoid imitating platform materials.

`ui:fab` places an action button over the trailing edge of its content.

## Links and sharing

Enable [device controls](/plugins/controls#device-controls) to open an HTTPS URL in the system handler or share text. Both require a tap.

```xml
<ui:link href="https://example.com/books" label="Online shop"/>
<ui:share text="A note for your reading group" label="Share"/>
```

To open links from existing buttons or menu items, register `installExternalLinks` separately for trusted documents. It accepts HTTPS by default. Opt into `mailto:` with `mail` or `tel:` with `phone`. The system handles composing mail and dialing. Unsupported schemes and HTTPS URLs with credentials are ignored.

```swift
registry.installExternalLinks(mail: true, phone: true)
```

```kotlin
import dev.bracket.controls.installExternalLinks

registry.installExternalLinks(context, mail = true, phone = true)
```

```xml
<text action="open-external" href="mailto:desk@example.com">Email the library</text>
```

Pass `action` to register a different name. The existing `ui:link` remains HTTPS-only.
