# Bracket and Bandcash

## Platform map

**Phase 7 verified the signed-in expense list.** Both hosts used Bandcash’s
email codes, cookies and group permissions in development. The next check
is a payment. See the [roadmap](/reference/platform/roadmap).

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

The original review compared Bracket `b42d1fc` and Bandcash `6884ac14`.
Phase 7 updates the session rows with device results. The development server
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
The [platform map](/reference/platform) assigns responsibility. The
[component matrix](/reference/components) is a reference, not a build order.

### Phase 7 · Signed-in expenses

**Verified.** Sign in with an email code, choose a band, reopen its expenses
after a cold launch and sign out. The same session covers pages, form posts
and live updates. Losing band access clears the list. An expired session
returns to sign-in. A network failure offers retry.

The [Swift host](examples/session/Sessions.swift) and
[Kotlin host](android/session/src/main/java/demo/sessions/Sessions.kt)
own login, cookie persistence and `DELETE /session`. Bandcash owns access.
The development views use the same group and expense data as the web.

### Phase 8 · Record one payment

**Next.** Submit an integer `payment.amount`, a `payment.paidOn` date
(`YYYY-MM-DD`) and a stable `payment.submissionId`. Start with native editors
and the existing request-body hook. Add shared field support only if needed.

Keep rejected edits. On success, compare the ledger and balance on both
phones and in the browser. Lose a response deliberately and confirm the
payment appears once. Never replay an uncertain write automatically.

### Phase 9 · Find and edit expenses

Filter and page through a band’s expenses, open a detail, edit it and go
back. Preserve the filter, scroll position and unsaved input where appropriate.
Let the handlers determine which methods, redirects and response types to add.

### Phase 10 · Attach and share files

Attach a file to an event, download a private statement and share its PDF.
Use platform pickers, previews and sharing. Verify cancellation, denied
access and recovery from an interrupted transfer.

### How to extend Bracket

Keep business state in Go and transient UI state on the device. Render HTML
and HXML separately over shared data and actions. Use stock Datastar on the
web. Native hosts never run scripts. Try Swift or Kotlin before adding a
shared API. Keep bundled rendering offline, with controls and Datastar optional.

Production migration and public releases are separate decisions.
