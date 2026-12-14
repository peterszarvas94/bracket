# Bracket compatibility

The tables describe the supported native subset;
the browser uses stock Datastar JS. The renderer does not embed a browser or
evaluate JavaScript.

## HXML

Use UTF-8 XML with the default namespace `https://hyperview.org/hyperview`.
Use one root per response and declare namespaces on standalone fragments.
No DTDs. The parser limits nesting to 128 elements.

| HXML | SwiftUI | Compose | Package |
| --- | --- | --- | --- |
| `doc`, `screen`, `body`, `header`, `view` | Stacks | Columns and rows | Renderer |
| `text` | Text or button | Text or button | Renderer |
| `image` | App bundle or data URI | App assets or data URI | Renderer |
| `list`, `item`, `items` | Lazy vertical stack | Vertical column | Renderer |
| `section-list`, `section-title` | Inline headings and keyed rows | Inline headings and keyed rows | Renderer |
| `styles`, `style`, `style="a b"` | Named rules | Named rules | Renderer |
| `form`, `text-field` | Single-line or multiline text field | Single-line or multiline outlined field | Renderer |
| `picker-field`, `picker-item` | Picker | Dropdown | Renderer |
| `switch` | Toggle | Switch | Renderer |
| `select-single`, `option` | Single-choice buttons | Radio buttons | Renderer |
| `select-multiple`, `option` | Checkable buttons | Checkboxes | Renderer |
| `behavior`, press attributes | Local action or host callback | Same | Renderer |
| `show`, `hide`, `toggle` | Target visibility | Same | Renderer |
| `set-value` | Text, picker, switch, single choice | Same | Renderer |
| `select-all`, `unselect-all` | Bulk selection | Same | Renderer |
| `alert` with cancel and confirm options | Confirmation dialog | Alert dialog | Renderer |
| `push`, `back`, `navigate`, `replace` | Yes | Yes | Runtime |
| `menu`, `sheet` in `urn:bracket:controls` | Menu, sheet | Dropdown, bottom sheet | Controls |

- `HXMLView` accepts a document, screen or subtree. A document starts at its
  first screen. The host supplies scrolling and safe-area layout. Use plain text
  inside `text` and unique IDs for targets.
- Use `item` rows in `list`. In `section-list`, interleave `section-title` and
  `item` directly. Put heading text directly inside a title as a `text` child.
  Both lists also accept one level of `items` as a nonvisual group. Other
  direct children are ignored, including the deprecated `section` wrapper.
- Give each `item` a stable `key`, unique across the list, including groups.
  Without a key, rows use `id`, then position. A key does not replace an
  action target ID or a field name. Titles scroll with the rows. Sticky
  titles, independent scrolling and pagination are unsupported.
- Put `styles` directly inside `screen`. Rules are matched by `id` and applied
  in reference order, last property wins. Supported: `flexDirection="row"`
  (default column), numeric `padding`, `fontSize`, `fontWeight="bold"`, and
  `color`/`backgroundColor` in `#RRGGBB`. Text properties apply to text.
  Layout uses platform spacing, not a full flexbox engine.
- `image` accepts `source="./covers/solaris.png"` or a standard base64
  `data:image/png` or `data:image/jpeg` URI. Use `.png`, `.jpg` or `.jpeg`
  for bundled files. Supply positive numeric `width` and `height` in a named
  style (points or dp, up to 2048 each). `resizeMode` supports `cover`
  (default), `contain` and `stretch`. Images support press actions and
  `disabled="true"`. Give interactive images a descriptive `id`.
- Use upright, static PNG or JPEG files up to 1 MiB and 2048 pixels per side.
  Missing dimensions skip the image. An unavailable or unsupported source
  leaves the specified space empty. The renderer never fetches image URLs.
- Give each form a unique `id` and each field a unique `name` within that form.
  Fields can be direct children or inside `view`, `header`, list rows and
  section titles. Both lists collect fields in display order through `items`.
  Submission skips unnamed fields, nested forms and custom elements.
  `hide="true"` hides a field or option without removing its value.
- Set `value` and `placeholder` on text fields and pickers. Use `multiline="true"`
  for line breaks. Keyboard hints: `default`, `number-pad`, `decimal-pad`,
  `phone-pad`, `email-address` and `url`. Picker items use `label` and `value`.
- A switch sends `on` or `off` (default). Use direct `option` children with
  distinct `value` attributes and a `text` label. `selected="true"` sets the
  initial selection. To clear a single choice by tapping it again, set
  `allow-deselect="true"` on `select-single`.
- Each selected option sends one entry under the field name, in document order.
  An empty selection sends no entry. Without the runtime, edits stay local.
  Input change triggers and selected style modifiers are unsupported.
  See the [Book club form](examples/plain/shelf.templ).
- A press uses the element's `action` or its first matching `behavior` child.
  The default trigger is `press`. The alert namespace is
  `https://hyperview.org/hyperview-alert`. See the **Preview** confirmation
  in the [Book club form](examples/plain/shelf.templ).
