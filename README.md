# Bandcash Expenses · hypermedia demo

One Go application, two renderers. The browser receives HTML. Android receives
a subset of Hyperview XML (HXML) and renders it with Jetpack Compose and
Material 3. Both connect directly to Go.

Android uses the system typeface, Material 3 components and the phone's
light or dark theme. On Android 12 and newer, the palette comes from
Material You. The browser uses Bandcash's typography and colors.

Expenses is interactive. The other sidebar and dock destinations open small
read-only previews. All data is fictional, anonymous and shared in memory.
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

Install `android/build/outputs/apk/debug/HypermediaDemo-debug.apk`.
Only the debug build allows HTTP.

## Try it

1. Choose **Filters**, then **Outstanding**. Open **Van hire** to see a
   partly paid expense. **Record payment** offers the remaining balance.
2. Leave **Summary** open on the other client. Confirm the payment and watch
   the totals change. The expense leaves the outstanding list.
3. Use **Add expense**, choose a wallet and submit `0`. Correct the amount
   and submit again. Only the submitting client gets validation feedback.
4. Open **Events** from the phone dock, then go back. Use the menu for the
   full list of pages, or search for a page by name.

## Rendering contract

`main.go` chooses the representation from `Accept`. Go supplies the rows,
totals, available actions, confirmation text, filter and sort links, form
fields and validation. `pages.go` defines shared navigation and preview data.
`ui/screen.go` is the presentation model for `ui/web.html` and `ui/native.hxml`.

```sh
curl -H 'Accept: application/vnd.hyperview+xml' http://asimov:8787/
curl -N -H 'Accept: text/event-stream, application/vnd.hyperview+xml' http://asimov:8787/live
```

Omit the XML media type for HTML. POST actions return an item or form fragment.
The live stream sends the current `entries` and `summary` on connection and
after each write. `ui/client.js` replaces matching regions in the browser.
Android's `Document.kt`, `Runtime.kt` and `Http.kt` do the same for HXML,
keeping drafts and navigation local. A `live:href` attribute in `urn:demo:live`
advertises the stream. This extension and compiled style roles are specific
to this renderer. HXML reference: https://hyperview.org/docs/reference_index

Icons are renderer-owned. A role such as `calendar` maps to an outline in
`ui/icons.svg` on the web and a Material Symbol via `Glyph.kt` on Android.
A future SwiftUI client can map those roles to SF Symbols.

## Assets

- Inter from the Bandcash UI, converted to TrueType for the browser:
  `Inter-LICENSE.txt` (SIL Open Font License).
- Google Material Symbols Outlined, 24dp Android vectors, with Compose
  handling tint: `Material-Symbols-LICENSE.txt` (Apache 2.0).
  Source: https://fonts.google.com/icons
