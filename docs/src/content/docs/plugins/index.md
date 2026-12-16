---
title: Built-in plugins
sidebar:
  order: 1
prev: false
---

Enable only the plugins you need. The renderer handles bundled screens and local edits on its own. The HTTP runtime adds navigation, form submissions and fragment replacement without plugins.

| Plugin | Adds | Requires |
| --- | --- | --- |
| [Controls](/plugins/controls) | Layouts, forms, navigation, media and device actions | Renderer |
| [Datastar](/plugins/datastar) | Signals, JSON submissions and live updates | HTTP runtime |
| [Rich text](/plugins/rich-text) | Formatted notes and a native editor (experimental) | Renderer |

## How HXML extensions work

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
