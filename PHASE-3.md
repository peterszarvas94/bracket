# Bracket · Phase 3: native forms

The [renderer](COMPATIBILITY.md#hxml) now handles multiline text, switches
and single or multiple choices. The runtime collects fields inside layout
containers and preserves repeated names in URL-encoded POSTs. An explicit
empty selection overrides the initial `selected` attributes.

## Device results · 14 December 2026

Base `8bf2d50` with local changes. SwiftUI ran on a Revyl iOS simulator
and Compose on Asimov's Android emulator.

| Case | Result on both platforms |
| --- | --- |
| [Reading list](examples/offline/reading.hxml) | Entered a two-line note, chose Finished and switched on Share at book club. All three edits remained visible together. Android had airplane mode on, no default network and no Internet permission. iOS had no tunnel and captured no app requests. |
| [Book club](examples/plain/shelf.templ) | Selected Audio, Story and Characters and enabled Bring a copy. Submitting without a title returned an inline error with all choices intact. |
| Confirm and replace | Cancel kept Dune without a POST. Confirm sent one POST. The Go preview returned Dune, Audio, both topics and Bringing a copy. |
| Clear selections | Tapping Audio again kept the single choice. Clearing both topics and turning off the switch left just Audio in the next summary. |

| Platform | Reading list | Book club |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-3/reading-ios.png" width="260" alt="Two lines of notes, Finished and sharing enabled"> | <img src="assets/phase-3/club-ios.png" width="260" alt="SwiftUI preview with both topics"> |
| Compose | <img src="assets/phase-3/reading-android.png" width="260" alt="Offline Android notes, Finished and sharing enabled"> | <img src="assets/phase-3/club-android.png" width="260" alt="Compose preview with both topics"> |

Revyl iOS builds: Reading list `8f0e49dd-b0dd-446d-b357-1718e45ab3e7`,
Book club `2b8ae959-b54c-411b-bdfc-1fc31411ce9b`. The Bandcash host also
compiled (`cbe613be-6c60-465f-a4f7-ccc0941cafe2`). Android `assembleDebug`
and `lintDebug` and Go build, tests and vet passed.
