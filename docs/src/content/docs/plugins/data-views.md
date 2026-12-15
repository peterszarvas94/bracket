---
title: Data views
sidebar:
  order: 16
---

Install [Controls](/plugins/controls) to use the [Data views example](/source/examples/catalog/data-views.hxml).

## Elements

| Element | Markup | Behavior |
| --- | --- | --- |
| `ui:table` | Optional `<headers>` containing `<header>` cells, then `<items>` containing `<item>` rows; row children are cells. | Scrolls horizontally when columns exceed the available width. |
| `ui:tree` | Nested elements, typically `<view>` and `<text>`. | Starts expanded; each branch can be independently collapsed or expanded. |
| `ui:pages` | `<items>` containing `<item>` records and optional `page-size`. | Client-side paging; `page-size` defaults to 4 and is clamped to 1–100. |
| `ui:reorder` | `<items>` containing keyed `<item key="…">` rows. | Reorders locally by long-press drag on Android and drag-and-drop on iOS. Up/down buttons provide a non-drag alternative. |
| `ui:swipe` | `<items>` containing `<item action-label="…">` rows with a child `<behavior>`. | Swipe reveals or invokes the action; the behavior is dispatched with `context.send` on both platforms. Rows remain in the list. |
| `ui:sticky-list` | `<section>` elements with a `<section-title>` followed by rows. | Pins section headings while scrolling. |

Use unique, stable keys for reorder rows. Duplicate keys are disambiguated by
occurrence; rows without a key fall back to their `id`, then their position.
Data-view state is local to the rendered control: pagination, expansion and
reordering are not sent to a server.

The reorder and sticky-list viewports have a maximum height of 240 points or dp on both
platforms, keeping their nested scrolling bounded. Tables scroll horizontally;
tree and page contents participate in the surrounding scroll view. Hidden rows
and sections are omitted.
