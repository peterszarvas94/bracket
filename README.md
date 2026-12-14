# Hypermedia demo: Tour fund

One Go screen, rendered as HTML in a browser and as a subset of Hyperview XML
(HXML) in native Jetpack Compose. Both clients connect directly to Go.
The server uses the Go standard library. The browser uses built-in APIs.
Android declares only Compose Activity and Material 3 alongside Kotlin. The
HXML parser, renderer and live updates are implemented here.

## Run

Use Go 1.26+ and Make. From the project root:

```sh
make run
```

Open http://asimov:8787/ on the tailnet. The server listens on port 8787 on
all interfaces. This is a shared, anonymous, in-memory demo. Restart to reset.

With one Android emulator running, in another terminal:

```sh
make install
```

This uses mise with Java 21, Gradle 8.13.0 and android-sdk 22.0 (Android platform
36 and build tools installed). With a regular SDK and Gradle installation,
use `gradle -p android assembleDebug` and install the debug APK from
`android/build/outputs/apk/debug/`. The emulator reaches the host through
`10.0.2.2:8787`; override the root URL using `-Porigin=http://asimov:8787/`
when building for a tailnet-connected phone. Only the debug build allows HTTP.

## See it work

1. Tap **Add expense** on Android, select a category and submit `0` as the amount.
2. Add an expense on the web. Both totals and lists change. The Android draft
   and validation message stay in place.
3. Correct the amount on Android and submit. The web list updates without a reload.
4. Open an expense on either client. Select **Pay** and confirm.
   Go marks the expense paid in memory. No real money moves.
5. Switch between **All**, **Unpaid** and **Paid**. Change the sort order
   from the web list or Android overflow menu. Both follow links supplied by Go.
6. Open **Spending by category** in the desktop sidebar or the drawer on
   smaller screens. Add an expense on the other client. The open breakdown
   and sidebar update live. Category totals cover the whole fund.

Inspect the initial native document and its live stream:

```sh
curl -H 'Accept: application/vnd.hyperview+xml' http://asimov:8787/
curl -N -H 'Accept: text/event-stream, application/vnd.hyperview+xml' http://asimov:8787/live
```

Omit the XML media type for the web versions.

## Follow a request

| Layer | Where to look |
| --- | --- |
| Application | `main.go`: `screen` calculates the unpaid total, `item` supplies available actions, `submit` validates inputs, `pay` checks and updates the ledger under a lock. |
| Representations | `ui/screen.go`: presentation types shared by `ui/web.html` and `ui/native.hxml`. `Accept` selects the representation. |
| Browser | `ui/web.html` renders the same destinations, filters, sorts, fields and confirmations as HXML. `ui/client.js` places navigation in the sidebar or drawer and applies form and `EventSource` responses. |
| Native document | `android/src/main/java/demo/hypermedia/Document.kt`: use Android's XML pull parser and replace a subtree by ID. |
| Native runtime | `Runtime.kt`: hold the latest document and draft edits in Compose state. `Http.kt` uses `HttpURLConnection` for requests and live events. |
| Native rendering | `MainActivity.kt` maps the screen, app bar, drawer and navigation to Material 3. `Controls.kt` renders content, fields, sheets and alerts. `Glyph.kt` draws the icons. Android supplies the light/dark theme and dynamic colors on Android 12+. |

For example, the server can offer this alert option:

```xml
<alert:option alert:label="Pay" href="/expenses/2/pay"
              verb="post" action="replace" target="entry-2"/>
```

`Runtime.follow` sends the POST, including any enclosing form's named fields
as URL-encoded values. Go replies with `application/vnd.hyperview_fragment+xml`.
The returned `item` replaces `entry-2`. For an add, the returned `form`
contains either the original values and an error, or blank inputs and a
load behavior that takes the user back to the list.

`GET /live` immediately streams `total`, `entries` and `summary` on both clients,
then sends fresh versions after each write. Each SSE message holds one
rendered HTML or HXML element. The web uses `data-region` for the two copies
of `summary`, and IDs for single targets. The stream never carries private
form feedback. A new connection gets the latest snapshot.

## HXML scope

The vocabulary follows https://hyperview.org/docs/reference_index. This client
handles `doc`, `screen`, `body`, `header`, `view`, `form`, `text-field`,
`picker-field`, `picker-item`, `list`, `item`, plain `text`, and a subset of
`behavior` and `alert:option`. It supports GET navigation, pushing embedded
screens, back and POST/replace. Style names select compiled Compose controls.
`live:href` in `urn:demo:live` is a demo extension
that advertises the SSE endpoint. The React Native client would need support
for this extension and its own style definitions to reproduce the experience.

To try a server-only change, change the label in `expense.item`, restart Go
and reconnect. The APK only needs rebuilding for new native capabilities.
