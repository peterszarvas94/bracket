# Bracket and Bandcash

## Platform map

Start with **one signed-in expense list**. Keep the native sign-in flow in the
app and let Bracket load a protected screen using the same HTTP session.
Use the real Bandcash handlers in development. The in-memory demo has no users
or permissions.

1. **Read.** Sign in with an email code, open `/groups`, choose a band and
   load `/groups/:groupId/expenses`. Serve HTML and HXML from the same data.
   Relaunch the app and confirm the server still recognizes the session.
2. **End access.** Expire the session, revoke group access and sign out with
   `DELETE /session` in separate runs. Distinguish a login redirect, a denied
   request and a lost connection. Check that the next account cannot see old
   drafts, pages or stream events.
3. **Write once.** Record a payment with an integer `payment.amount`, a
   `payment.paidOn` date (`YYYY-MM-DD`) and a stable `payment.submissionId`.
   Check invalid input, success and a lost response. Keep rejected edits.
   Verify the ledger before resubmitting an uncertain payment.
4. **Broaden coverage.** Try a filtered list, an edited expense, an event
   attachment and a PDF statement. Use native pickers, sharing and previews.
   Add a shared API only where the host cannot use an existing extension.

### What to investigate first

- **One HTTP session.** Swift uses a private default `URLSession`. Android
  opens `HttpURLConnection` requests without configuring a cookie store.
  Let the host supply platform settings for pages, actions and streams.
  Cookie persistence and sign-in UI belong to the app. A browser or WebView
  session does not automatically transfer to either client.
- **Request and response access.** Bandcash checks a same-origin `Origin` or
  `Referer` on writes as well as a matching CSRF token. Use the server-issued
  field or a trusted host header. Keep credentials out of HXML. Expose status,
  media type and redirect destination before treating a response as a failed
  load. A `303` means a new GET, not a second payment.
- **Native values.** Try a registered Swift or Kotlin editor and the existing
  request-body hook first. The ordinary form collector skips custom elements.
  If several editors need to contribute fields, connect them to form
  submission rather than building Bandcash-specific inputs into Bracket.

### Where the demo differs

Bandcash normally sends a **finite response to each Datastar action**.
It can include several HTML and signal patches, a notification, or browser
script navigation. A validation notification can travel on HTTP 200; an
unhandled validation response can be 422. The native runtime expects one
matching HXML fragment after a POST. Its optional long-lived event stream
is a different request with different retry rules.

Start with a negotiated HXML fragment or a same-origin redirect. Use finite
event responses only where a single result is insufficient. Render HXML and
explicit navigation instead of interpreting HTML or scripts on the device.

### Audit scope

This is a source review of Bracket `b42d1fc` and Bandcash `6884ac14`, not a
device test of a migrated app. App and server rows assign responsibility;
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
