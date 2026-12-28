# Bracket compatibility

This reference covers the renderer and HTTP runtime. See
[Built-in plugins](docs/src/content/docs/plugins/index.md) for optional extensions.

## HXML

Use UTF-8 XML with the default namespace `https://hyperview.org/hyperview`.
Use one root per response and declare namespaces on standalone fragments.
No DTDs. The parser limits nesting to 128 elements.
Each host or runtime has its own registry and plugin instance. Register custom
elements, fields, attributes and behaviors before rendering; the runtime
installs its plugin there.

| HXML | SwiftUI | Compose | Package |
| --- | --- | --- | --- |
| `doc`, `screen`, `body`, `header`, `view` | Stacks | Columns and rows | Renderer |
| `spacer`, `divider` | Flexible row space, horizontal rule | Weighted row space, horizontal rule | Renderer |
| `text` | Text or button | Text or button | Renderer |
| `image` | App bundle or data URI | App assets or data URI | Renderer |
| `list`, `item`, `items` | List or lazy stack | LazyColumn or column | Renderer |
| `section-list`, `section-title` | Inline headings and keyed rows | Inline headings and keyed rows | Renderer |
| `styles`, `style`, `style="a b"` | Named rules | Named rules | Renderer |
| `form`, `text-field` | TextField or SecureField | OutlinedTextField or TextField with optional masking | Renderer |
| `picker-field`, `picker-item` | Picker or searchable sheet | Dropdown or searchable dialog | Renderer |
| `switch` | Toggle | Switch | Renderer |
| `select-single`, `option` | Segmented picker or toggles | Radio buttons | Renderer |
| `select-multiple`, `option` | Toggles | Checkboxes | Renderer |
| `behavior`, press attributes | Local action or host callback | Same | Renderer |
| `show`, `hide`, `toggle` | Target visibility | Same | Renderer |
| `set-value` | Text, picker, switch, single choice | Same | Renderer |
| `select-all`, `unselect-all` | Bulk selection | Same | Renderer |
| `alert` with cancel and confirm options | Confirmation dialog | Alert dialog | Renderer |
| `push`, `back`, `navigate`, `replace` | Yes | Yes | Runtime |
| `tab`, `reset`, `present` | Yes | Yes | Runtime + NativeScreen |
| `screen show-progress="true"` | Spinner | Linear indicator | Runtime, off by default while loading and saving |

- `HXMLView` accepts a document, screen or subtree. A document starts at its
  first screen. The host supplies scrolling, safe-area layout, navigation and
  other native chrome. Use plain text inside `text` and unique IDs for targets.
- Use `item` rows in `list`. In `section-list`, interleave `section-title` and
  `item` directly. Put heading text directly inside a title as a `text` child.
  Both lists also accept one level of `items` as a nonvisual group. Other
  direct children are ignored, including the deprecated `section` wrapper.
- Give each `item` a stable `key`, unique across the list, including groups.
  Without a key, rows use `id`, then position. A key does not replace an
  action target ID or a field name. Titles scroll with the rows. The optional
  Controls plugin provides `ui:sticky-list`, `ui:scroll` and `ui:pages`.
- `RemoteScreen` uses one native scrolling list for plain lists directly
  under an unstyled `body`. Headers and footers scroll with the rows.
  Nested and styled groups keep their layout. For standalone `HXMLView`,
  pass `scrollable: true` (Swift) or `scrollable = true` (Kotlin) instead
  of wrapping the screen in another scroll view.
