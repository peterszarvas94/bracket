# Phase 11: edit event participants

The [signed-in hosts](PHASE-7.md) used the same Bandcash draft and save
handlers as Chrome. The optional Datastar plugin now reads `ds:signals` on
the root of a form response. This lets a server return a new row order,
remove stale keys and keep metadata that has no visible field.

| Host | Duplicate member | Saved participants |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-11/rejected-ios.png" width="240" alt="Both Quinn rows retained after rejection"> | <img src="assets/phase-11/saved-ios.png" width="240" alt="Morgan and Quinn on Festival Side Stage"> |
| Compose | <img src="assets/phase-11/rejected-android.png" width="240" alt="Riley’s copied payout and note after rejection"> | <img src="assets/phase-11/saved-android.png" width="240" alt="Casey and Riley on Late Night Jazz Room"> |

## Reproduce the development integration

Use the [Phase 10 setup](PHASE-10.md) with Bandcash `6884ac14`, an isolated
copy of **Seed Data Lab** and three admin accounts. The HXML templates and
content negotiation live in the separate Bandcash development checkout.

1. Link each event to its Participants tab. Offer **Edit All Participants**
   to admins with write access. In `EditEventParticipantsPage`, seed the
   HXML document from `participantSignalMap`. Bind the member picker, cut,
   expense and note to `$rows.ROW_ID.memberId`, `.amount`, `.expense` and
   `.note`. Keep the row state and payment metadata in the draft.
2. Send `$rows $rowOrder` to `POST …/participants/draft/rows`. Put `action`
   and the target `row` in the URL for native requests. Pass these to the
   existing `applyDraftAction`. Return the replacement `participants` form
   with the updated signal map. New rows get generated IDs. A removed new
   row gets a `null` patch; a removed saved row stays in the payload as
   `to_delete` but has no visible fields.
3. Use **Save All** to PUT the same two signals to `…/participants`.
   `SaveParticipantsBulk` checks membership and validates the whole draft.
   The native clients follow the 303 with a GET. Chrome uses the existing
   Datastar response and browser navigation.

## Results

- On Asimov Android and Revyl iOS, a local relay damaged `ds:signals` in
  one successful **Copy** response per device. Both kept the original row
  and unsaved note. A fresh **Copy** duplicated the values with no member
  selected. Adding and removing a blank row preserved the other edits.
- Selecting the original member again returned 422 on both devices.
  SQLite still showed one unchanged participant per event. After selecting
  a different member and editing the amounts, both saves succeeded. Each
  phone opened the other’s event and saw the saved rows. Reopening the
  [iOS editor](assets/phase-11/editor-ios.png) showed both sets of values.
- Chrome added Alex to the jazz event and copied Morgan’s payout to Alex
  on the festival event. On iOS, cancelling a pending deletion restored
  Alex on the next GET. Saving the deletion on iOS for jazz and on Android
  for the festival removed just Alex. Chrome and SQLite agreed on these
  final rows, all unpaid:

| Event | Member | Cut (€) | Expense (€) | Note |
| --- | --- | ---: | ---: | --- |
| Late Night Jazz Room #365 | Casey Stone #2 | 8,300 | 85 | Soundcheck |
| Late Night Jazz Room #365 | Riley Knox #5 | 24,087 | 416 | Soundcheck |
| Festival Side Stage #1 | Morgan Hale #3 | 7,250 | 125 | Rehearsal |
| Festival Side Stage #1 | Quinn North #7 | 21,235 | 255 | Rehearsal |
