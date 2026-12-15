---
title: Inputs
sidebar:
  order: 12
---

Install [Controls](/plugins/controls) to use these fields offline or over HTTP.

## Elements

Declare `xmlns:ui="urn:bracket:controls"`. Every element below participates in normal `Registry.field` binding and named form submission. Use `name` for the submitted field, `value` for its initial string, and `label` for its label. `disabled="true"` disables interaction. Numeric bounds default to 0 and 100, non-finite bounds are ignored, reversed bounds are normalized, and extreme bounds are capped to keep controls usable.

| Element | Value contract | Attributes |
| --- | --- | --- |
| `ui:slider` | A decimal number serialized as a string | `min`, `max`, positive `step` |
| `ui:range-slider` | `lower,upper` decimal numbers | `min`, `max`, positive `step` |
| `ui:stepper` | A decimal number serialized as a string | `min`, `max`, positive `step` |
| `ui:chip` | `on` when selected; otherwise `off` | `label` |
| `ui:tri-state` | `on`, `off`, or `mixed` | `label` |
| `ui:toggle-button` | `on` when selected; otherwise `off` | `label` |
| `ui:search` | Search text, or the chosen option's `value` | `placeholder`, `autocomplete="true"`; direct `option` children supply suggestions (`value`, `label`) |

An unnamed field can edit another field through `bind`. Search matches option values and labels. Set initial values explicitly: submission uses the draft string, including an empty value, until the user edits it.

## Search over HTTP

```xml
<form id="filters">
  <ui:search name="q" value="Willows" placeholder="Find books" clear-label="Clear search">
    <behavior trigger="submit" action="navigate" verb="get" href="/books?sort=title"/>
  </ui:search>
</form>
```

Press **Search** to load `/books?sort=title&q=Willows`. Named fields replace matching query parameters. Return the current query in `value` so clearing it loads the unfiltered results with `q=`. When `value` starts empty, clearing unsent text only edits the field.

## Example

```xml
<form id="preferences">
  <ui:slider name="pages" label="Pages per day" min="5" max="80" step="5" value="25"/>
  <ui:range-slider name="budget" label="Budget" min="0" max="60" value="10,35"/>
  <ui:stepper name="queue" label="Books queued" min="0" max="12" value="3"/>
  <ui:chip name="fiction" label="Fiction" value="on"/>
  <ui:tri-state name="loaned" label="Include loaned" value="mixed"/>
  <ui:toggle-button name="favorites" label="Favorites only" value="off"/>
  <ui:search name="book" placeholder="Find a book" autocomplete="true">
    <option value="Piranesi" label="Piranesi"/>
  </ui:search>
</form>
```

See the [Inputs example](/source/examples/catalog/inputs.hxml).
