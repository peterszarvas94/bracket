---
title: Pickers
sidebar:
  order: 13
---

For a list of options, use a [searchable picker](/docs/navigation-and-forms#search-a-long-list). Install [Controls](/plugins/controls) to use native date, time, date-range and color fields. Edits update the draft and submit as strings.

## Fields

```xml
<form id="visit">
  <ui:date name="visit-date" label="Visit date" value="2026-12-20"/>
  <ui:time name="arrival" label="Arrival" optional="true" default-value="14:30"/>
  <ui:date-range name="reading-window" label="Reading window"
                 start-label="Opens" end-label="Closes"
                 value="2026-12-20/2026-12-27"/>
  <ui:color name="bookmark" label="Bookmark color" value="#356859"/>
</form>
```

Declare `xmlns:ui="urn:bracket:controls"` on the document root. All four fields support `name`, `label`, `value` and `disabled="true"`. Date ranges also accept optional `start-label` and `end-label` attributes to set the full labels for each date. Without them, the labels remain “{label} · Start” and “End”.

Dates and times use labeled rows. On Android, tap the value, icon or label to open the system dialog. On iOS, use the compact system picker. A date range groups two rows in one field.

Set `optional="true"` on `ui:date` or `ui:time` to show a switch. When off, the field submits an empty string. Turning it on restores the last selection or uses `default-value`, falling back to the device's current date or time.

| Field | Submitted string | Empty or invalid input |
| --- | --- | --- |
| `ui:date` | `YYYY-MM-DD` | Android shows a dash until a date is selected. iOS displays a default date. |
| `ui:time` | `HH:mm` (24-hour) | Android shows a dash until a time is selected. iOS displays a default time. |
| `ui:date-range` | `YYYY-MM-DD/YYYY-MM-DD` (start/end) | A single valid date supplies both endpoints. Moving either endpoint past the other moves both to the selected day. |
| `ui:color` | `#RRGGBB` (uppercase, no alpha) | Empty or invalid values use a default color. Android edits RGB channels with sliders and applies changes only on Confirm. |

Date values are calendar days rather than instants; iOS uses UTC for display and conversion, while Android uses `LocalDate` and does not apply a time zone. Dates are limited to years 1–9999. Invalid values do not crash rendering. Initialize fields with valid values when the form must submit a complete value. A disabled field cannot be edited.
