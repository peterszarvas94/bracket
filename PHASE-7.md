# Phase 7: one signed-in expense list

The app signs in. Bracket renders protected HXML using the same cookie
store. The server checks every request. See the [roadmap](PLATFORM.md#roadmap)
and [HTTP contract](COMPATIBILITY.md#app-owned-http-sessions).

| Host | Email sign-in | Protected expenses |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-7/login-ios.png" width="260" alt="Email and Send code on iOS"> | <img src="assets/phase-7/expenses-ios.png" width="260" alt="Live expenses with access confirmed on iOS"> |
| Compose | <img src="assets/phase-7/login-android.png" width="260" alt="Email and Send code on Android"> | <img src="assets/phase-7/expenses-android.png" width="260" alt="Live expenses with access confirmed on Android"> |

## What ran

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

## Reproduce the development integration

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

## Device results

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

The next check is an actual payment, including validation and a lost response.
