# Phase 10: event files and private statements

The [SwiftUI](examples/session/Files.swift) and
[Compose](android/session/src/main/java/demo/sessions/Files.kt) hosts register
two elements with Bracket. Bandcash checks permissions, processes the upload
and generates the statement. The hosts handle file access and presentation.
Neither element needs signals or a change to the shared runtime.

| Host | Event files | Private statement | System share sheet |
| --- | --- | --- | --- |
| SwiftUI | <img src="assets/phase-10/files-ios.png" width="220" alt="Three files on Late Night Jazz Room on iOS"> | <img src="assets/phase-10/statement-ios.png" width="220" alt="Jordan Vale’s statement in PDFKit"> | <img src="assets/phase-10/share-ios.png" width="220" alt="Share sheet with Save to Files"> |
| Compose | <img src="assets/phase-10/files-android.png" width="220" alt="The same three files on Android"> | <img src="assets/phase-10/statement-android.png" width="220" alt="Riley Knox’s statement in PdfRenderer"> | <img src="assets/phase-10/share-android.png" width="220" alt="Sharing one PDF from the second page"> |

## Reproduce the development integration

Use the [signed-in hosts](PHASE-7.md) with the isolated [Phase 9 seed](PHASE-9.md)
and Bandcash `6884ac14`. The development-only HXML views live in the separate
Bandcash checkout. Use two admins with linked members in **Seed Data Lab**.

1. Link the expense list to the band’s events with `push`. In `event.IndexPage`
   render `EventsData.Events` as keyed rows linking to `EventTabFiles`. For
   a linked member include `files:statement` on the index.
2. In `event.ShowPage` render the current event and `EventData.Attachments`
   on the Files tab. Include `files:attach` only when `eventAttachmentsProps`
   supplies an upload URL. Use the actual IDs in these paths:

   ```xml
   <files:statement xmlns:files="urn:bandcash:files"
                    href="/groups/GROUP/me/statement/pdf"/>
   <files:attach xmlns:files="urn:bandcash:files" action="navigate"
                 href="/groups/GROUP/events/EVENT/files"/>
   ```

3. Pick one PDF, JPEG or PNG up to 10 MiB. The host posts the `file` part
   to the event’s Files URL plus `/upload`, with session cookies, Origin and
   the CSRF header. Only a 303 to the same Files URL triggers a refresh.
4. Open **My statement**. The host requests a PDF using the signed-in cookie
   store. SwiftUI shares in-memory PDF data. Android renders one page at a
   time and grants read access to a single file through a non-exported
   provider. It removes the temporary directory when the preview closes.

## Device results

- On Asimov Android and Revyl iOS, closing the picker sent no upload. After
  selecting files, both phones, Chrome and SQLite showed `schedule.pdf`,
  `winter.png` and `cover.png` on **Late Night Jazz Room #365**.
- A local proxy dropped a successful 303 after Bandcash stored `cover.png`
  on [Android](assets/phase-10/unconfirmed-android.png) and `schedule.pdf`
  on **Festival Side Stage #1** on [iOS](assets/phase-10/unconfirmed-ios.png).
  **Check files** issued a GET. The proxy saw one POST per selection and
  SQLite showed one copy of each file on its event.
- Removing the member links after the events screen loaded returned 404
  on both statement requests. Both showed **Access denied**. After restoring
  the links, the proxy cut each PDF after 1,024 bytes. Neither opened.
  **Retry statement** fetched a complete PDF on each device.
- Linking the accounts to two different seeded members with 39 events
  produced distinct two-page statements. Both share sheets offered a file.
  Android’s print preview read both pages, and the app’s statement cache
  was empty after closing. We dismissed the sheets without sending a file.
