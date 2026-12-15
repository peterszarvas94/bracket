---
title: Scrolling
sidebar:
  order: 15
---

Install [Controls](/plugins/controls) to use disclosures, scrollers, paging, carousels and pull to refresh.

## Elements

Use the `ui` namespace (`urn:bracket:controls`). These controls are structural containers and their direct child elements participate in any enclosing form. Give every vertical scroller a finite viewport; avoid nesting vertical scrollers.

```xml
<ui:disclosure label="Opening hours">
  <text>Every day, 9 am–7 pm.</text>
</ui:disclosure>

<ui:accordion>
  <view label="New arrivals"><text>Freshly shelved.</text></view>
  <view label="Staff picks"><text>Recommended reads.</text></view>
</ui:accordion>

<ui:scroll axis="vertical" max-height="240" scroll-to="shelf-two" scroll-label="Find shelf two">
  <view id="shelf-one"><text>Shelf one</text></view>
  <view id="shelf-two"><text>Shelf two</text></view>
</ui:scroll>

<ui:pager height="220">
  <view><text>First page</text></view>
  <view><text>Second page</text></view>
</ui:pager>

<ui:carousel><view><text>Featured title</text></view></ui:carousel>

<ui:refresh>
  <text id="new-note" hide="true">New shop news.</text>
  <behavior action="toggle" target="new-note"/>
</ui:refresh>

<ui:collapsing-toolbar title="Booksellers' notes" platform="android">
  <text>Stories from the shop.</text>
</ui:collapsing-toolbar>
```

`ui:disclosure` accepts `label` and optional `open="true"`; `ui:accordion` shows at most one direct child at a time and reads each child's `label`. `ui:scroll` accepts `axis="horizontal"` or `"vertical"` (vertical is the default). A vertical scroller has a bounded viewport controlled by `max-height` (default 320 dp/pt). Direct children with IDs can be targeted using `scroll-to`; `scroll-label` sets the button label. Direct child IDs are the only scroll targets. Android draws a scrollbar from live scroll state. `ui:pager` accepts a `height` (default 220 dp/pt) and provides swipe paging plus working Previous/Next controls. `ui:carousel` is a horizontally touch-scrollable row.

`ui:refresh` owns a bounded vertical scroller (`max-height`, default 320). Pull to dispatch its first direct `behavior` child. For a fresh document, use `<behavior action="navigate" href="/books"/>`. The pull indicator does not wait for the HTTP response.

`ui:collapsing-toolbar` collapses as the content scrolls. Use `platform="android"` and set `title`.
