---
title: Interactions
sidebar:
  order: 20
---

Enable [device controls](/plugins/controls#device-controls) for gestures and device actions.

## Elements

| Element | Attributes | Result |
|---|---|---|
| `ui:gesture` | `trigger="tap\|double-tap\|long-press\|swipe"` | Sends the first `<behavior>` action. Swipe is horizontal; vertical movement remains available to scrolling. |
| `ui:haptic` | `label` | Button press produces native feedback, then sends its first child action. |
| `ui:copy` | `label`, `value` | Copies only after an explicit button press. |
| `ui:shortcut` | `label`, `key`, optional `modifiers="command"` | iOS keyboard shortcut; Android key-up shortcut while the button is focused, without modifier support. Both retain a button fallback. |
| `ui:focus` | `name`, `label`, optional `placeholder` | Button moves focus to its editable text field. |
| `ui:announce` | `message` | Announces the text to assistive technology. |
| `ui:orientation` | `preferred="portrait\|landscape"` | Shows children only in the matching orientation. |
| `ui:motion` | none | Propagates an animation transaction on iOS, disabled when Reduce Motion is on. |
| `ui:drag-drop` | `value` | iOS-only local string drag source and matching drop target; displays a confirmation when dropped. |
| `ui:accessibility-focus` | `label` | iOS-only accessible focusable target. |

Android does not register `ui:motion`, `ui:drag-drop`, or `ui:accessibility-focus`; use platform-specific markup when those capabilities are needed there. Gesture and action controls respect disabled state. All `<behavior>` actions are dispatched using the renderer's `send` contract.

```xml
<ui:gesture trigger="tap">
  <behavior action="toggle" target="note"/>
  <text>Reveal note</text>
</ui:gesture>
<text id="note" hide="true">A good book leaves a bookmark.</text>
<ui:copy label="Copy ISBN" value="978-0-441-47812-5"/>
```

See the [Interactions example](/source/examples/catalog/interactions.hxml).
