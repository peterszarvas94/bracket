---
title: Layouts
sidebar:
  order: 11
---

Install [Controls](/plugins/controls) to use these layouts. Nested fields participate in the surrounding form.

All elements use `urn:bracket:controls`. Hidden children do not occupy layout space.

| Element | Attributes | Behavior |
| --- | --- | --- |
| `ui:grid` | `columns` (1–6, default 2), `gap` (0–128 dp/points, default 8) | Evenly sized native grid cells. |
| `ui:overlay` | `alignment`: `center` (default), `top`, `bottom`, `leading`, `trailing`, `top-leading`, `top-trailing`, `bottom-leading`, `bottom-trailing` | Stacks children in a shared area. |
| `ui:wrap` | `gap` (0–128, default 8) | Flows children onto additional rows. |
| `ui:split` | `compact="true"` | Side-by-side panels where space allows; stacks on narrow iOS layouts. With two children, compact mode gives the first panel any space the second leaves free. |
| `ui:resizable` | — | Draggable divider between the first two visible children, bounded to 25–75%. |
| `ui:fieldset` | `label` | Groups fields in a titled native surface. |
| `ui:safe-area` | `edge` (`top` or `bottom`, default `bottom`), `max-height` (default 320) | Pin direct children marked `inset="true"` inside a scrolling panel. The panel respects the safe area supplied by the host. |
| `ui:glass` | `platform="ios"` | iOS 26+ Liquid Glass; older iOS uses a translucent material. |
| `ui:dynamic-color` | — | Android 12+ wallpaper-derived Material colors; older Android uses the current Material theme. |

## Example

For aligned labels, give `text` a style with `minWidth` in points or dp. To show more detail in wide windows, use `<text wide-text="Thursday, 9 AM">Thu</text>`. The longer label appears at regular horizontal size on iOS and from 600 dp on Android.

```xml
<screen id="shelves" xmlns="https://hyperview.org/hyperview" xmlns:ui="urn:bracket:controls">
  <body>
    <ui:grid columns="2" gap="12">
      <text>Poetry</text>
      <text>New arrivals</text>
    </ui:grid>
  </body>
</screen>
```
