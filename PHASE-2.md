# Bracket · Phase 2

**Status: verified locally.** [Phase 1](PHASE-1.md) shipped in PR #1.
See the [installation steps](README.md#standalone-hosts), [recovery contract](COMPATIBILITY.md#recovery)
and [Live books walkthrough](examples/live/README.md).

## Device results · 14 December 2026

Base `e0b5f22efba02a549ceba38a1382424f745916b6` plus local Phase 2 changes.
The iOS simulator ran on Revyl. Android 16 ran on Asimov. The browser
used stock Datastar JS 1.0.5. All server cases used the real Go handlers.

| Case | SwiftUI | Compose |
| --- | --- | --- |
| Reading list | SwiftPM Git revision `e0b5f22`, only `Bracket`. Two launches without a tunnel, no app requests captured. Edited a note and selected Finished. Simulator-wide airplane mode unavailable. | Maven `renderer` only. No `INTERNET` permission. Cold launches in airplane mode, no default network. Edited a note and selected Finished. |
| Book club | SwiftPM Git pin and local path builds resolved runtime and controls without Datastar. Both renamed prefixes rendered. Omitted controls and featured separately; suggestion form opened in each case. Cancel retained Dune with zero POSTs; confirm sent one POST. | Same module split, prefix and omission results. Menu selected Solaris, sheet showed the library. Cancel retained Dune with zero POSTs. Confirm sent one POST and replaced the form. Empty title produced an inline error. |
| Signals | Preview disabled and enabled without markup. Nested Solaris and missing Thursday merged; defaults preserved Paused. Deleting Solaris restored No pick. | Same. Tapping the disabled control on both platforms left the shared POST count at zero. |
| Reconnect | Stopped the server; saw Reconnecting and retained Kindred. Restarted it; the stream returned automatically. | Saw Reconnecting and retained Dune. Disconnecting all clients and changing the book brought all three back to Kindred with three live subscriptions, three new connections and no repeated writes. |
| Element patches | Script, selector, inner mode and missing target left the screen intact. Device logs showed four diagnostics. A multiline replacement displayed both chapters once. | Same; logcat recorded three invalid patches and one missing target. |
| Navigation | Wrong media type and missing body kept the shelf and draft. A relative POST reached `/books/preview`. Retry fetched `/events/b`. | Same. After navigation both clients left the shelf stream. Updating `book` left the meeting text intact despite the shared ID. |
| Unconfirmed POST | Wrong media type, wrong ID, dropped response and 35-second timeout retained the draft. | Same, with a 10-second read timeout. Each pair of taps added exactly two POSTs, including through a stream disconnect. |
| Overlapping errors | A failed GET followed by an invalid POST kept Solaris. Dismiss restored Retry; preview worked and Retry opened the meeting. | A failed GET followed by a timed-out POST kept Dune. Inputs were disabled in flight. Dismiss restored Retry and the meeting opened. |
| Bandcash | Confirmed one payment for Rehearsal room on iOS. The new expense disappeared from Outstanding on all three clients. | Corrected a zero amount and added 12,500 Ft on Android. Outstanding rose from 132,500 to 145,000 Ft. After payment, browser and both devices showed 132,500 Ft outstanding and 988,700 Ft cash. |

Both bundles contained the exact bytes from `examples/offline/reading.hxml`.
The hosts use in-memory drafts; a fresh launch starts from the bundle.
The Live books hosts resolved Datastar and the runtime without controls.
On the web, checking for a signal key before reading it fixed two differences:
an empty value that prevented `onlyIfMissing`, and a stale label after deletion.
The browser then matched both native clients.

Revyl iOS build IDs: Reading list `4f020c18-3df0-4225-933a-3540cfdb6b4f`,
Book club `9efedc04-fc01-415e-9c27-a83ade69bfe1` (local package) and
`4d604c33-0e01-4b9f-9233-974e2dcab092` (Git pin, build and dependency check),
Live books `a527a005-46da-4ad4-9a7c-a10be5840e1c` (overlapping errors),
Bandcash `45823617-7026-4535-a408-448777292fb1` (payment).

| Bundled Reading list | Failed navigation with a successful relative POST |
| --- | --- |
| <img src="assets/phase-2/reading-ios.png" width="260" alt="SwiftUI reading notes and Finished picker"> | <img src="assets/phase-2/recovery-ios.png" width="260" alt="SwiftUI Retry with Kindred preview and chapters"> |
| <img src="assets/phase-2/reading-android.png" width="260" alt="Compose reading notes in airplane mode"> | <img src="assets/phase-2/recovery-android.png" width="260" alt="Compose Retry with Dune preview and chapters"> |

## Goal

A developer can add Bracket to an existing SwiftUI or Compose app, open a
bundled screen, then use the same library to edit a remote screen without
losing work when a request fails. Prove this with Reading list and Book club
in clean host projects outside this checkout. Keep Bandcash as the live,
three-client example.

## 1. Close the Phase 1 verification gaps

At `e0b5f22`, the examples demonstrated offline rendering, custom controls,
plain form submission and live cross-client expense updates. Direct HTTP checks
also confirmed HTML/HXML negotiation, XML round trips with Unicode and reserved
characters, and matching expense counts on fresh web and native streams.
Opening a new HTTP connection does not prove that an app recovers automatically.

Run the following on the iOS simulator and Android emulator. Use the same
documents and real server responses on both. Record the revision, platform,
observed result and any discrepancy for each case.

| Example | Exercise | Expected result |
| --- | --- | --- |
| Book club | Rename the controls and featured element prefixes, keeping their URIs. Then omit each registration in turn. | Changing prefixes has no effect. Removing a plugin skips its elements; the standard suggestion form remains usable. |
| Book club | Add a Hyperview confirmation to the plain preview action. Cancel, then confirm. | Cancel leaves the draft and sends no request. Confirm sends one URL-encoded POST and replaces only the form. |
| Live form | Send a signal-only update to a bound button, then nested updates, `onlyIfMissing` and `null` deletion. | The button changes without a markup patch. Existing values survive defaults, missing values are filled and only the deleted key disappears. |
| Live form | Edit a field, update a different region, disconnect the stream, change server state and reconnect. | The draft survives. The client receives the latest state without replaying a POST or starting a second subscription. |
| Live form | Send a script patch, unsupported selector, non-outer mode and absent target, then a valid multiline patch. | Native clients skip each unsupported patch with a diagnostic. The next valid patch applies once. |

Use an opt-in stream for these cases, separate from the shared demo ledger.
Keep Book club runnable without Datastar. Send script cases to native clients
only. For the signal-only case, compare the same JSON on stock Datastar JS.

## 2. Make navigation and recovery predictable

In Phase 1, Swift changed `page` before the GET succeeded. Android committed
`path` after success but retried that old path. Both could leave the old
document visible while disagreeing about its URL.

Keep the displayed document's URL separate from the pending destination.
Commit a new URL, document, navigation stack and draft store together only
after a valid response. Keep same-origin requests and disabled redirects.

| Situation | Required behavior on both platforms |
| --- | --- |
| A link from `/books/a` to `/events/b` fails | Keep A and its edits. `href="preview"` still resolves to `/books/preview`. Retry requests `/events/b`. |
| A response has the wrong media type, a missing screen body or a mismatched fragment ID | Keep the current screen and drafts. Report the failed operation to the host. |
| A POST times out after the server may have accepted it | Preserve input. Distinguish an unknown outcome from validation. Never resubmit automatically. |
| The stream drops while a form is open | Reconnect the stream independently of form submission. Refresh shared regions without resetting the draft. |
| A previous page delivers a late event after navigation | Ignore it, even when both pages use the same target ID. |

Expose the operation and recovery options to hosts without requiring them to
compare localized error messages. Keep `RemoteScreen` usable with defaults.
Document any intentional differences between platforms.

## 3. Prove installation outside the repository

- **Swift:** resolve the repository by commit through Swift Package Manager.
  Build a host against `Bracket` alone, then add `BracketRuntime` and
  `BracketControls` for Book club. Exercise the package products directly;
  `ios/build.sh` compiles the source files with `swiftc`.
- **Android:** publish the four library modules to an isolated local Maven
  repository with dependency metadata. Build a separate Compose host using
  only artifact coordinates, without importing Bracket's Gradle projects.
- **Both:** inspect the resolved dependencies. Reading list must work offline
  with only the renderer. Book club must work without Datastar. Adding Datastar
  to the runtime must not pull in the controls plugin or either demo.

Document reproducible install and upgrade steps, minimum toolchain versions
and how to register a host-owned view. Keep the existing source checkout
workflow available for contributors.

## Done when

The verification table has results for both platforms, the recovery scenarios
pass in real hosts, and a fresh checkout can reproduce both external installs.
Repeat the Bandcash create-and-pay flow across web, iOS and Android and check
that totals converge. Update the guide and compatibility table with verified
behavior and include screenshots from the native runs.

Public package publication, full Hyperview support, additional server
frameworks and a production Bandcash rollout are separate decisions.

**Later demo polish:** Revisit subtle feedback for remote changes once the
renderer is stable. A local save and its live echo should never flash twice.