- Put `styles` directly inside `screen`. Rules are matched by `id` and applied
  in reference order, last property wins. See [Layout and styling](#layout-and-styling).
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
  Custom inputs registered with `Registry.field` contribute one string under
  their `name`. Submission skips unnamed fields, nested forms and ordinary
  custom elements, including their children. `Registry.container` opts a
  custom layout into field collection, like `view`.
  `disabled="true"` disables editing and actions but keeps submitted values.
  `hide="true"` hides a field or option without removing its value.
  When a response replaces a form or its enclosing region, the submitted form
  takes its new values from the response. Sibling forms keep their local drafts.
  Background patches do not clear them.
- Within a form, `bind="title"` reads the field named `title` on `text`
  or edits it on an unnamed string control. Sources are `text-field`,
  `picker-field`, `switch` and `Registry.field`. They can appear after
  their readers. A named input owns its value; a plugin binding takes
  precedence over the local draft. Target the owner’s `id` for `set-value`.
  An unresolved reference leaves the literal text or initial value in place.
- Custom views can read `bind:label="title"` with `attribute(node, "label")`
  on the render context. Declare `xmlns:bind="urn:bracket:bind"`.
  The literal `label` is the fallback. Bindings use names, not expressions.
- Set `value` and `placeholder` on text fields and pickers. Use `multiline="true"`
  for line breaks. `secure="true"` masks a single line even with `multiline`
  set. It only changes input presentation; binding and submission still use
  the original value. `keyboard-type` hints: `default`, `number-pad`, `decimal-pad`,
  `phone-pad`, `email-address` and `url`. Picker items use `label` and `value`.
- Set `fieldStyle="filled"` on a style for `text-field` or `picker-field` to
  use a filled control with `placeholder` as its label. Multiline text fields
  start at three lines. Secure fields stay single-line.
- A `picker-field` with `fieldStyle="row"` shows a label and trailing selection.
  Add `label` to a `switch` to display a full-width labeled toggle.
- `searchable="true"` opens a local search over visible `picker-item` labels.
  Supply distinct values. Disabled items cannot be picked. Only choosing an
  item edits the field. Customize `search-label`, `cancel-label`, `empty-label`
  and Android’s `clear-label`. A secure `text-field` with `keyboard-type="number-pad"`
  requests a masked numeric keyboard. Validate submitted values on the server.
- A switch sends `on` or `off` (default). Use direct `option` children with
  distinct `value` attributes and a `text` label. `selected="true"` sets the
  initial selection. To clear a single choice by tapping it again, set
  `allow-deselect="true"` on `select-single`.
- Each selected option sends one entry under the field name, in document order.
  An empty selection sends no entry. Without the runtime, edits stay local.
  Input change triggers and selected style modifiers are unsupported.
- In `NativeScreen`, a screen-level `footer form="choices"` stays in view
  and shares the named form's fields, totals and actions. Put that form
  directly inside `body`. A button with `requires-selection="true"` stays
  disabled until a `select-multiple` in the form has a selection.
- With Controls, `ui:form-tabs` renders one `item` at a time. Fields in
  every item belong to the same form. Give them distinct names.
- A direct child form of `body` can opt in to `retain-selection="true"`.
  When returning to a saved tab, the runtime matches multi-select choices
  by form ID, field name, option value and amount against the new GET.
  Give `ui:form-tabs` and its items stable IDs to restore the active tab.
  Disabled or missing options are skipped. A reset clears saved selections.
- For inline errors, set `dismiss-feedback="true"` on the form and
  `dismiss-on-edit="fieldName"` or `dismiss-on-edit="*"` on a child with
  an ID. Replacing the error makes it visible again. On iOS, set
  `keyboard-dismiss-label` on the screen to add a keyboard dismissal button.
  In `NativeScreen`, a `ui:snackbar` with `popup="true"` floats above the
  bottom edge and dismisses automatically. Give each message a fresh ID
  so that submitting the same invalid value shows it again.
  See the [Book club form](examples/plain/shelf.templ).
- A press uses the element's `action` or its first matching `behavior` child.
  The default trigger is `press`. The alert namespace is
  `https://hyperview.org/hyperview-alert`. See the **Preview** confirmation
  in the [Book club form](examples/plain/shelf.templ).
- Local actions require an explicit `target` matching an `id` within the
  rendered screen or subtree. Missing targets do nothing. No `href` is needed.
  `show`, `hide` and `toggle` override `hide` without changing field values.
  Replacing a region restores the visibility declared in the incoming markup.
- `set-value` requires `new-value`. An empty string clears a text field.
  It also works on named `Registry.field` inputs.
  For pickers and single choices, use an option value; for switches, use
  `on` or `off`. `select-all` targets `select-multiple`. `unselect-all`
  clears either selection type. These actions update the target's draft,
  even from outside the form. See [Reading list](examples/offline/reading.hxml).
- `push` opens `href="#id"` in the current document, sharing its drafts.
  With a same-origin URL it loads a new document and remembers the previous
  URL, including its query. `navigate` replaces the current entry.
  `RemoteScreen` uses SwiftUI’s `NavigationStack` or Navigation Compose.
  System Back and `back` pop the top entry. Local screens share the
  document. Returning to a remote entry starts a GET after the pop.
  Scroll behavior is platform-specific. `close()` clears navigation state.
  Custom hosts can use `runtime.canGoBack` and `runtime.back()`.
  On Android, only `RemoteScreen` attaches Navigation Compose. A custom host
  rendering `RuntimeContent` directly keeps one local `#id` screen, and Back
  returns to the root. Remote pushes replace the document without history.
  Use `RemoteScreen` when the full native stack is needed.
- `NativeScreen` uses `header stack` as the tab's canonical `href` on
  roots and details. `tab` restores a stack by GET, or opens its root on
  reselection or with `root="true"`. `reset` starts fresh across tabs.
  `present` opens a child stack; Back at its root dismisses it.
- `navigate` with `verb="get"` in a form replaces matching query parameters
  with the named fields and keeps unrelated parameters. `ui:search` dispatches
  its `trigger="submit"` behavior from the keyboard or when clearing a
  server-supplied query.
- `action="replace"` with `verb="post"` or `verb="put"` submits URL-encoded fields
  (`application/x-www-form-urlencoded`, not multipart)
  and replaces `target` with a fragment of the same ID. A direct
  `<behavior trigger="load" action="back"/>` in that response pops the screen.
  Other load triggers are outside this subset.
- HTTP links resolve against the active page and must stay on the original
  origin. Transport redirects are disabled. Only a POST or PUT `303` with a valid
  same-origin `Location` starts a new document GET. Resolve `Location`
  against the write URL. If it matches the previous entry, return to that
  entry; otherwise replace the current one. On a presented POST action with
  `dismiss="true"`, dismiss the presented runtime and apply the redirect to its
  presenter. Add `redirect="push"` to push the destination instead; Back then
  reloads the presenter with a GET. Without `redirect="push"`, the presenter
   keeps the default refresh-or-replace behavior. Use HTTPS beyond local
   development.
- With the Controls plugin, `ui:file-picker upload="…"` sends one selected file
  as multipart field `file` (10 MiB maximum), using the runtime's authenticated
  request headers. A same-origin `303` replaces the current runtime's document;
  a `200` HXML fragment may replace the optional `target`. `ui:share` downloads
  and shares a same-origin file, also bounded to 10 MiB.

### Layout and styling

```xml
<screen xmlns="https://hyperview.org/hyperview">
  <styles>
    <style id="card" padding="16" gap="10" cornerRadius="14"
           backgroundColor="surfaceVariant" borderWidth="1" borderColor="accent"/>
    <style id="row" flexDirection="row" alignItems="center" gap="4"/>
    <style id="title" fontRole="title" fontFamily="serif" fontWeight="semibold"/>
    <style id="note" color="secondary" numberOfLines="2"/>
  </styles>
  <body>
    <view style="card">
      <view style="row">
        <text style="title">Solaris</text>
        <spacer min="8"/>
        <text>1961</text>
      </view>
      <divider/>
      <text style="note">Stanisław Lem</text>
    </view>
  </body>
</screen>
```

- `body`, `view`, `header`, `form` and `item` stack vertically by default.
  Use `flexDirection="row"` for a row. `gap` sets the space between children.
  `alignItems` places them across the stack: `start`, `center` or `end`.
- A `spacer` takes remaining width in a row. Elsewhere it adds only its
  `min` height (default zero). A `divider` draws a horizontal line.
- `paddingHorizontal` and `paddingVertical` override `padding` on their axis.
  `cornerRadius` clips the background and content. Set both `borderWidth`
  and `borderColor` for an outline. Layout dimensions use points or dp, from 0 to 2048.
- `color`, `backgroundColor` and `borderColor` take `#RRGGBB` or a theme color:
  `primary` and `secondary` for text, `accent` for emphasis, `surface` and
  `surfaceVariant` for backgrounds.
- On `text`, `fontRole` (`largeTitle`, `title`, `headline`, `caption`) uses
  platform typography and takes precedence over numeric `fontSize`. Choose a
  `fontWeight` (`medium`, `semibold`, `bold`) or `fontFamily` (`serif`, `monospace`).
  `textAlign` aligns lines within the text (`start`, `center`, `end`).
  `numberOfLines` limits the text to a positive number of lines.
  `minWidth` reserves space for the label in points or dp, before padding.
  Set `wide-text` on `text` to replace static text at regular horizontal size
  on iOS or a window width of at least 600 dp on Android.
- On `text` with a press action, `buttonStyle="prominent"` uses a large
  bordered prominent SwiftUI button or the default filled Material button.
  `width="100%"` expands the button to the available width. On prominent
  buttons, `tintColor` sets the native fill and `color` sets the label.
- On `switch`, optional `ui:date` and optional `ui:time`, `switchTintColor`
  sets the on-state track. `switchThumbColor` sets the on-state thumb on Android.
  SwiftUI supplies the native thumb. Off and disabled colors follow the platform.

See the [Book club form](examples/plain/shelf.templ) for a styled preview card.

### Platform-specific HXML

Leave `platform` off for shared markup. Use `platform="ios"` or
`platform="android"` on an element, style or behavior to include it on
one platform. This works in bundled documents and remote responses.

```xml
<screen xmlns="https://hyperview.org/hyperview">
  <styles>
    <style id="segments" platform="ios" flexDirection="row"/>
  </styles>
  <body>
    <form id="preferences">
      <text>Format</text>
      <select-single platform="ios" name="format" style="segments">
        <option value="print" selected="true"><text>Print</text></option>
        <option value="audio"><text>Audio</text></option>
      </select-single>
      <picker-field platform="android" name="format" value="print">
        <picker-item value="print" label="Print"/>
        <picker-item value="audio" label="Audio"/>
      </picker-field>
    </form>
  </body>
</screen>
```

Only the matching field contributes `format`. The parser excludes other
branches before bindings, actions, list keys and submission. In contrast,
`hide="true"` preserves the field. Values match exactly; an empty or unknown
value excludes the branch. Keep document and fragment roots shared: a
nonmatching root fails to parse.

Often a single control is enough. [Book club](examples/plain/shelf.templ)
uses the iOS-only `segments` style on one shared `select-single`. Android
ignores the missing style and stacks the choices.

For remote documents, the runtime also sends `Bracket-Platform: ios` or
`Bracket-Platform: android` on reads, writes and subscriptions. This is a
presentation hint. Use a shared fallback for clients without the header,
including older clients that ignore `platform` attributes.

### App-owned HTTP sessions

Create `Runtime` with a trusted absolute `http://` or `https://` origin that
has a host, a valid port if present, and no user or password. An invalid origin
is a programmer error: Swift traps via `precondition`, and Android throws from
the constructor. Same-origin checks lowercase the scheme and host and use port
80 or 443 when omitted.

On iOS, pass `configuration:` to `Runtime` with the host's `httpCookieStorage`.
The runtime owns a separate `URLSession` using that store. On Android,
`HttpURLConnection` uses the process-wide `CookieHandler`. Install the app's
`java.net.CookieManager` before opening connections. Its default store is
in memory. The app owns persistence, expiry and environment isolation.

- `headers(url, method)` supplies trusted request headers after origin
  validation. It runs on the main actor
  in Swift and an I/O dispatcher on Android. Keep credentials out of HXML.
- `onResponse` runs on the main thread before status and media type checks.
  Swift passes `HTTPURLResponse` and a validated redirect URL. Kotlin passes
  `HttpResponse` with `url`, `status`, `contentType` and `redirect`. The
  redirect is absent for missing, invalid or off-origin destinations. Use
  the validated destination to recognize a login redirect. A `403` can
  mean the account is valid but has lost access to this resource.
- Call `close()` before replacing an account's runtime. It cancels runtime
  work, clears the document, stack and drafts, and calls the plugin's
  `clear()` hook if installed. Discard the closed runtime.
  The host ends the server session and clears its cookies separately.

After sign-in, create a runtime for the first authenticated page. Use the
same cookie store for login, document requests and form submissions.

Remote images require the optional `ui:remote-image` control and an explicit
host allowlist. Web views, custom JavaScript, arbitrary style properties and other
Hyperview actions are outside this subset. Unknown elements are skipped with
their children. Unsupported attributes have no default behavior.

Reference: https://hyperview.org/docs/reference_index

## Recovery

Use `RemoteScreen` for the default UI, or `RuntimeNotice(runtime)` in a
custom shell. `runtime.issue` exposes a `RuntimeIssue` without parsing text.
Both views accept `labels` (`RuntimeLabels`). Supply localized `retry` and
`dismiss` strings and a `message` closure mapping each `RuntimeIssue` to a
string. Keep these translations in the host so they work offline, even on
the first request. The defaults are English.

- **Failed GET** (`.navigation` in Swift, `Navigation` in Kotlin). A failed
  push or replacement keeps the current screen, drafts and base URL.
  Back takes effect immediately. If reloading the previous URL fails,
  Retry belongs to that entry. `retryNavigation()` sends only a GET,
  including after a `303`.
- **Rejected write** (`.updateRejected`, `UpdateRejected`). Return `422` when
  the server rejected the input without saving. The runtime keeps the draft
  and shows a dismissible notice. It does not render the response body.
- **Unconfirmed write** (`.updateUnconfirmed`, `UpdateUnconfirmed`). Keep the
  input. `dismissUpdateNotice()` clears the notice without sending a request.
  A pending navigation retry becomes visible again.

A GET requires `200` and a document (`application/vnd.hyperview+xml`) with
screens containing bodies. A `200` POST or PUT response must be a fragment
(`application/vnd.hyperview_fragment+xml`) matching the target ID. For
field-specific errors, return that fragment with the draft and messages.
For a fresh document, return `303` instead. A missing or off-origin `Location`,
other redirects and lost responses leave the write unconfirmed. The runtime
never replays it.

On iOS, use `.bracketTasks(runtime)` on a view observing the runtime in a
custom shell. It runs the document request and optional subscription as
separate tasks. Android uses separate jobs in a `ViewModel`.
Both reset drafts on successful navigation. Android uses a 10-second HTTP
read timeout; iOS uses a 35-second request timeout.

## Go and templ

Use `github.com/peterszarvas94/bracket/brackethttp` for negotiation. Only
explicit HXML media types select native output; absent or wildcard `Accept`
defaults to HTML. `Respond` varies by `Accept` and also by `Bracket-Platform`
for HXML. The platform header alone never selects HXML.
Pass `true` for a fragment (`application/vnd.hyperview_fragment+xml`).

```go
views := brackethttp.Views{HTML: Web(model), HXML: Native(model)}
views.Respond(w, r, false)
```

Use `brackethttp.Platform(r)` when the server should choose a template.
It returns `ios`, `android` or an empty string. Keep a shared fallback:

```go
native := Shared(model)
switch brackethttp.Platform(r) {
case "ios":
    native = IOS(model)
case "android":
    native = Android(model)
}
views := brackethttp.Views{HTML: Web(model), HXML: native}
views.Respond(w, r, false)
```

If you write platform-specific responses yourself, add `Bracket-Platform`
to `Vary`. For small differences inside one document, use `platform` on
the individual elements instead.

Use explicit closing tags for HXML and escape dynamic text and attributes via
templ. Keep validation, authorization and actions in the application. Neither
the server package nor templ is required to produce HXML for a native client.
