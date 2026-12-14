# Phase 8: record an expense payment

Two signed-in users recorded partial payments on the same 45,000 HUF
expense. Each lost the response after the server committed. Both apps
kept the draft and neither automatically submitted it again.

| Host | Rejected input | Lost response | Refreshed ledger |
| --- | --- | --- | --- |
| SwiftUI | <img src="assets/phase-8/rejected-ios.png" width="220" alt="Rejected 45,000 HUF on December 13"> | <img src="assets/phase-8/unconfirmed-ios.png" width="220" alt="Unconfirmed 12,500 HUF on iOS"> | <img src="assets/phase-8/ledger-ios.png" width="220" alt="Both payments on iOS"> |
| Compose | <img src="assets/phase-8/rejected-android.png" width="220" alt="Rejected 50,000 HUF on December 12"> | <img src="assets/phase-8/unconfirmed-android.png" width="220" alt="Unconfirmed 5,000 HUF on Android"> | <img src="assets/phase-8/ledger-android.png" width="220" alt="Both payments on Android"> |

## What ran

Start with the [Phase 7 setup](PHASE-7.md#reproduce-the-development-integration)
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

## Device results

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
