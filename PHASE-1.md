# Bracket · Phase 1

**Status: merged in [PR #1](https://github.com/peterszarvas94/bracket/pull/1).**
See the [compatibility table](COMPATIBILITY.md) for the supported subset and the
[README](README.md) for runnable examples. [Phase 2](PHASE-2.md) records
the follow-up checks on both platforms.

Extract the working demo into libraries that can render the same Hyperview XML
(HXML) on iOS and Android. The smallest useful app opens a bundled document in
SwiftUI or Jetpack Compose, offline. A server-driven app can add navigation,
forms and live updates independently of its choice of controls.

## What belongs where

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

## HXML and extensions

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

## Requests and live updates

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

## Datastar subset for native clients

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

## Implementation order and acceptance checks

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
