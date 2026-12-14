# Bracket and Bandcash

## Platform map

**Phase 11 verified participant editing.** Both native apps edited multiple
payouts, recovered rejected drafts and removed rows saved in Chrome.
See the [roadmap](#roadmap), [workflow inventory](#workflow-inventory)
and [demo setup](#bandcash-demo).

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

## Roadmap

Use one Bandcash workflow at a time. Verify it on iOS and Android against
the development server, then fix failures before starting the next phase.
The [workflow inventory](#workflow-inventory) assigns responsibility. The
[component matrix](site/components.go) is a reference, not a build order.

### Phase 7 · [Signed-in expenses](PHASE-7.md)

**Verified.** Sign in with an email code, choose a band, reopen its expenses
after a cold launch and sign out. The same session covers pages, form posts
and live updates. Losing band access clears the list. An expired session
returns to sign-in. A network failure offers retry.

The [Swift host](examples/session/Sessions.swift) and
[Kotlin host](android/session/src/main/java/demo/sessions/Sessions.kt)
own login, cookie persistence and `DELETE /session`. Bandcash owns access.
The development views use the same group and expense data as the web.

### Phase 8 · [Record one payment](PHASE-8.md)

**Verified.** The [Swift editors](examples/session/Editors.swift) and
[Kotlin editors](android/session/src/main/java/demo/sessions/Editors.kt)
use `ds:send` to submit an integer amount, a calendar date and a stable
submission ID. Both phones kept rejected edits.

After a lost response, neither phone repeated the write. Manually sending
the same form again produced one payment per submission ID. Both phones
and the browser agreed on the remaining amount and wallet balance.

### Phase 9 · [Find and edit expenses](PHASE-9.md)

**Verified.** Both apps opened an expense on the second page of rental
results, corrected a rejected PUT and returned to the same row. The list
reloaded from the server. A failed Back request kept the unsaved title
until Retry fetched the saved detail.

### Phase 10 · [Attach and share files](PHASE-10.md)

**Verified.** The signed-in hosts register two HXML elements for native
file selection, upload, PDF preview and sharing. Both recovered from a
lost upload response with a GET, kept denied and incomplete statements
out of the preview and shared only the downloaded file.

### Phase 11 · [Edit event participants](PHASE-11.md)

**Verified.** Both apps added, copied and removed rows, selected members
and saved cuts, expenses and notes together. A malformed response and a
duplicate member left the drafts intact. Chrome and SQLite confirmed the
same four payouts across two events.

### How to extend Bracket

Keep business state in Go and transient UI state on the device. Render HTML
and HXML separately over shared data and actions. Use stock Datastar on the
web. Native hosts never run scripts. Try Swift or Kotlin before adding a
shared API. Keep bundled rendering offline, with controls and Datastar optional.

Production migration and public releases are separate decisions.

## Workflow inventory

Ready, Partial and Gap describe runtime support. App and Server identify
work that belongs in a native host or on the server.

### First signed-in screen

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

### First expense payment

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Open and cancel a form | Embedded screen, Back | Embedded screen, Back | Dialog or route | Ready | Use push and back for screens in the same document. |
| Enter an amount and date | FormatStyle, DatePicker | NumberFormat, DatePicker | Localized fields | App | Keep display text separate from the integer amount and calendar date. |
| Submit a native field | Binding | Compose state | Named form control | Partial | Registered editors can write signals for ds:send. Ordinary URL-encoded form collection skips custom elements. |
| Send typed payment data | Int64 | Long | Datastar JSON signals | Ready | Store the amount as a number. Use ds:send to select the amount, date and submission ID for nested JSON. |
| Prevent duplicate payments | Keep submission ID | Keep submission ID | Dialog submission ID | Server | Preserve the same submissionId for the same attempt. Deduplicate in the ledger. |
| Confirm before paying | confirmationDialog | AlertDialog | Form confirmation | Ready | An alert can cancel or dispatch a POST. |
| Refresh one region | Replace by ID | Replace by ID | Patch a fragment | Ready | POST or PUT can replace one matching HXML target on HTTP 200. |
| Report invalid input | RuntimeIssue | RuntimeIssue | 422 or feedback patch | Ready | A 422 keeps edits and reports rejection. Return a 200 form fragment for field errors. |
| Recover a lost response | RuntimeIssue | RuntimeIssue | Review the ledger | Ready | Keep the draft and warn that the result is unknown. Never automatically repeat a payment. |

### Sessions and identity

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Sign in with Google | ASWebAuthenticationSession | Credential Manager | OAuth redirect | App | Complete sign-in with the server. A browser callback does not populate the app’s cookie jar. |
| Use passwords or passkeys | AuthenticationServices | Credential Manager | Password manager, WebAuthn | App | Use platform credentials where the backend supports them. Keep secrets out of markup. |
| Unlock protected data | LocalAuthentication, Keychain | BiometricPrompt, Keystore | WebAuthn user verification | App | Local unlock is distinct from a server session. Android Keystore protects keys. |
| Handle revoked access | HTTPURLResponse | getResponseCode | Login redirect or denial | Ready | Inspect status and same-origin destination. Close the private screen without ending a valid session. |
| Sign out or change account | Replace runtime and session | Clear scoped ViewModel and jar | Clear session cookie | App | End the server session. Drop private screens, pending work, drafts and signals before showing another account. |
| Isolate environments | App container, URLSessionConfiguration | Application ID, cookie store | Separate origins | App | Keep staging and production stores separate. Do not copy browser or WebView cookies. |

### Navigation and links

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Open a relative URL | URL resolution | URL resolution | Link resolution | Ready | Resolve against the last successful page and restrict requests to its origin. |
| Navigate back to results | ScrollViewReader | ScrollState | Browser history | Ready | Push a detail URL. Back reloads the previous query and restores the scroll offset. |
| Handle system Back | Navigation destination, dismiss | BackHandler | History and dialog dismissal | App | Close the top presentation first. Coordinate local back with the app’s stack. |
| Open an invitation | Universal Links, onOpenURL | Verified App Links, intent | HTTPS link | App | Register trusted routes, preserve the return path and leave public share links in the browser. |
| Build the app shell | TabView, toolbar | NavigationBar, Scaffold | Links and landmarks | App | Use native navigation and theming. The demo’s custom dock belongs to its host. |
| Open mail, phone or a site | openURL | ACTION_VIEW, ACTION_DIAL | mailto, tel, HTTPS | App | Register an explicit behavior for approved destinations. Keep session headers inside the app origin. |
| Return from checkout | System browser, Universal Link | Custom Tabs, App Link | Hosted checkout | App | Open a server-issued checkout URL and refresh on return. The server verifies billing state. |

### Queries and actions

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Sort, filter or paginate | URLComponents | Uri.Builder | GET query string | Ready | Follow server-built links with the complete table query. |
| Search as you type | Task cancellation | Coroutine cancellation | Fetch, AbortController | Partial | Full-page links work. Targeted GETs need query values and cancellation of stale results. |
| Submit repeated values | URLQueryItem | Form encoding | FormData | Ready | Multiple choices send repeated names in document order. |
| Update or delete a resource | URLRequest.httpMethod | Request method | Fetch methods | Partial | PUT edits use the same response contract as POST. DELETE remains host-owned. |
| Handle empty success | HTTP status | HTTP status | 204 No Content | Gap | Allow acknowledged actions without a replacement body. Keep empty responses distinct from broken fragments. |
| Receive several patches | URLSession bytes | Response stream | Finite Datastar response | Gap | Process an action’s own event stream in order and finish at EOF. Do not reconnect or replay the write. |
| Send native feedback | Local state or HXML | Local state or HXML | HTML toast or script | Server | Return native fragments, signals or a redirect. Never send browser scripts as native instructions. |
| Edit participant rows | Picker and nested signals | Picker and nested signals | Nested signals | Ready | [Verified](PHASE-11.md) with the existing draft actions and bulk save. Go owns row IDs, order and validation. |
| Subscribe to live updates | URLSession.AsyncBytes | Buffered response reader | EventSource or Datastar | Ready | Optional SSE reconnects and handles outer ID patches and JSON signals. Separate from finite action responses. |

### Files and sharing

| Task | iOS | Android | Web | Responsibility | Notes |
| --- | --- | --- | --- | --- | --- |
| Pick an attachment | fileImporter, PhotosPicker | OpenDocument, PickVisualMedia | File input | App | Register a picker action and handle cancellation, permissions and file access locally. |
| Upload attachments | URLSession | Output stream | FormData multipart | App | The host posts a selected file and refreshes the event after a matching 303. |
| Load avatars and logos | URLSession, ImageIO | HTTP stream, BitmapFactory | Image URL | App | Use a registered image view for protected URLs. Core handles bundled and inline images. |
| Download a private export | URLSession | HttpURLConnection | Attachment response | App | Use session cookies. Expect a PDF and reject redirects and incomplete transfers. |
| Preview and share a statement | PDFKit, ShareLink | PdfRenderer, FileProvider | PDF viewer | App | Bandcash generates the PDF. Hand its contents to the system share sheet. |
| Share a public link | ShareLink | Android Sharesheet | Web Share or clipboard | App | Share only the link or file intended for the recipient. |
| Subscribe to a calendar | Browser or calendar app | Browser or calendar app | OAuth or iCalendar feed | Server | Keep feed grants and Google publishing in Bandcash. The host opens the chosen destination. |

### Lifecycle and local data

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

### Language, accessibility and delivery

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

## Run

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

## Try it

1. Choose **Unpaid expenses** on the dashboard. Open **Van hire** to see a
   partly paid expense. **Record payment** offers the remaining balance.
2. Leave **Summary** open on the other client. Confirm the payment and watch
   the totals change. The expense leaves the outstanding list.
3. Use **Add expense**, choose a wallet and submit `0`. Correct the amount
   and submit again. Only the submitting client gets validation feedback.
4. Open **Events** from the phone dock. Use the menu for **Expenses** and **Wallets**.

## Rendering contract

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
