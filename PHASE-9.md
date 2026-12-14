# Phase 9: find and edit expenses

Two admins edited **#EXP-26-270** in Seed Data Lab. Both returned to the
same position on page 2 of 66 rental results. The list showed the saved
expense from a new GET.

| Host | Filter and page | Rejected title | Back after saving |
| --- | --- | --- | --- |
| SwiftUI | <img src="assets/phase-9/page-ios.png" width="220" alt="Rental results, page 2 on iOS"> | <img src="assets/phase-9/rejected-ios.png" width="220" alt="Empty title and March 20 retained"> | <img src="assets/phase-9/return-ios.png" width="220" alt="March van rental at the original position on iOS"> |
| Compose | <img src="assets/phase-9/page-android.png" width="220" alt="Rental results, page 2 on Android"> | <img src="assets/phase-9/rejected-android.png" width="220" alt="Rejected title with the changed date"> | <img src="assets/phase-9/return-android.png" width="220" alt="March van rental at the original position on Android"> |

## Reproduce the development integration

Use the [signed-in hosts](PHASE-7.md) and [expense detail](PHASE-8.md)
with Bandcash `6884ac14`. The isolated database was a copy of the Phase 8
seed with an active development subscription for **Seed Data Lab**. Its
300 expenses and two admin accounts exercise the default 50-row page size.

1. In the development HXML list, use `table.BuildTableQueryURLWith` with
   the current `ExpensesData.Query` and `expense.TableQuerySpec()`. Link
   searches to page 1 and keep the search on Previous and Next. Use
   `navigate` for these links and `push` for the detail and edit URLs.
2. Negotiate HXML in the guarded `EditExpensePage`. Seed `ds:signals` on
   `doc` with `utils.JSONString(data.Signals)`. Bind a text field to
   `$inputs.title.value` and the session host's date picker to
   `$inputs.date.value`. Set their `value` attributes from `PageState`.
   The amount, paid flags, wallet and description travel with the form
   using the same input structure as HTML.
3. Use `action="replace" verb="put" ds:send="$inputs" target="edit"`
   with the expense resource URL. The hosts supply CSRF headers. The
   existing `expense.Update` validates and saves the edit. Its `303`
   points to the preceding detail URL, so the GET replaces the editor
   with that detail. Use `back` for Cancel and for returning to results.

## Device results

- On Asimov Android, changing March 19 to March 20 and clearing the title
  returned `422`. The new date stayed in the form. SQLite still showed
  March 19. Correcting the title saved both changes. Android system Back
  returned to `?page=2&search=rental` with the row at y=1159 pixels.
- On Revyl iOS the first attempt restored the query but scrolled to the
  top. After switching to offset restoration, we repeated the rejection
  and saved **March van rental**. The row returned at y=482 points, the
  same position as before opening it.
- On both devices, enter another title, stop the server and cancel.
  The failed GET left the unsaved text visible. After restart, Retry
  loaded the saved detail without a PUT. Back restored the list again.
- Chromium's desktop list and narrow detail, both phones and SQLite
  agreed on **March van rental**, **March 20, 2026** and **€15,768**.
  The expense was unpaid in the Live wallet. The description still read
  “one-off event expense”.

History keeps URLs and scroll position in memory. It does not cache private
documents or restore discarded forms. If the sort order or row heights
change, the same offset can show different records.
