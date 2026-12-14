# Bracket plan

Build a native HXML library that an app can adopt one piece at a time.
Use real Bandcash workflows to decide what belongs in the library.

## Roadmap

| Status | Work |
| --- | --- |
| Verified | [Phases 1–6](#phase-1): offline rendering, standalone hosts, forms, actions, images and grouped lists. |
| Verified | [Phases 7–11](#phase-7): signed-in expenses, payments, editing, attachments and participant payouts in development. |
| Verified | [Native fields and bindings](#1-forms-and-bindings): connect a control to one form value and reuse it across views. |
| Next | [Navigation](#2-navigation): try a native detail screen with a single owner for Back. |
| Later | [HTTP clients](#3-http-transport), [document updates](#4-document-updates), [plugin composition](#5-plugin-composition) and [live updates](#6-live-updates), one at a time. |
| Deferred | Computed signals, expression evaluation and finite multi-patch actions need a concrete use case. Production migration, billing and releases are separate decisions. |

[Simplification proposals](#simplification-proposals) · [Workflow inventory](#workflow-inventory) · [Bandcash demo](#bandcash-demo) · [Verification history](#verification-history)

## Simplification proposals

Each primitive should do one job, work on its own and compose with the
others. Start with a working native screen. Add Bracket where HXML saves
work. Keep a default path for a host that just wants to open a URL.

Forms and bindings are implemented. The remaining proposals describe
what to try next. [Compatibility](COMPATIBILITY.md) describes the
supported contract.

### Who owns what?

| Concern | Owner |
| --- | --- |
| Permissions, validation, calculations and persistence | Server |
| Focus, open dialogs, gestures and animation | Native control |
| Values shared by controls on a form | One observable draft, scoped to the form |
| Navigation presentation, session and app-specific UI | Host, with defaults where useful |
| HXML actions, response validation and draft reconciliation | Bracket |
| Datastar JSON and event formats | Optional Datastar adapter |

Use separate HTML and HXML templates over shared server data and actions.
The browser can use stock Datastar. SwiftUI and Compose already know how to
update a view when a value changes. Bundled screens must work offline with
the renderer alone.

### 1. Forms and bindings

`name` declares a value, `value` initializes it and `bind` refers to it.
An event says something happened; a binding says what the value is now.

```xml
<form xmlns="https://hyperview.org/hyperview"
      xmlns:app="urn:example:fields" xmlns:bind="urn:bracket:bind"
      id="meeting">
  <text-field name="title" value="Book club"/>
  <app:date name="day" value="2027-01-08" bind:label="title"/>
  <text bind="day"/>
</form>
```

The picker accepts a native date. Its `Registry.field` adapter converts
between that date and a calendar-day string. Editing the title updates the
picker label; choosing a day updates the text. Only `title` and `day` are
submitted. Neither the picker nor the text needs HTTP or a signal store.

Use native callbacks for events. An adapter can call app code or dispatch
an existing HXML action. Use `show`, `hide`, `toggle` and `set-value` for
simple local changes. Keep richer interaction in a native control. Add a
new shared primitive only when a real screen needs it.

For example, a payout preview can read `bind:amount` and `bind:percentage`
and calculate locally. The server still validates the payout. Keep formulas
out of XML. If several controls need to share a value that belongs to no
field, try native screen state before adding a state declaration to HXML.

Treat Datastar as an adapter. A field with `ds:bind` reads and writes that
signal directly. A plain form needs neither a duplicate signal nor a stream.
Keep typed JSON, signal patches and Datastar event decoding optional.

**Verified:** on iOS and Android, `set-value` updated two pickers and a
text label. Editing the unnamed picker changed the original field. The
server received `date=2027-01-16` once in the plain form. A second form
with the same field name independently sent `2027-01-23` as `draft.day`
with `ds:bind` and `ds:send`. See the [device results](#native-fields).

### 2. Navigation

Today the runtime tracks local screen IDs, remote visits and scroll
positions. Keep that default. Let a host handle a navigation intent such as
`push` when the destination belongs in its own SwiftUI or Compose stack.
One stack should own each transition, including Back.

For example, `<text action="push" href="/expenses/42">Open</text>`
could open a host route in `NavigationStack` or Navigation Compose. If the
host declines the route, Bracket handles it as a normal remote push.

**Check:** push a native detail screen from an HXML list and return with
the system gesture. For default remote Back, reload the list, restore its
offset and commit the move only after a valid GET. A failed Back keeps the
current draft. See [expense editing](#phase-9).

### 3. HTTP transport

Hosts can already supply headers and inspect responses. Try those hooks
first. When a host needs its existing authenticated client, let it perform
one request and return the response. Keep the platform defaults. Bracket
still checks origin, redirects, status and media type before applying data.
The host can reuse authentication, logging and caching without making a
custom client a prerequisite for ordinary forms.

**Check:** share the host session across a GET and a write. Sign out while
a request is in flight. A late response must never restore the previous
account. See [signed-in expenses](#phase-7).

### 4. Document updates

Submission responses and stream patches both replace an element by ID.
Give them one validated replacement operation that a native callback can
also use. Keep the reason for the update explicit: a successful submission
can reset its draft; a background update must preserve unsaved edits.
Start with `replace(id, element)` inside the runtime. Expose it to hosts
once both callers share validation and clear draft rules.

**Check:** replace a list next to a dirty form. Then submit the form and
replace its rows. A missing target or malformed response must leave the
document and its values intact. See [participant editing](#phase-11).

### 5. Plugin composition

`RuntimePlugin` currently combines setup, document initialization, request
encoding, submitted fragments, stream events and cleanup in one slot.
Start by allowing a request encoder to work without implementing stream
hooks. Keep installation and teardown explicit. Give each request one
encoder and each value one owner. A host should be able to combine a
custom encoder with an unrelated event decoder without writing a wrapper
that implements every `RuntimePlugin` method.

**Check:** run a plain form with no plugins, add Controls alone, then use
Datastar JSON without opening a stream. Add both plugins together.

### 6. Live updates

The runtime currently opens the event stream and reconnects. Separate the
connection lifetime from ordinary requests and from decoding Datastar
events. Feed validated updates into the same document operation. A local
source should be able to update a region without pretending to be SSE.
For example, a host could feed a database change or a WebSocket message
into the same replacement operation. The host owns that connection.

**Check:** disconnect and reconnect [Live books](examples/live/README.md)
while editing. Preserve the draft, resume only the current screen and
ignore updates from an old visit. Reconnecting must never repeat a write.

### Error handling and presentation

Expose outcomes so the host can supply its own progress, errors and
recovery UI. Keep `RemoteScreen` usable as-is. Try rendering a custom
progress indicator and localized notices from `loading`, `saving` and
`RuntimeIssue`, without copying request logic. Preserve these distinctions:

- Retry a failed navigation with a GET, including after a same-origin 303.
- Keep edits on a rejected write. Let the user correct and submit again.
- When a write's outcome is unknown, check server state before resubmitting.
  Never replay it automatically. See [payments](#phase-8).

Change one boundary at a time. Exercise it on both platforms with the
default host and the smallest custom host that needs it. If a callback or
an existing native API is enough, stop there. A separate responsibility
doesn't automatically need a separate package, protocol or XML feature.

## Workflow inventory

Use one Bandcash workflow at a time. Verify it on iOS and Android against the development server. The [component matrix](site/components.go) is a reference, not a build order.

### Where the demo differs

Bandcash normally sends a **finite response to each Datastar action**.
It can include several HTML and signal patches, a notification, or browser
script navigation. A validation notification can travel on HTTP 200; an
unhandled validation response can be 422. Native POST and PUT accept a matching
HXML fragment or a same-origin 303 and keep edits on 422. The optional
long-lived event stream is a separate request with different retry rules.

Start with a negotiated HXML fragment or a same-origin redirect. Use finite
event responses only where a single result is insufficient. Render HXML and
explicit navigation instead of interpreting HTML or scripts on the device.

### Audit scope

The original review compared Bracket `b42d1fc` and Bandcash `6884ac14`.
Phases 7–11 cover sessions, payments, navigation, files and participant edits. The development server
used temporary HXML views and a seeded database. App and server rows assign responsibility;
they do not imply that every integration exists or is required for launch.
Platform APIs are options, not new dependencies. The inventory includes
optional capabilities such as passkeys and notifications.

- **Bracket:** `Sources/BracketRuntime/Runtime.swift`, Android `runtime/Http.kt`
  and `runtime/Runtime.kt`, both renderers, Datastar plugins and
  `brackethttp/response.go`. See [Compatibility](COMPATIBILITY.md).
- **Bandcash:** `cmd/server/routes*.go`, `internal/middleware/` (auth, security,
  Datastar responses), `internal/utils/` (cookies, payments, redirects),
  `internal/auth/google_native.go`, `internal/expense/handlers_payments.go`,
  `internal/files/handlers.go`, `android/README.md` and `docs/guides/`.

Ready, Partial and Gap describe runtime support. App and Server identify
work that belongs in a native host or on the server.

<details>
<summary>First signed-in screen</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Request a screen | URLSession | HttpURLConnection | Browser navigation | Ready | GET negotiates HXML on the app’s origin. |
| Serve the same expense | HXML document | HXML document | HTML page | Server | Add HXML views to the real handlers. Reuse page data and permissions. |
| Reuse session cookies | HTTPCookieStorage | CookieManager (java.net) | Browser cookie jar | Ready | Share the host’s cookie store across pages, form posts and live streams. |
| Stay signed in after restart | Persistent cookie storage | App-provided CookieStore | Persistent cookies | App | Respect expiry and deletion. Android’s default store is in memory. |
| Send request headers | URLRequest | setRequestProperty | Browser Origin and fetch headers | Ready | The host supplies Origin and CSRF headers for same-origin writes. |
| Submit a CSRF token | Form or JSON body | Form or JSON body | Form, signals or header | Ready | Submit a server-issued csrf field with the matching cookie. No special auth API. |
| Enter an email code | TextField, oneTimeCode | TextField, autofill | autocomplete=one-time-code | App | Use a native field for code suggestions. Let the server check the code. |
| Follow sign-in redirects | URLSessionTaskDelegate | Location header | HTTP redirects | Partial | The host handles known destinations with a fresh GET. Runtime actions do not follow arbitrary redirects. |
| Choose a band | Link to group URL | Link to group URL | Ordinary link | Server | Render accessible groups. Recheck membership, role and subscription on each request. |
| Open a protected list | LazyVStack | Column | Server-rendered list | Ready | Render headings and keyed rows. The host supplies scrolling. |

</details>

<details>
<summary>First expense payment</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Open and cancel a form | Embedded screen, Back | Embedded screen, Back | Dialog or route | Ready | Use push and back for screens in the same document. |
| Enter an amount and date | FormatStyle, DatePicker | NumberFormat, DatePicker | Localized fields | App | Keep display text separate from the integer amount and calendar date. |
| Submit a native field | Binding | Value and callback | Named form control | Ready | Registry.field submits one named string or edits a plugin binding. Registry.element is for views. |
| Send typed payment data | Int64 | Long | Datastar JSON signals | Ready | Store the amount as a number. Use ds:send to select the amount, date and submission ID for nested JSON. |
| Prevent duplicate payments | Keep submission ID | Keep submission ID | Dialog submission ID | Server | Preserve the same submissionId for the same attempt. Deduplicate in the ledger. |
| Confirm before paying | confirmationDialog | AlertDialog | Form confirmation | Ready | An alert can cancel or dispatch a POST. |
| Refresh one region | Replace by ID | Replace by ID | Patch a fragment | Ready | POST or PUT can replace one matching HXML target on HTTP 200. |
| Report invalid input | RuntimeIssue | RuntimeIssue | 422 or feedback patch | Ready | A 422 keeps edits and reports rejection. Return a 200 form fragment for field errors. |
| Recover a lost response | RuntimeIssue | RuntimeIssue | Review the ledger | Ready | Keep the draft and warn that the result is unknown. Never automatically repeat a payment. |

</details>

<details>
<summary>Sessions and identity</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Sign in with Google | ASWebAuthenticationSession | Credential Manager | OAuth redirect | App | Complete sign-in with the server. A browser callback does not populate the app’s cookie jar. |
| Use passwords or passkeys | AuthenticationServices | Credential Manager | Password manager, WebAuthn | App | Use platform credentials where the backend supports them. Keep secrets out of markup. |
| Unlock protected data | LocalAuthentication, Keychain | BiometricPrompt, Keystore | WebAuthn user verification | App | Local unlock is distinct from a server session. Android Keystore protects keys. |
| Handle revoked access | HTTPURLResponse | getResponseCode | Login redirect or denial | Ready | Inspect status and same-origin destination. Close the private screen without ending a valid session. |
| Sign out or change account | Replace runtime and session | Clear scoped ViewModel and jar | Clear session cookie | App | End the server session. Drop private screens, pending work, drafts and signals before showing another account. |
| Isolate environments | App container, URLSessionConfiguration | Application ID, cookie store | Separate origins | App | Keep staging and production stores separate. Do not copy browser or WebView cookies. |

</details>

<details>
<summary>Navigation and links</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Open a relative URL | URL resolution | URL resolution | Link resolution | Ready | Resolve against the last successful page and restrict requests to its origin. |
| Navigate back to results | ScrollViewReader | ScrollState | Browser history | Ready | Push a detail URL. Back reloads the previous query and restores the scroll offset. |
| Handle system Back | Navigation destination, dismiss | BackHandler | History and dialog dismissal | App | Close the top presentation first. Coordinate local back with the app’s stack. |
| Open an invitation | Universal Links, onOpenURL | Verified App Links, intent | HTTPS link | App | Register trusted routes, preserve the return path and leave public share links in the browser. |
| Build the app shell | TabView, toolbar | NavigationBar, Scaffold | Links and landmarks | App | Use native navigation and theming. The demo’s custom dock belongs to its host. |
| Open mail, phone or a site | openURL | ACTION_VIEW, ACTION_DIAL | mailto, tel, HTTPS | App | Register an explicit behavior for approved destinations. Keep session headers inside the app origin. |
| Return from checkout | System browser, Universal Link | Custom Tabs, App Link | Hosted checkout | App | Open a server-issued checkout URL and refresh on return. The server verifies billing state. |

</details>

<details>
<summary>Queries and actions</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Sort, filter or paginate | URLComponents | Uri.Builder | GET query string | Ready | Follow server-built links with the complete table query. |
| Search as you type | Task cancellation | Coroutine cancellation | Fetch, AbortController | Partial | Full-page links work. Targeted GETs need query values and cancellation of stale results. |
| Submit repeated values | URLQueryItem | Form encoding | FormData | Ready | Multiple choices send repeated names in document order. |
| Update or delete a resource | URLRequest.httpMethod | Request method | Fetch methods | Partial | PUT edits use the same response contract as POST. DELETE remains host-owned. |
| Handle empty success | HTTP status | HTTP status | 204 No Content | Gap | Allow acknowledged actions without a replacement body. Keep empty responses distinct from broken fragments. |
| Receive several patches | URLSession bytes | Response stream | Finite Datastar response | Gap | Process an action’s own event stream in order and finish at EOF. Do not reconnect or replay the write. |
| Send native feedback | Local state or HXML | Local state or HXML | HTML toast or script | Server | Return native fragments, signals or a redirect. Never send browser scripts as native instructions. |
| Edit participant rows | Picker and nested signals | Picker and nested signals | Nested signals | Ready | [Verified](#phase-11) with the existing draft actions and bulk save. Go owns row IDs, order and validation. |
| Subscribe to live updates | URLSession.AsyncBytes | Buffered response reader | EventSource or Datastar | Ready | Optional SSE reconnects and handles outer ID patches and JSON signals. Separate from finite action responses. |

</details>

<details>
<summary>Files and sharing</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Pick an attachment | fileImporter, PhotosPicker | OpenDocument, PickVisualMedia | File input | App | Register a picker action and handle cancellation, permissions and file access locally. |
| Upload attachments | URLSession | Output stream | FormData multipart | App | The host posts a selected file and refreshes the event after a matching 303. |
| Load avatars and logos | URLSession, ImageIO | HTTP stream, BitmapFactory | Image URL | App | Use a registered image view for protected URLs. Core handles bundled and inline images. |
| Download a private export | URLSession | HttpURLConnection | Attachment response | App | Use session cookies. Expect a PDF and reject redirects and incomplete transfers. |
| Preview and share a statement | PDFKit, ShareLink | PdfRenderer, FileProvider | PDF viewer | App | Bandcash generates the PDF. Hand its contents to the system share sheet. |
| Share a public link | ShareLink | Android Sharesheet | Web Share or clipboard | App | Share only the link or file intended for the recipient. |
| Subscribe to a calendar | Browser or calendar app | Browser or calendar app | OAuth or iCalendar feed | Server | Keep feed grants and Google publishing in Bandcash. The host opens the chosen destination. |

</details>

<details>
<summary>Lifecycle and local data</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Bundle offline content | Bundle resources | App assets | Cached assets | Ready | Render a local document without networking, Datastar or server packages. |
| Retry a failed read | Runtime retryNavigation | Runtime retryNavigation | Retry navigation | Ready | Keep the last page, base URL and edits until the new GET succeeds. |
| Suspend and resume | scenePhase, task | Lifecycle, viewModelScope | Page visibility | Partial | iOS follows view tasks; Android follows its ViewModel. Let hosts pause streams and refresh on foreground. |
| Restore after process death | SceneStorage | SavedStateHandle | History state | App | Restore a safe route, verify the session and reload. In-memory drafts are not durable. |
| Remember preferences | UserDefaults | DataStore | Local storage | App | Keep device settings local and synced account preferences on the server. |
| Cache private screens | URLCache or app storage | App cache or Room | HTTP cache or IndexedDB | App | Choose freshness, retention and account isolation explicitly. Bundled rendering is not offline ledger sync. |
| Schedule background work | BGTaskScheduler | WorkManager | Service worker where supported | App | Use OS scheduling only for a defined task. Never queue financial writes by default. |
| Receive notifications | UserNotifications, APNs | NotificationManager, push provider | Notifications and Web Push | App | Optional host integration. Permission, delivery and destination handling stay outside the renderer. |

</details>

<details>
<summary>Language, accessibility and delivery</summary>

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Choose the language | Locale preferences | App locales | Accept-Language, locale cookie | Server | Render translated HXML from the same account preferences and message catalog as HTML. |
| Translate runtime messages | String Catalog | String resources | Translated markup | App | Map RuntimeIssue to host-localized notices. Default runtime messages are English. |
| Support assistive technology | VoiceOver, Dynamic Type | TalkBack, font scale | Semantic HTML, zoom | Partial | Native controls and section headings help. Add explicit field labels and scalable named text styles. |
| Manage focus and keyboard | FocusState, submitLabel | FocusRequester, IME actions | Focus and form submit | App | Use native focus behavior for a custom editor. Coordinate keyboard insets in the host. |
| Register native behavior | Registry.behavior | Registry.behavior | Event handler | Ready | Dispatch a named action to Swift or Kotlin. Use a registered element for native presentation. |
| Diagnose a failed request | Logger, URLSession metrics | Logcat, network inspector | Network panel | Partial | RuntimeIssue exposes broad failures. Surface sanitized method, status and response type to the host. |
| Serve older app versions | Bundle version | Package version | Content negotiation | Server | Gate markup on known host capabilities. Unsupported elements currently skip their children. |
| Ship native changes | SwiftPM, app distribution | Gradle, app distribution | Server deployment | App | Rebuild when native code or bundled resources change. Compatible remote HXML can ship separately. |

</details>

## Bandcash demo

One Go application, three renderers. The browser receives HTML. Android and
iOS receive the same subset of Hyperview XML (HXML). Android renders it with
Jetpack Compose and Material 3, iOS with SwiftUI.

Android uses the system typeface, Material 3 components and the phone's
light or dark theme. Its palette comes from Bandcash orange (`#FFB86A`).
The iPhone uses native tabs, lists, menus and sheets with an orange tint.
The browser uses Bandcash's typography and colors.

The dashboard links to expenses, events, wallets and settlements. Expenses,
wallet balances and dashboard totals update live. Other pages use read-only
sample data. All data is fictional, anonymous and shared in memory.
Restarting the server resets it. Recording a payment only changes the demo.

<details>
<summary>Run the demo, try the workflows and inspect the rendering contract</summary>

### Run

With Go 1.26+ and Make, run `make run` at the project root. The server listens
on all interfaces on port 8787. On the tailnet, open http://asimov:8787/.

With one Android emulator running, use `make install` in another terminal.
This uses mise with Java 21, Gradle 8.13.0 and android-sdk 22.0 (Android
platform 36 and build tools installed). The emulator connects through
`10.0.2.2:8787`. To build for a phone connected to the tailnet:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android assembleDebug -Porigin=http://asimov:8787/
```

Install `android/build/outputs/apk/debug/Bracket-debug.apk`.
Only the debug build allows HTTP.

For an Apple silicon Mac with Xcode and a booted iPhone simulator (iOS 17+),
run the Go server on that Mac, then:

```sh
bash ios/build.sh
xcrun simctl install booted ios/build/Bandcash.app
xcrun simctl launch booted demo.hypermedia
```

### Revyl

During development, build and test Android locally on Asimov. Use Revyl
for iOS. Reuse installed apps for server and remote HXML changes; rebuild
when native code, dependencies or bundled assets change.

Start the Go server first. The `preview` profile builds Bandcash:

```sh
revyl build --build-profile preview --platform ios --remote
revyl device start --platform ios --build-version-id <build-id> --no-open
revyl device tunnel --session-id <session-id> 8787
```

Keep the tunnel running and tap **Retry** in the app. Each simulator needs
its own tunnel. When finished, run `revyl device stop --session-id <session-id>`.
For `reading`, `club` and `live`, use the corresponding build profile and
respectively no tunnel, port 8790 or port 8791.

After each public release, repeat the full matrix on **both** released apps
in Revyl. For the Android Bandcash run, substitute `android` for `ios`.

### Try it

1. Choose **Unpaid expenses** on the dashboard. Open **Van hire** to see a
   partly paid expense. **Record payment** offers the remaining balance.
2. Leave **Summary** open on the other client. Confirm the payment and watch
   the totals change. The expense leaves the outstanding list.
3. Use **Add expense**, choose a wallet and submit `0`. Correct the amount
   and submit again. Only the submitting client gets validation feedback.
4. Open **Events** from the phone dock. Use the menu for **Expenses** and **Wallets**.

### Rendering contract

`brackethttp` chooses the representation from `Accept`. Go supplies the rows,
totals, available actions, confirmation text, filter and sort links, form
fields and validation. `pages.go` defines shared navigation and preview data.
`ui/screen.go` is the presentation model for `ui/web.templ` and `ui/native.templ`.

```sh
curl -H 'Accept: application/vnd.hyperview+xml' http://asimov:8787/
curl -N -H 'Accept: text/event-stream, application/vnd.hyperview+xml' http://asimov:8787/live
```

Omit the XML media type for HTML. Stock `datastar-go` sends the result count as
a signal and updates `entries` and `summary` on connection and after each write.
The browser uses Datastar JS. Native clients subscribe via `ds:stream`, bind
the form to `$draft` and submit only the selected fields to `datastar.ReadSignals`.
The same handlers accept ordinary form POSTs. Validation stays with the sender.

The app shells in `ios/` and `android/src/` own the `urn:bandcash` presentation
roles. They use Bracket for documents, interactive forms, alerts and live state.

Icons are renderer-owned. A role such as `calendar` maps to an outline in
`ui/icons.svg` on the web, a Material Symbol via `Glyph.kt` on Android,
and an SF Symbol via `ios/Bandcash.swift` on iOS.

</details>

## Verification history

These are historical records. Expand a phase for setup, device results
and screenshots. Use the roadmap above for priorities and
[Compatibility](COMPATIBILITY.md) for current behavior.

### Native fields

<details>
<summary>Shared date picker, plain forms and Datastar</summary>

[Book club](examples/plain/shelf.templ) and the signed-in hosts share the
[SwiftUI](examples/fields/DateField.swift) and [Compose](examples/fields/DateField.kt)
date adapters. Book club posted to `/preview` without Datastar. Both apps
showed `2026-12-24 · Audio · Story` for Dune. The handler rejected the
invalid date `2027-02-29` with 422.

For the binding check, a temporary Go server on port 8792 served two forms
to the Sessions hosts. Both contained `<text bind="date"/>` before the
named picker. In the first form, `set-value` moved January 8 to January 15.
An unnamed `<fields:date bind="date" bind:label="date"/>` then changed the
same value to January 16. The server accepted exactly one form entry.
The second form kept January 22 until edited and submitted January 23 as
JSON. Both responses replaced only the submitted form.

| Host | Shared values | Book club preview |
| --- | --- | --- |
| SwiftUI | <img src="assets/native-fields/bound-ios.png" width="260" alt="Both January dates confirmed on iOS"> | <img src="assets/native-fields/club-ios.png" width="260" alt="Meeting date returned by Book club on iOS"> |
| Compose | <img src="assets/native-fields/bound-android.png" width="260" alt="Both January dates confirmed on Android"> | <img src="assets/native-fields/club-android.png" width="260" alt="Meeting date returned by Book club on Android"> |

</details>

### Phase 1

<details>
<summary>Renderer and optional libraries</summary>

**Status: merged in [PR #1](https://github.com/peterszarvas94/bracket/pull/1).**
See the [compatibility table](COMPATIBILITY.md) for the supported subset and the
[README](README.md) for runnable examples. [Phase 2](#phase-2) records
the follow-up checks on both platforms.

Extract the working demo into libraries that can render the same Hyperview XML
(HXML) on iOS and Android. The smallest useful app opens a bundled document in
SwiftUI or Jetpack Compose, offline. A server-driven app can add navigation,
forms and live updates independently of its choice of controls.

#### What belongs where

Expose separate Swift Package Manager products and Android Gradle modules.
Use idiomatic APIs on each platform. Publish a compatibility table for HXML and
Datastar with columns for SwiftUI, Compose and the required plugin. Distinguish
standard HXML from namespaced extensions. Mark partial support and link to
working examples. The lists below are targets, not claims about today's demo.

| Library | Responsibility | Depends on |
| --- | --- | --- |
| Renderer | Parse documents and fragments, resolve styles and IDs, render native views, expose interactions and plugin registration. | Platform UI and XML APIs |
| Runtime | Follow links, manage navigation and form drafts, send HTTP requests and apply targeted responses. | Renderer |
| Controls | Supply optional native presentations such as menus and sheets through the public plugin API. | Renderer |
| Datastar | Apply element patches, bind signals to native state and send selected signals with requests. | Runtime |

The renderer accepts HXML directly. It needs no WebView, JavaScript engine,
network connection, server SDK, templ or Datastar. Controls work offline.
The runtime works with ordinary request/response HTTP. Installing Datastar
doesn't install controls, or vice versa.

Bandcash is a separate consumer. Keep its ledger, routes, presentation models,
templates, icons, colors and custom views in the example app. The libraries must
build without the example and contain no Bandcash names, expense fields, fixed
screen IDs or special cases for styles such as `wallet` and `paid`.

#### HXML and extensions

Use the Hyperview reference as the contract: https://hyperview.org/docs/reference_index

Start with the following subset. Document supported attributes, defaults,
element nesting, behaviors, limitations and platform differences alongside
working examples. Check the existing demo against the reference before moving
any of its conventions into a library.

- **Structure:** `doc`, `screen`, `body`, `header`, `view`, `text`, `list`, `item`.
- **Styles:** `styles`, `style` and named style references. Start with layout,
  spacing, text and color properties used by the examples. Style names describe
  appearance; they don't select application-specific components.
- **Forms:** `form`, `text-field`, `picker-field` and `picker-item`, including
  initial values and named fields for submission.
- **Interactions:** behavior attributes and `behavior` children, press and load
  triggers, local screen links, push, back, navigate and targeted replacement.
  Support the existing Hyperview alert extension for confirmation.

Resolve elements and attributes by namespace URI and local name, independent of
the chosen XML prefix. Use `https://hyperview.org/hyperview` for standard HXML.
Use Hyperview's custom elements and behaviors for extensions. Prefer a standard
element when it already expresses the interaction.

Provide a public, per-host registry for native element renderers, namespaced
attribute bindings and behavior handlers. A plugin can render children and dispatch actions
through the host. Register first-party controls and third-party plugins through
the same API. Reject duplicate registrations explicitly. Report unsupported
extensions without crashing or executing unknown actions; keep the rest of the
screen usable. Demonstrate this with a small external plugin.

#### Requests and live updates

1. **Plain HTTP first.** Request documents as `application/vnd.hyperview+xml`
   and fragments as `application/vnd.hyperview_fragment+xml`. Resolve relative
   links, submit named fields and apply responses to the requested target.
   The server owns validation, permissions, available actions and saved data.
   Navigation, focus and unsent edits belong to the client.
2. **Go and templ.** Keep separate HTML and HXML templates over shared Go data,
   actions, authorization and validation. Choose the representation using
   `Accept`, set `Vary: Accept` and render only the selected template. Check
   XML namespaces, closing tags and escaping of text, attributes and URLs in
   templ output with a real XML parser. Any server that emits valid HXML works.
3. **Optional streaming.** Use stock Datastar JS for HTML and stock
   `datastar-go` for both representations. A small optional Go adapter can
   select a templ component, render it and pass the result to
   `sse.PatchElements`. Keep Datastar imports out of the plain HTTP helpers.
   No fork, custom event envelope or second template language.
4. **Native plugin.** Subscribe only when enabled. Use `text/event-stream`
   for the response and negotiate HXML for element payloads. Cancel stale
   subscriptions on navigation and refresh current regions and signals on
   reconnect. Replace the demo's `urn:demo:live` convention and raw SSE handling
   during migration.

#### Datastar subset for native clients

The backend can send the same signal patch to all three clients. Only element
patches need different markup: HTML for the browser, HXML for native clients.

| Feature | Phase 1 target |
| --- | --- |
| `datastar-patch-elements` | Reassemble multiline `elements` data. Apply one rooted HXML fragment by matching its stable ID in default `outer` mode. Preserve unrelated native state. |
| `datastar-patch-signals` | Accept JSON from stock `sse.PatchSignals`. Support nested merge patches, `null` deletion and `onlyIfMissing`. |
| Native bindings | Bind text, visibility, disabled state and two-way input values to direct signal paths such as `$form.title` through namespaced HXML attributes. |
| Requests | Send explicitly selected signals in the format stock `datastar.ReadSignals` accepts. Keep ordinary HXML form submissions available. |
| Custom controls | Expose signal observation and updates through the plugin's public API. |

Keep signal state scoped to the current document. Use SwiftUI Observation and
Compose state so a signal change updates the views that read it without sending
new markup. For example, a patch of `{"saving":false}` can re-enable a bound
Save button on every platform.

**Web only:** script injection helpers, including scripts delivered as element
patches, JavaScript expressions and computed expressions. Native clients never
execute scripts. Skip unsupported patches, including arbitrary CSS selectors,
other patch modes and missing targets, with a diagnostic.

References: https://data-star.dev/reference/sse_events and
https://data-star.dev/guide/reactive_signals

#### Implementation order and acceptance checks

1. **Prove the renderer.** Build a minimal non-Bandcash app on each platform.
   With networking disabled and only the renderer linked, open the same bundled
   HXML document and inspect its layout, list, styles and inputs.
2. **Prove extensibility.** Add a control and an independently written plugin
   without editing the renderer. Change the XML prefix and verify both still
   work. Remove the plugins and verify ordinary HXML still renders.
3. **Prove plain HTTP.** Run the Go/templ example without Datastar. Check
   navigation, form submission, validation, confirmation and targeted updates
   on both platforms. Inspect HTML, HXML and fragment response types and bodies.
4. **Prove live updates.** Enable Datastar without the controls package.
   Send the same JSON signal patch to web and mobile and verify a bound control
   updates without a markup patch. Round-trip a bound input through `ReadSignals`.
   Check nested updates, deletion, `onlyIfMissing` and reconnects. Verify an
   unrelated element patch preserves an open form draft and a script patch
   has no effect on native clients.
5. **Migrate the Expenses demo.** Consume the public packages and remove the
   duplicate app-local renderer and runtime. On an iOS simulator, Android
   emulator and browser, create an expense, record a payment on another client
   and verify all totals converge. Check filters, sorting, private validation
   errors and native light/dark presentation. Keep screenshots and build
   instructions for both the minimal example and the demo.

Phase 1 ends with installable local packages, the compatibility table, plugin and
Go examples, and the migrated demo. Full Hyperview parity, additional server
frameworks and a production Bandcash rollout are outside this phase.

</details>

### Phase 2

<details>
<summary>Standalone hosts and recovery</summary>

**Status: verified locally.** [Phase 1](#phase-1) shipped in PR #1.
See the [installation steps](README.md#standalone-hosts), [recovery contract](COMPATIBILITY.md#recovery)
and [Live books walkthrough](examples/live/README.md).

#### Device results · 14 December 2026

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

#### Goal

A developer can add Bracket to an existing SwiftUI or Compose app, open a
bundled screen, then use the same library to edit a remote screen without
losing work when a request fails. Prove this with Reading list and Book club
in clean host projects outside this checkout. Keep Bandcash as the live,
three-client example.

#### 1. Close the Phase 1 verification gaps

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

#### 2. Make navigation and recovery predictable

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

#### 3. Prove installation outside the repository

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

#### Done when

The verification table has results for both platforms, the recovery scenarios
pass in real hosts, and a fresh checkout can reproduce both external installs.
Repeat the Bandcash create-and-pay flow across web, iOS and Android and check
that totals converge. Update the guide and compatibility table with verified
behavior and include screenshots from the native runs.

Public package publication, full Hyperview support, additional server
frameworks and a production Bandcash rollout are separate decisions.

**Later demo polish:** Revisit subtle feedback for remote changes once the
renderer is stable. A local save and its live echo should never flash twice.

</details>

### Phase 3

<details>
<summary>Native forms</summary>

The [renderer](COMPATIBILITY.md#hxml) now handles multiline text, switches
and single or multiple choices. The runtime collects fields inside layout
containers and preserves repeated names in URL-encoded POSTs. An explicit
empty selection overrides the initial `selected` attributes.

#### Device results · 14 December 2026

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

</details>

### Phase 4

<details>
<summary>Local actions</summary>

The renderer handles six standard [Hyperview actions](https://hyperview.org/docs/reference_behavior_attributes)
without a runtime, server or plugin. Use an explicit `target` ID in the
rendered screen or subtree. See [compatibility](COMPATIBILITY.md#hxml)
for the supported inputs and limits.

#### Device results · 14 December 2026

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

</details>

### Phase 5

<details>
<summary>Native images</summary>

The renderer supports [HXML images](https://hyperview.org/docs/reference_image)
from app resources and base64 data URIs. It uses ImageIO and SwiftUI on iOS,
BitmapFactory and Compose on Android. See [compatibility](COMPATIBILITY.md#hxml)
for dimensions, formats and size limits. Remote image URLs are outside this subset.

#### Device results · 14 December 2026

Base `d206713` with Phase 5 changes. SwiftUI ran on Revyl and Compose on
Asimov's Android emulator.

| Case | Result on both platforms |
| --- | --- |
| [Reading list](examples/offline/reading.hxml) | All three bundled illustrations appeared beside the correct books. Tapping the Solaris cover revealed 1961. Hiding it kept the two-line note, Finished status and sharing selection. |
| [Book club](examples/plain/shelf.templ) | Choosing Solaris replaced the Kindred illustration, title and author together. The data URIs in both server responses decoded to the original PNG files. The iOS request capture showed only document requests. |
| Changing sources | With the same installed apps, served a JPEG for Kindred and malformed base64 for Solaris. The JPEG rendered. Switching to Solaris left the cover frame empty, removed the previous image and kept the title and controls visible. Restored the PNG responses. |

The standalone SwiftPM reader ran without a tunnel and captured no requests.
The standalone Maven reader ran in airplane mode with no default network.
Its APK contained the original HXML and three byte-identical cover files.

| Platform | Bundled images | Inline image |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-5/reading-ios.png" width="260" alt="Three covers and the publication year for Solaris"> | <img src="assets/phase-5/club-ios.png" width="260" alt="Solaris in the SwiftUI featured book card"> |
| Compose | <img src="assets/phase-5/reading-android.png" width="260" alt="Bundled covers in airplane mode"> | <img src="assets/phase-5/club-android.png" width="260" alt="Solaris in the Compose featured book card"> |

Revyl iOS builds: Reading list `99bf2e3d-6791-4d50-93ad-880f01f88b5d`,
Book club `2dffc85d-3cf6-421f-ba49-cb3b33e084e3`. Android `assembleDebug`
and `lintDebug` and Go build, tests and vet passed.

</details>

### Phase 6

<details>
<summary>Grouped lists and component coverage</summary>

`list` and `section-list` use the same row traversal for rendering and form
submission. `items` groups rows without changing their layout or key scope.
Keep item keys unique across the list. Use IDs for action targets and names
for form values. See [Compatibility](COMPATIBILITY.md) for the subset.

#### Device checks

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

#### Component matrix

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

#### Ideas recorded at Phase 6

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

</details>

### Phase 7

**Verified.** Sign in with an email code, choose a band, reopen its expenses
after a cold launch and sign out. The same session covers pages, form posts
and live updates. Losing band access clears the list. An expired session
returns to sign-in. A network failure offers retry.

The [Swift host](examples/session/Sessions.swift) and
[Kotlin host](android/session/src/main/java/demo/sessions/Sessions.kt)
own login, cookie persistence and `DELETE /session`. Bandcash owns access.
The development views use the same group and expense data as the web.

<details>
<summary>Signed-in expenses</summary>

The app signs in. Bracket renders protected HXML using the same cookie
store. The server checks every request. See the [roadmap](#roadmap)
and [HTTP contract](COMPATIBILITY.md#app-owned-http-sessions).

| Host | Email sign-in | Protected expenses |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-7/login-ios.png" width="260" alt="Email and Send code on iOS"> | <img src="assets/phase-7/expenses-ios.png" width="260" alt="Live expenses with access confirmed on iOS"> |
| Compose | <img src="assets/phase-7/login-android.png" width="260" alt="Email and Send code on Android"> | <img src="assets/phase-7/expenses-android.png" width="260" alt="Live expenses with access confirmed on Android"> |

#### What ran

The [Swift app](examples/session/Sessions.swift) shares `HTTPCookieStorage`
with Bracket. The [Android app](android/session/src/main/java/demo/sessions/Sessions.kt)
installs a process-wide [CookieManager](android/session/src/main/java/demo/sessions/Cookies.kt).
For this single development origin it saves the root session cookie at
login using an Android Keystore key, restores its remaining lifetime and
gets a fresh CSRF cookie on the next launch. This assumes Bandcash's fixed
session lifetime. A server that rotates cookies needs a store that persists
those changes too.

The server was Bandcash `6884ac14` with a fresh seeded SQLite database,
local Mailpit and temporary development views. The hosts require that
integration; the anonymous Bracket demo and stock Bandcash cannot serve
these screens. No production routes or accounts were used.

#### Reproduce the development integration

1. In a separate Bandcash development checkout, seed an isolated database
   and set `DEV_SMTP_ADDR` to the local mail catcher. Serve on loopback
   port 8792. Give the two seeded accounts access to **Seed Wedding Band**,
   which has an active seeded subscription. A read-only band can serve the
   list but redirects a POST to subscription management.
2. In `group.IndexPage` and `expense.IndexPage`, negotiate
   `application/vnd.hyperview+xml` after loading the existing page data.
   Render separate templ documents. Link `AllGroups` entries to
   `/groups/:groupId/expenses` with `action="navigate"`. Render keyed
   `Expenses` rows using title, date, amount and currency. Keep the HTML
   views and the existing authentication, group and billing middleware.
3. For the two probes in the screenshots, put a GET and POST under that
   same group middleware. Set `ds:stream="session-live"` on the expense
   document. Send an outer patch for `id="live"` showing **Live** and
   periodically close the stream so reconnects check access again.
   Use `action="replace" verb="post" href="session-check" target="check"`
   to return a matching HXML fragment showing **Access confirmed**.
   These probes exercise authenticated transport without writing a payment.
4. Build `bash ios/host.sh session` or the Revyl `sessions` profile and
   tunnel only port 8792. For a local Android emulator run
   `mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :session:installDebug`.
   Launch **Sessions**. Use **Retry** if the tunnel started after the app.

#### Device results

Verified on the Asimov Android emulator and a Revyl iOS simulator:

- The native forms sent `POST /login` and `POST /verify` with server-issued
  CSRF cookies and matching headers. Two different emailed codes produced
  two distinct active `code` sessions. Both hosts opened `/groups` with a
  GET after verification. Killing and relaunching both apps kept the same
  two sessions. Each could reopen the band, receive **Live** and confirm
  access with a CSRF-protected POST.
- With the same runtime and Bandcash's development login, removing membership
  cleared the expense list and offered **Bands**. The account remained
  signed in and the band disappeared from its list. Expiring the sessions
  returned both apps to sign-in. Switching seeded accounts showed the new
  memberships. With email login, Android also detected revocation when its
  stream reconnected. An already open stream needs server-side revalidation
  or closure to detect a change.
- Both hosts sent `DELETE /session`. The server had zero active sessions
  afterwards. Cold launches showed email sign-in again.

[Phase 8](#phase-8) uses the same sessions to record an expense payment.

</details>

### Phase 8

**Verified.** The [Swift editors](examples/session/Editors.swift) and
[Kotlin editors](android/session/src/main/java/demo/sessions/Editors.kt)
use `ds:send` to submit an integer amount, a calendar date and a stable
submission ID. Both phones kept rejected edits.

After a lost response, neither phone repeated the write. Manually sending
the same form again produced one payment per submission ID. Both phones
and the browser agreed on the remaining amount and wallet balance.

<details>
<summary>Record a payment</summary>

Two signed-in users recorded partial payments on the same 45,000 HUF
expense. Each lost the response after the server committed. Both apps
kept the draft and neither automatically submitted it again.

| Host | Rejected input | Lost response | Refreshed ledger |
| --- | --- | --- | --- |
| SwiftUI | <img src="assets/phase-8/rejected-ios.png" width="220" alt="Rejected 45,000 HUF on December 13"> | <img src="assets/phase-8/unconfirmed-ios.png" width="220" alt="Unconfirmed 12,500 HUF on iOS"> | <img src="assets/phase-8/ledger-ios.png" width="220" alt="Both payments on iOS"> |
| Compose | <img src="assets/phase-8/rejected-android.png" width="220" alt="Rejected 50,000 HUF on December 12"> | <img src="assets/phase-8/unconfirmed-android.png" width="220" alt="Unconfirmed 5,000 HUF on Android"> | <img src="assets/phase-8/ledger-android.png" width="220" alt="Both payments on Android"> |

#### What ran

Start with the [Phase 7 setup](#phase-7)
on Bandcash `6884ac14`. Give both accounts admin access to **Seed Wedding
Band**. In the temporary HXML expense list, link each row to its detail URL.
Negotiate HXML in `expense.ShowPage` using the same `ExpenseData` as HTML
and `store.GetWalletCashBalance` for the wallet. Show the payment form only
to managers with write access and an outstanding balance.

The [Swift](examples/session/Editors.swift) and
[Kotlin](android/session/src/main/java/demo/sessions/Editors.kt) editors
write an integer and a calendar day into the document’s signals. Use
`urn:example:fields` for `f` and `urn:bracket:datastar` for `ds`. Render
the current date, a fresh `utils.GenerateID("lps")` and the expense’s
payment URL in place of these example values:

```xml
<form id="payment">
  <f:integer signal="$payment.amount" label="Amount (HUF)"/>
  <f:date ds:bind="$payment.paidOn" value="2026-12-14" label="Paid on"/>
  <text-field hide="true" ds:bind="$payment.submissionId" value="lps_example"/>
  <text action="replace" verb="post" target="payment"
        href="/groups/group-id/expenses/expense-id/payments"
        ds:send="$payment.amount $payment.paidOn $payment.submissionId">Record payment</text>
</form>
```

The existing `RecordPayment` handler reads the nested JSON through the
normal session, CSRF, subscription and permission checks. Bandcash owns
validation and deduplication. The submission ID lasts for the displayed
form. Reloading the document creates a new attempt, so check the ledger
before entering a payment again.

#### Device results

Verified on Asimov Android, Revyl iOS and Chromium with a fresh seed.
Both phones opened the December 2026 **Próbaterem bérlés** expense before
either submitted. The **Próba** wallet started at −1,035,000 HUF.

1. Android submitted 50,000 HUF dated December 12. `422` kept both fields
   and created no receipt. Correcting it to 5,000 HUF recorded one payment.
2. The still-open iOS form showed the original balance. The server rejected
   45,000 HUF dated December 13 because only 40,000 HUF remained. Both fields
   survived. Correcting it to 12,500 HUF recorded the second payment.
3. For each corrected POST, a loopback proxy closed the connection after
   Bandcash returned `303`, before forwarding the response. The request log
   showed no automatic retry. After checking the ledger independently, we
   deliberately resubmitted the unchanged form to exercise deduplication.
   The server returned `303` without another payment.
4. On both phones the proxy returned `503` for the next detail GET.
   **Retry** sent only that GET. After refresh, both phones and the browser
   showed 17,500 HUF paid, 27,500 HUF remaining and −1,052,500 HUF in the
   wallet. SQLite confirmed two payments and two distinct submission IDs.

See [recovery](COMPATIBILITY.md#recovery) for the runtime contract.

</details>

### Phase 9

**Verified.** Both apps opened an expense on the second page of rental
results, corrected a rejected PUT and returned to the same row. The list
reloaded from the server. A failed Back request kept the unsaved title
until Retry fetched the saved detail.

<details>
<summary>Find and edit expenses</summary>

Two admins edited **#EXP-26-270** in Seed Data Lab. Both returned to the
same position on page 2 of 66 rental results. The list showed the saved
expense from a new GET.

| Host | Filter and page | Rejected title | Back after saving |
| --- | --- | --- | --- |
| SwiftUI | <img src="assets/phase-9/page-ios.png" width="220" alt="Rental results, page 2 on iOS"> | <img src="assets/phase-9/rejected-ios.png" width="220" alt="Empty title and March 20 retained"> | <img src="assets/phase-9/return-ios.png" width="220" alt="March van rental at the original position on iOS"> |
| Compose | <img src="assets/phase-9/page-android.png" width="220" alt="Rental results, page 2 on Android"> | <img src="assets/phase-9/rejected-android.png" width="220" alt="Rejected title with the changed date"> | <img src="assets/phase-9/return-android.png" width="220" alt="March van rental at the original position on Android"> |

#### Reproduce the development integration

Use the [signed-in hosts](#phase-7) and [expense detail](#phase-8)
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

#### Device results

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

</details>

### Phase 10

**Verified.** The signed-in hosts register two HXML elements for native
file selection, upload, PDF preview and sharing. Both recovered from a
lost upload response with a GET, kept denied and incomplete statements
out of the preview and shared only the downloaded file.

<details>
<summary>Attach and share files</summary>

The [SwiftUI](examples/session/Files.swift) and
[Compose](android/session/src/main/java/demo/sessions/Files.kt) hosts register
two elements with Bracket. Bandcash checks permissions, processes the upload
and generates the statement. The hosts handle file access and presentation.
Neither element needs signals or a change to the shared runtime.

| Host | Event files | Private statement | System share sheet |
| --- | --- | --- | --- |
| SwiftUI | <img src="assets/phase-10/files-ios.png" width="220" alt="Three files on Late Night Jazz Room on iOS"> | <img src="assets/phase-10/statement-ios.png" width="220" alt="Jordan Vale’s statement in PDFKit"> | <img src="assets/phase-10/share-ios.png" width="220" alt="Share sheet with Save to Files"> |
| Compose | <img src="assets/phase-10/files-android.png" width="220" alt="The same three files on Android"> | <img src="assets/phase-10/statement-android.png" width="220" alt="Riley Knox’s statement in PdfRenderer"> | <img src="assets/phase-10/share-android.png" width="220" alt="Sharing one PDF from the second page"> |

#### Reproduce the development integration

Use the [signed-in hosts](#phase-7) with the isolated [Phase 9 seed](#phase-9)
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

#### Device results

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

</details>

### Phase 11

**Verified.** Both apps added, copied and removed rows, selected members
and saved cuts, expenses and notes together. A malformed response and a
duplicate member left the drafts intact. Chrome and SQLite confirmed the
same four payouts across two events.

<details>
<summary>Edit event participants</summary>

The [signed-in hosts](#phase-7) used the same Bandcash draft and save
handlers as Chrome. The optional Datastar plugin now reads `ds:signals` on
the root of a form response. This lets a server return a new row order,
remove stale keys and keep metadata that has no visible field.

| Host | Duplicate member | Saved participants |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-11/rejected-ios.png" width="240" alt="Both Quinn rows retained after rejection"> | <img src="assets/phase-11/saved-ios.png" width="240" alt="Morgan and Quinn on Festival Side Stage"> |
| Compose | <img src="assets/phase-11/rejected-android.png" width="240" alt="Riley’s copied payout and note after rejection"> | <img src="assets/phase-11/saved-android.png" width="240" alt="Casey and Riley on Late Night Jazz Room"> |

#### Reproduce the development integration

Use the [Phase 10 setup](#phase-10) with Bandcash `6884ac14`, an isolated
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

#### Results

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

</details>
