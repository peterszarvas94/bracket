---
title: Feedback
sidebar:
  order: 18
---

Install [Controls](/plugins/controls) to show status and data in HXML.

```xml
<ui:rich-text>
  <text>Order </text><text weight="bold">confirmed</text>
</ui:rich-text>
<ui:progress value="0.5" label="Order progress"/>
```

## Elements

| Element | Attributes and content |
| --- | --- |
| `ui:rich-text` | Ordered `text` children. Use `weight="bold"` for emphasis. |
| `ui:icon` | `name` uses the same symbols as navigation items. `label` is the accessible name. |
| `ui:badge` | Short text displayed as a compact pill. |
| `ui:progress` | Determinate linear progress; `value` is from `0` to `1`, optionally supplied through `urn:bracket:bind`. `label` names the progress to assistive technology. |
| `ui:spinner` | Indeterminate activity indicator. Optional `label`. |
| `ui:gauge` | Goal indicator with `value` from `0` to `100`; can be bound. Optional `label`. |
| `ui:empty` | Empty state with `title`, `message` and `icon` (SF Symbol on iOS); Compose uses optional `glyph` text. |
| `ui:notice` | Inline message. Optional `icon` on iOS, `tone="error"` and `announce="true"` on both platforms. |
| `ui:chart` | Accessible horizontal bars. Put `item` children with `label` and `value` (`0`–`100`) inside; values may be bound. |

Bound numeric values resolve using `context.attribute(node, "value")`, so a `urn:bracket:bind` value takes precedence over the literal attribute. Invalid values use the lower bound and out-of-range values are clamped. Charts expose each label/value to accessibility services.

Return a notice inside a replacement fragment to keep a validation error next to the form. `tone="error"` adds an error symbol and theme-aware background. `announce="true"` requests a VoiceOver announcement on iOS and a polite live region on Android. The server still validates the form.

```xml
<view xmlns="https://hyperview.org/hyperview" xmlns:ui="urn:bracket:controls" id="feedback">
  <ui:notice tone="error" announce="true">Choose a weekday for pickup.</ui:notice>
</view>
```

For `ui:icon`, names such as `book`, `settings`, `privacy` and `next` map to native symbols on both platforms. Other names fall back to SF Symbols on iOS and `glyph` on Android.

Chart data is static markup apart from bound values; these controls do not provide animation, chart selection, or editing.

See the [Feedback example](/source/examples/catalog/feedback.hxml).
