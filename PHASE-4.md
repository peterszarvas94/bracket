# Bracket · Phase 4: local HXML actions

The renderer handles six standard [Hyperview actions](https://hyperview.org/docs/reference_behavior_attributes)
without a runtime, server or plugin. Use an explicit `target` ID in the
rendered screen or subtree. See [compatibility](COMPATIBILITY.md#hxml)
for the supported inputs and limits.

## Device results · 14 December 2026

Base `8bf2d50` with local Phase 3 and 4 changes. SwiftUI ran on Revyl
and Compose on Asimov's Android emulator.

| Action | Result on both platforms |
| --- | --- |
| `toggle` | **Writing prompt** showed and hid the question. The note and switch retained their values. |
| `set-value` | **Clear note**, outside the form, cleared the nested text field. The switch stayed on. A new two-line note and the Finished status remained visible together. |
| `show`, `hide` | Opening **Discussion guide** twice kept one guide visible. **Close guide** hid it. Confirming a preview with the guide open restored the replacement form's initial hidden state. |
| `select-all`, `unselect-all` | **All** submitted Story and Characters. **None** removed both from the next preview. Dune, Audio and Bringing a copy survived both replacements. |

[Reading list](examples/offline/reading.hxml) ran in Android airplane mode
with no default network. iOS had no tunnel and captured no app requests.
[Book club](examples/plain/shelf.templ) used the Go server on port 8790.
The server logged four POSTs: one per confirmed preview, two per platform.

| Platform | Reading list | Book club |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-4/reading-ios.png" width="260" alt="Writing prompt and two-line note in SwiftUI"> | <img src="assets/phase-4/club-ios.png" width="260" alt="SwiftUI discussion guide with both topics selected"> |
| Compose | <img src="assets/phase-4/reading-android.png" width="260" alt="Writing prompt and two-line note in airplane mode"> | <img src="assets/phase-4/club-android.png" width="260" alt="Compose discussion guide with both topics selected"> |

Revyl iOS builds: Reading list `e9dd6d05-9a3b-4c39-acbc-937dffb55b2c`,
Book club `2a59d7e9-d0cb-4184-a231-606eb1e0a7dc`. Android `assembleDebug`
and `lintDebug` and Go build, tests and vet passed.
