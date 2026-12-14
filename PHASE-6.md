# Phase 6: grouped lists and component coverage

`list` and `section-list` use the same row traversal for rendering and form
submission. `items` groups rows without changing their layout or key scope.
Keep item keys unique across the list. Use IDs for action targets and names
for form values. See [Compatibility](COMPATIBILITY.md) for the subset.

## Device checks

| Example | SwiftUI and Compose |
| --- | --- |
| [Reading list](examples/offline/reading.hxml) | Checked the headings and order of all three books. Tapping the Solaris cover showed 1961 and preserved the note and sharing switch. Android ran in airplane mode with no default network or Internet permission. The iOS simulator ran without a tunnel and captured no requests. |
| [Book club](examples/plain/shelf.templ) | Selected Audio, tapped All in the section title and turned on Bring a copy. Opened the guide and checked both grouped prompts and the direct Close guide row. Confirmed a preview for Dune. The Go handler returned “Audio · Story · Characters · Bringing a copy” and the guide closed on replacement. |

| Platform | Reading list | Book club |
| --- | --- | --- |
| SwiftUI | <img src="site/reading-ios.png" width="260" alt="This month and Up next with the year for Solaris"> | <img src="assets/phase-6/club-ios.png" width="260" alt="SwiftUI grouped choices and Dune preview"> |
| Compose | <img src="site/reading-android.png" width="260" alt="Offline sections with reading notes"> | <img src="assets/phase-6/club-android.png" width="260" alt="Compose grouped choices and Dune preview"> |

Revyl iOS builds: Reading list `2839789f-94f4-4543-8af2-18a62e6fd5b6`,
Book club `ab924cd6-f3fe-4291-96ff-18d8469fc9c2`. Android `assembleDebug`
and `lintDebug` and Go build, tests and vet passed.

## Component matrix

Run `make docs` and visit `/reference/components`. The [catalog](site/components.go)
maps 91 tasks to SwiftUI on iOS, Android Compose and the web. At Phase 6,
36 have dedicated APIs on all three platforms, 34 on two, 18 on one and 3
require composition everywhere. These are API comparisons, not visual parity
or a claim that every OS and browser version supports the same features.

Bracket covers 22 tasks through the renderer, runtime or optional controls.
Eight have partial support, six live in a host or example and 55 have no
shared API. The web still uses separate HTML. Checked search, category,
platform combinations, shared gap links and reset in the browser, including
the narrow stacked layout.

## Suggested next steps

1. **List updates.** Add targeted GET fragments and pagination. Check that
   inserting and reordering rows preserves the active field and scroll position.
2. **Forms and controls.** Start with shared gaps: sliders, date and time
   pickers, secure input, search and popovers. Build disclosure and accordion
   behavior around expanded state and accessible headings. Allow one open
   panel or several. Keep nonstandard controls in an optional namespace.
3. **Release candidate.** Profile long lists, check focus, large text and
   screen-reader behavior, then repeat the standalone and cross-client flows.

Prefer standard HXML when it expresses the interaction. A platform-specific
widget can stay in a host plugin until it has a useful shared contract.
