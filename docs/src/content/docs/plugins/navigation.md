---
title: Navigation controls
sidebar:
  order: 17
---

Install [Controls](/plugins/controls) for local navigation. To open another screen, give an `item` a [navigation action](/docs/navigation-and-forms).

```xml
<ui:tabs>
  <item label="Featured"><text>Staff picks</text></item>
  <item label="New"><text>Fresh arrivals</text></item>
</ui:tabs>
<ui:drawer label="Browse">
  <item label="All books" action="push" href="/books"/>
</ui:drawer>
```

`ui:tabs` and Android’s `ui:rail` show the selected item’s children. Each selection also dispatches the item's optional action. `ui:drawer`, `ui:breadcrumbs` and `ui:bottom-bar` use the same labeled items for actions.

`ui:bar` shows a `title` and child controls. `ui:fab` places an action button over the trailing edge of its content. These controls sit in document order; the host owns fixed screen chrome.

## Links and sharing

Enable [device controls](/plugins/controls#device-controls) to open an HTTPS URL in the system handler or share text. Both require a tap.

```xml
<ui:link href="https://example.com/books" label="Online shop"/>
<ui:share text="A note for your reading group" label="Share"/>
```
