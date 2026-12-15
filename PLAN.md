# Bracket

1. **Don’t fight the platform.** SwiftUI and Compose own screens, navigation,
   gestures and lifecycle. Wrap native behavior lightly. If a feature needs a
   workaround to make both platforms behave identically, reconsider the feature.
2. **Hypermedia is the network protocol.** The server sends content, links
   and available actions. The device decides how they look and feel. Serve
   HTML and HXML from the same data and actions. Native hosts run no scripts.
3. **State in the right place.** The backend owns business rules, permissions
   and saved data. A screen owns its draft. A control owns focus, animation
   and whether its picker is open. Give each value one owner.
4. **Prefer deletion over abstraction.** Before adding an interface, ask
   whether the responsibility belongs in Bracket at all.

## How we build

Start with one real workflow. Use the smallest primitives that work alone
and together. Add an abstraction only when the simple version falls short.

- **Rendering:** a bundled document works offline with the renderer alone.
- **Forms:** `name` owns a value, `bind` shares it, a callback reports an
  event. Use native controls for richer interactions. Datastar is optional.
- **Navigation:** `push`, `navigate` and `back` express intent. Use one
  platform stack. Back works offline. A failed refresh never undoes a gesture.
- **HTTP:** use the native client. Check the response before replacing a
  screen or form. Keep rejected edits. Retry reads, never replay a write.

## Verified in development

[Native-first report](reports/native-first/index.html) · Open the HTML file
locally for the changes, tradeoffs, device screenshots and verification matrix.
Both hosts kept local drafts and recovered the filtered expense list after
an offline Back. Android’s edge gesture and the iOS Back button worked.
The iOS edge gesture still needs a physical-device check.

**Live data comes last, if needed.** Prove the ordinary request first.
The server decides what changed and who can see it. The optional stream
can reconnect without replaying writes.

Bandcash root and session experiments stay development-only. The
[root demo](ui/native.templ) runs an in-memory dashboard with app-owned native
controls; the [session host](examples/session/Sessions.swift) and
[Android session](android/session/src/main/java/demo/sessions/Sessions.kt)
sign in to a separate Bandcash development server to test cookies, permissions,
typed writes and file transfer.

## Source

| | SwiftUI | Compose |
| --- | --- | --- |
| Renderer | [Renderer.swift](Sources/Bracket/Renderer.swift) | [Renderer.kt](android/renderer/src/main/java/dev/bracket/renderer/Renderer.kt) |
| Navigation and HTTP | [Runtime.swift](Sources/BracketRuntime/Runtime.swift) · [HTTP.swift](Sources/BracketRuntime/HTTP.swift) | [Runtime.kt](android/runtime/src/main/java/dev/bracket/runtime/Runtime.kt) · [Http.kt](android/runtime/src/main/java/dev/bracket/runtime/Http.kt) |
| Native field | [DateField.swift](examples/fields/DateField.swift) | [DateField.kt](examples/fields/DateField.kt) |
| Signed-in host | [Sessions.swift](examples/session/Sessions.swift) | [Sessions.kt](android/session/src/main/java/demo/sessions/Sessions.kt) |

[Supported behavior](COMPATIBILITY.md) · [Book club](examples/plain/shelf.templ) · [Bandcash demo](ui/native.templ) · [Earlier decisions and device results](https://github.com/peterszarvas94/bracket/blob/992b3c4b250daee839e295ba8f0c321840232c89/PLAN.md#verification-history)
