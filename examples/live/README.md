# Live books · Datastar plugin

The browser uses stock Datastar JS. Both native hosts install the optional
[Datastar plugin](../../docs/src/content/docs/plugins/datastar.md) and run no JavaScript.
Run `go run ./examples/live` from the checkout root. Open
http://localhost:8791/books/a and follow the [host setup](../../docs/src/content/docs/plugins/live-books.md).
The Android emulator uses `10.0.2.2` instead of `localhost`.
The hosts request HXML at the same path. All three subscribe to `/live`.
These controls affect everyone connected to this example.

## Signals and patches

Type a different draft on each client. Click **Pause previews** in the
browser. All three show **Paused** and disable **Preview** without replacing
markup. Run these commands one at a time:

```sh
base=http://localhost:8791
control() { curl -fsS -d "$1" "$base/control"; }
control 'action=scenario&case=nested'
control 'action=scenario&case=defaults'
control 'action=scenario&case=delete'
```

Look for **Solaris**, then **Thursday** alongside **Paused**. The last event
removes only Solaris. The browser checks that a key exists before reading it:
reading an absent signal directly can create an empty value before
`onlyIfMissing` runs. Click **Resume**.

```sh
for c in script selector inner missing-target; do
  control "action=scenario&case=$c"
done
control 'action=scenario&case=multiline'
```

Only native subscribers receive these five events. Check the device log for
four diagnostics. **Waiting for chapters** should remain until the final
event replaces it with **Chapter one** and **Chapter two**.

## Reconnect

```sh
curl -fsS "$base/status"
control 'action=disconnect'
control 'action=page&page=b'
curl -fsS "$base/status"
```

After reconnection, expect **Kindred**, the original drafts, one `client`
per open screen and no increase in `posts`. `connections` counts all stream
opens. Each connection receives the current book and pause state. Other
scenarios are one-off events. Stop and restart the server to try a longer
outage.

## Navigation

1. Run `control 'action=navigation&mode=wrong-type'`. Tap **Next meeting**.
   The server returns a document as plain text. The shelf and draft stay put.
2. Run `control 'action=navigation&mode=missing-body'` and tap **Retry**.
   The screen has no body. Check that `visits` increased at `/status`.
3. Tap **Preview**. The relative link still posts to `/books/preview`.
4. Run `control 'action=navigation&mode=normal'` and tap **Retry**. Expect
   **Thursday at the library** from `/events/b`. Run `control 'action=page&page=a'`.
   Both pages use `id="book"`; only the shelf should change.

## Unconfirmed submissions

Use **Back to books**. Enter a draft. Pick one mode and tap **Preview** once.
The server counts the POST before it sends a response.

```sh
control 'action=behavior&mode=mismatch'
control 'action=behavior&mode=wrong-type'
control 'action=behavior&mode=drop'
control 'action=behavior&mode=timeout'
```

The native response has a different ID, a different media type, a dropped
connection or a 45-second delay. Expect the draft and **Dismiss**. Compare
`posts` at `/status` before and after each tap, including after reconnecting.
It should increase by exactly one. `control 'action=behavior&mode=normal'`
restores the normal `suggestion` fragment. The browser preview always uses
HTML and shares the same POST counter.
