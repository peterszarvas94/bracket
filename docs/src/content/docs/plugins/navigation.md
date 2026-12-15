---
title: Navigation controls
sidebar:
  order: 17
---

Use `NativeScreen` from [Controls](/plugins/controls) for screen-level navigation. Put a `header` directly under `screen`, beside `body`; the host renders the header as native chrome and the body as scrolling content.

```xml
<header title="Lantern Books">
  <ui:menu label="Lantern Books">
    <text action="navigate" href="/saved">Saved books</text>
  </ui:menu>
  <ui:bottom-bar selected="discover">
    <item name="discover" label="Discover" icon="book" action="navigate" href="/"/>
    <item name="saved" label="Saved" icon="heart" action="navigate" href="/saved"/>
  </ui:bottom-bar>
  <ui:drawer label="Browse" close-label="Close">
    <item name="all-books" label="All books" icon="list" action="root"/>
  </ui:drawer>
</header>
<body><text>Screen content</text></body>
```

`ui:bottom-bar` uses a native tab bar and dispatches each item’s navigation action. `icon` names map to platform symbols when available. The drawer lists tabs and its own items; `rootAction` handles items with `action="root"`. `ui:menu` becomes a native title menu. Inline `ui:tabs` uses a segmented picker on iOS and Material tabs on Android; `ui:rail` is Android-only.

Bracket controls should use platform-native components that fit their semantics. Prefer native navigation, menus, sheets, lists and controls over custom replicas; keep styling minimal and avoid imitating platform materials.

`ui:fab` places an action button over the trailing edge of its content.

## Links and sharing

Enable [device controls](/plugins/controls#device-controls) to open an HTTPS URL in the system handler or share text. Both require a tap.

```xml
<ui:link href="https://example.com/books" label="Online shop"/>
<ui:share text="A note for your reading group" label="Share"/>
```
