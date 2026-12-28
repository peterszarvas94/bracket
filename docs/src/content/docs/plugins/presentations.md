---
title: Presentations
sidebar:
  order: 14
---

Install [Controls](/plugins/controls) to add native pop-ups and transient feedback.

## Elements

Declare `xmlns:ui="urn:bracket:controls"`. All child actions use the renderer's normal visibility, enabled, and action handling.

| Element | Attributes | Behavior |
| --- | --- | --- |
| `ui:context-menu` | `label` | Long-press the label to see its actions. |
| `ui:submenu` | `label` | Nested menu with visible child actions. |
| `ui:popover` | `label` | Button-triggered popover with arbitrary content. |
| `ui:dialog` | `label`, `title`, `close-label` | Custom modal content with a dismiss button. |
| `ui:full-screen` | `label`, `close-label` | Full-screen content with a dismiss button. |
| `ui:tooltip` | `label`, `message` | Tap the labeled control to reveal its message; tap the message to dismiss. |
| `ui:snackbar` | `message`, `action-label`, `popup` | Inline message with an optional first-child action. In `NativeScreen`, use `popup="true"` and a fresh `id` for a temporary bottom notification without an action. |
| `ui:inspector` | `label`, `close-label` | iOS 17+ inspector panel, opened and dismissed from its controls. |

Use `hide="true"` and actions such as `show` or `hide` for content visibility. The inspector is iOS-only. Popovers may be presented as a dropdown where the platform does not provide a matching popover.

See the [Presentations example](/source/examples/catalog/presentations.hxml).
