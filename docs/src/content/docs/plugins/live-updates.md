---
title: Live updates
sidebar:
  order: 4
---

The [Datastar plugin](/plugins/datastar) can subscribe to server-sent events. Set `ds:stream` on the document and give replaceable regions stable IDs.

```xml
<doc xmlns="https://hyperview.org/hyperview"
     xmlns:ds="urn:bracket:datastar" ds:stream="/live">
  <screen><body>
    <text ds:text="$count">0</text>
    <text id="book">Kindred</text>
  </body></screen>
</doc>
```

Respond to `/live` with `text/event-stream`. Separate events with a blank line.

```text
event: datastar-patch-signals
data: signals {"count":3}

event: datastar-patch-elements
data: elements <text xmlns="https://hyperview.org/hyperview" id="book">Dune</text>

```

The count now reads **3** and the book is **Dune**.

- **Signals** use JSON. Nested objects merge, arrays replace, `null` deletes keys and `onlyIfMissing true` preserves existing values.
- **Elements** replace one subtree by ID in `outer` mode. Multiline `elements` rows are joined. Other modes, selectors, missing targets and scripts are skipped. Background updates leave unrelated drafts alone.

## Broadcast a change in Go

Each open tab or phone makes its own `GET /live` request. For a public vote on the next book, every handler waits on the same Go channel. Closing it wakes **all** the handlers. Sending a value would wake only one.

Save this as `main.go` in an empty directory. This example updates just the `count` signal.

```go
package main

import (
    "log"
    "net/http"
    "sync"
    "time"

    "github.com/starfederation/datastar-go/datastar"
)

var mu sync.Mutex
var count int
var changed = make(chan struct{})

func vote(w http.ResponseWriter, r *http.Request) {
    mu.Lock()
    count++
    close(changed)
    changed = make(chan struct{})
    mu.Unlock()
    w.WriteHeader(http.StatusNoContent)
}

func live(w http.ResponseWriter, r *http.Request) {
    sse := datastar.NewSSE(w, r)
    for {
        mu.Lock()
        votes, next := count, changed
        mu.Unlock()

        signals := map[string]int{"count": votes}
        if err := sse.MarshalAndPatchSignals(signals); err != nil {
            return
        }
        select {
        case <-r.Context().Done():
            return
        case <-next:
            // Read the latest count.
        case <-time.After(15 * time.Second):
            // Resend the count to keep an idle stream open.
        }
    }
}

func main() {
    http.HandleFunc("GET /live", live)
    http.HandleFunc("POST /vote", vote)
    log.Fatal(http.ListenAndServe("127.0.0.1:8793", nil))
}
```

Start the server:

```sh
go mod init votes
go get github.com/starfederation/datastar-go/datastar@v1.2.2
go run .
```

Open this stream in two terminals:

```sh
curl -N http://127.0.0.1:8793/live
```

Cast a vote from a third terminal:

```sh
curl -X POST http://127.0.0.1:8793/vote
```

Both streams start at `0` and show `1` after the vote. Reopen either stream and it starts at `1`. The handler reads the count and channel together so a vote can’t slip between reading and subscribing. It releases the lock before writing to the network.

The count lives in one Go process. For saved data, notify readers after the database commit. For private groups, authorize each request and use a separate channel per group. The server decides who receives updates.

## Send HTML or HXML

For a book change, render the same data with [separate templates](/source/examples/live/live.templ). Native streams advertise `application/vnd.hyperview+xml` alongside `text/event-stream`. Set `Vary` before starting SSE.

```go
w.Header().Add("Vary", "Accept")
sse := datastar.NewSSE(w, r)
views := brackethttp.Views{HTML: webBook(book), HXML: nativeBook(book)}
if err := sse.PatchElementTempl(views.Select(r)); err != nil {
    return
}
```

## Reconnection

Send current shared state on every connection and keep draft fields out of background updates. There is no replay. For larger updates, send a periodic SSE comment instead of resending the data. The Android stream read timeout and iOS request timeout are both 35 seconds.

**Reconnecting** means the subscription will retry after two seconds. `runtime.reconnecting` stays observable even when another notice is visible. The host supplies headers on each connection. A failed forward request leaves the displayed document subscribed.

Try [Live books](/plugins/live-books) or see the [Datastar event reference](https://data-star.dev/reference/sse_events).