- Local actions require an explicit `target` matching an `id` within the
  rendered screen or subtree. Missing targets do nothing. No `href` is needed.
  `show`, `hide` and `toggle` override `hide` without changing field values.
  A false `ds:show` still hides the element. Replacing a region restores
  the visibility declared in the incoming markup.
- `set-value` requires `new-value`. An empty string clears a text field.
  For pickers and single choices, use an option value; for switches, use
  `on` or `off`. `select-all` targets `select-multiple`. `unselect-all`
  clears either selection type. These actions update the target's draft,
  even from outside the form. See [Reading list](examples/offline/reading.hxml).
- `push` opens `href="#id"` in the current document, sharing its drafts.
  With a same-origin URL it loads a new document and remembers the previous
  URL, including its query. `navigate` replaces the current entry.
  `back` pops a local screen first, then fetches the previous URL.
  `RemoteScreen` restores the scroll offset, limited by the new content.
  History is in memory and holds no documents. `close()` clears it.
  Custom hosts can use `runtime.canGoBack` and `runtime.back()`.
- `action="replace"` with `verb="post"` or `verb="put"` submits URL-encoded fields
  (`application/x-www-form-urlencoded`, not multipart)
  and replaces `target` with a fragment of the same ID. A direct
  `<behavior trigger="load" action="back"/>` in that response pops the screen.
  Other load triggers are outside this subset.
- HTTP links resolve against the active page and must stay on the original
  origin. Transport redirects are disabled. Only a POST or PUT `303` with a valid
  same-origin `Location` starts a new document GET. Resolve `Location`
  against the write URL. If it matches the previous entry, return to that
  entry; otherwise replace the current one. Use HTTPS beyond local development.

### App-owned HTTP sessions

On iOS, pass `configuration:` to `Runtime` with the host's `httpCookieStorage`.
The runtime owns a separate `URLSession` using that store. On Android,
`HttpURLConnection` uses the process-wide `CookieHandler`. Install the app's
`java.net.CookieManager` before opening connections. Its default store is
in memory. The app owns persistence, expiry and environment isolation.

- `headers(url, method)` supplies trusted request headers after origin
  validation, including on each stream connection. It runs on the main actor
  in Swift and an I/O dispatcher on Android. Keep credentials out of HXML.
- `onResponse` runs on the main thread before status and media type checks.
  Swift passes `HTTPURLResponse` and a validated redirect URL. Kotlin passes
  `HttpResponse` with `url`, `status`, `contentType` and `redirect`. The
  redirect is absent for missing, invalid or off-origin destinations. Use
  the validated destination to recognize a login redirect. A `403` can
  mean the account is valid but has lost access to this resource.
- Call `close()` before replacing an account's runtime. It cancels runtime
  work, clears the document, stack and drafts, and calls the plugin's
  `clear()` hook. Datastar drops its signals. Discard the closed runtime.
  The host ends the server session and clears its cookies separately.

After sign-in, create a runtime for the first authenticated page. Use the
same cookie store for login, document requests, form posts and live updates.

Remote image URLs, web views, custom JavaScript, arbitrary style properties and other
Hyperview actions are outside this subset. Unknown elements are skipped with
their children. Unsupported attributes have no default behavior.

Reference: https://hyperview.org/docs/reference_index

## Recovery

Use `RemoteScreen` for the default UI, or `RuntimeNotice(runtime)` in a
custom shell. `runtime.issue` exposes a `RuntimeIssue` without parsing text.

- **Failed GET** (`.navigation` in Swift, `Navigation` in Kotlin). Keep the
  screen, local stack, drafts and base URL. `retryNavigation()` retries
  the failed destination, including after a `303`. It sends only a GET.
  The history change commits once the new document loads.
- **Rejected write** (`.updateRejected`, `UpdateRejected`). Return `422` when
  the server rejected the input without saving. The runtime keeps the draft
  and shows a dismissible notice. It does not render the response body.
- **Unconfirmed write** (`.updateUnconfirmed`, `UpdateUnconfirmed`). Keep the
  input. `dismissUpdateNotice()` clears the notice without sending a request.
  A pending navigation retry becomes visible again.
- **Stream interrupted** (`.reconnecting`, `Reconnecting`). Retry automatically.
  `runtime.reconnecting` remains observable while another notice is visible.

A GET requires `200` and a document (`application/vnd.hyperview+xml`) with
screens containing bodies. A `200` POST or PUT response must be a fragment
(`application/vnd.hyperview_fragment+xml`) matching the target ID. For
field-specific errors, return that fragment with the draft and messages.
For a fresh document, return `303` instead. A missing or off-origin `Location`,
other redirects and lost responses leave the write unconfirmed. The runtime
never replays it.

On iOS, attach `runtime.connect()` to `.task(id: runtime.revision)` in a
custom shell. Navigation restarts that task; after failure the displayed
page resubscribes. On Android the `ViewModel` retains its subscription until
a new document succeeds. Both discard stale events and reset drafts on
successful navigation. Android uses a 10-second HTTP read timeout and
35 seconds for streams; iOS uses a 35-second request timeout.

## Extensions

Register plugins once per host before rendering. XML names match by namespace
URI and local name, regardless of prefix. `element` supplies a native view,
`attribute` modifies presentation or input bindings, and `behavior` handles an
action name. Duplicate registrations are programmer errors. Plugins can render
children using the current form, styles and action dispatcher.

```xml
<doc xmlns="https://hyperview.org/hyperview" xmlns:library="urn:example:shelf"
     xmlns:ui="urn:bracket:controls">
  <screen><body>
    <library:featured><text>Kindred</text></library:featured>
    <ui:sheet label="Next meeting"><text>Thursday at 6 pm</text></ui:sheet>
  </body></screen>
</doc>
```

```swift
let registry = Registry()
registry.installControls()
registry.element("urn:example:shelf", "featured") { node, context in
    AnyView(GroupBox { context.children(node) })
}
// Pass registry to HXMLView or Runtime.
```

```kotlin
val registry = Registry().apply {
    installControls()
    element("urn:example:shelf", "featured") { node ->
        Card { Children(node) }
    }
}
```

`menu` expects a `label` and direct text actions. `sheet` expects a `label`
and renders children on demand. See the [Swift](examples/plain/Club.swift)
and [Kotlin](android/plain/src/main/java/demo/club/Club.kt) hosts for working examples.

## Datastar

Install `Datastar()` as the runtime's `plugin`. Keep the instance if custom
views need to observe or write `plugin.signals["$draft.title"]` (escape `$` in
Kotlin strings). The store uses Swift Observation or Compose state. It is
scoped to the loaded document and shared across local screens.

| Feature | SwiftUI | Compose | Package |
| --- | --- | --- | --- |
| `datastar-patch-elements` | One HXML root by ID | Same | Datastar |
| `datastar-patch-signals` | JSON object merge | Same | Datastar |
| `ds:text`, `ds:show`, `ds:disabled` | Text and Boolean state | Same | Datastar |
| `ds:bind` | String binding for text fields, pickers and switches | Same | Datastar |
| `ds:signals` | Initial JSON object on `doc` | Same | Datastar |
| `ds:send` | Explicit JSON fields for POST or PUT | Same | Datastar |
| Scripts, expressions, computed signals, CSS selectors, DOM operations | Unsupported | Unsupported | — |

```xml
<doc xmlns="https://hyperview.org/hyperview"
     xmlns:ds="urn:bracket:datastar" ds:stream="/live">
  <screen><body>
    <text ds:text="$count">0</text>
    <form id="edit">
      <text-field name="title" placeholder="Title" ds:bind="$draft.title"/>
      <text ds:show="$saving">Saving…</text>
      <text action="replace" target="edit" verb="post" href="/save"
            ds:send="$draft.title" ds:disabled="$saving">Save</text>
    </form>
  </body></screen>
</doc>
```

Use `ds:signals='{"draft":{"edition":2,"published":true}}'` on `doc` to
initialize typed values before applying string bindings. Send `$draft` to
include the whole object. An invalid seed fails navigation before clearing
the current draft.

Use direct `$name` or `$object.field` paths, not expressions. Missing text
uses the original content; missing Boolean state is false. Bound fields start
from their `value` and update on explicit form responses. Live element patches
leave unrelated drafts alone. `ds:send` is a space-separated list of paths:
the example sends `{"draft":{"title":"…"}}` to `datastar.ReadSignals`.
Without it, the runtime submits ordinary form data.

The stream response is `text/event-stream`. The native request also advertises
`application/vnd.hyperview+xml`. Each connection must send the current state;
clients reconnect after two seconds and cancel stale streams on navigation.
Send periodic comments to keep idle streams open. There is no event replay.

- Elements: one standalone HXML fragment with a stable existing ID, default
  `outer` mode. Replaces that subtree, without DOM morphing. Multiline
  `elements` rows are joined. Other modes, selectors, missing targets and
  scripts are skipped.
- Signals: send JSON objects. Nested objects merge, arrays replace, `null`
  deletes keys and `onlyIfMissing true` preserves existing values.
  Use the same signal payload on web and native. No JavaScript object literals,
  script execution helpers or client-side expression evaluator.

Reference: https://data-star.dev/reference/sse_events

## Go and templ

Use `github.com/peterszarvas94/bracket/brackethttp` for negotiation. Only
explicit HXML media types select native output; absent or wildcard `Accept`
defaults to HTML. `Respond` sets `Vary: Accept` and the appropriate media type.
Pass `true` for a fragment (`application/vnd.hyperview_fragment+xml`).

```go
views := brackethttp.Views{HTML: Web(model), HXML: Native(model)}
views.Respond(w, r, false)
```

For streams set `Vary` before starting SSE. Stock `PatchElementTempl` renders
only the selected component and calls `PatchElements` internally:

```go
w.Header().Add("Vary", "Accept")
sse := datastar.NewSSE(w, r)
if err := sse.MarshalAndPatchSignals(map[string]int{"count": count}); err != nil {
    return err
}
return sse.PatchElementTempl(views.Select(r))
```

Use explicit closing tags for HXML and escape dynamic text and attributes via
templ. Keep validation, authorization and actions in the application. Neither
the server package nor templ is required to produce HXML for a native client.
