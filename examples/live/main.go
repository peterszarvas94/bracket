// Standalone, shared demonstration of the native runtime's recovery paths.
package main

import (
	"fmt"
	"log"
	"net/http"
	"strings"
	"sync"
	"time"

	"github.com/peterszarvas94/bracket/brackethttp"
	"github.com/starfederation/datastar-go/datastar"
)

type library struct {
	sync.Mutex
	clients                       map[chan string]bool
	book, navigation, previewMode string
	posts, connections, visits    int
	pending                       bool
}

func (l *library) control(w http.ResponseWriter, r *http.Request) {
	if err := r.ParseForm(); err != nil {
		http.Error(w, "Invalid form", 400)
		return
	}
	l.Lock()
	defer l.Unlock()
	event := r.Form.Get("action")
	nativeOnly := false
	switch event {
	case "navigation":
		l.navigation = r.Form.Get("mode")
	case "behavior":
		l.previewMode = r.Form.Get("mode")
	case "page":
		if r.Form.Get("page") == "b" {
			l.book = "b"
		} else {
			l.book = "a"
		}
	case "disconnect":
		// The next subscription will get a new snapshot, not a replay.
	case "scenario":
		event = r.Form.Get("case")
		switch event {
		case "signal", "enable":
			l.pending = event == "signal"
		case "nested", "defaults", "delete":
		case "script", "selector", "inner", "missing-target", "multiline":
			nativeOnly = true
		default:
			http.Error(w, "Unknown scenario", 400)
			return
		}
	default:
		http.Error(w, "Unknown action", 400)
		return
	}
	if event != "navigation" && event != "behavior" {
		for events, native := range l.clients {
			if nativeOnly && !native {
				continue
			}
			select {
			case events <- event:
			default:
				// A stalled subscriber can reconnect to the current snapshot.
				delete(l.clients, events)
				close(events)
			}
		}
	}
	w.WriteHeader(http.StatusNoContent)
}

func patch(sse *datastar.ServerSentEventGenerator, event string) error {
	const target = `<text xmlns="https://hyperview.org/hyperview" id="status">Unexpected replacement</text>`
	switch event {
	case "signal":
		return sse.PatchSignals([]byte(`{"pending":true,"demo":{"title":"Paused"}}`))
	case "enable":
		return sse.PatchSignals([]byte(`{"pending":false,"demo":{"title":"Ready"}}`))
	case "nested":
		return sse.PatchSignals([]byte(`{"demo":{"nested":{"added":"Solaris"}}}`))
	case "defaults":
		return sse.PatchSignals([]byte(`{"demo":{"title":"Overwritten","defaulted":"Thursday"}}`), datastar.WithOnlyIfMissing(true))
	case "delete":
		return sse.PatchSignals([]byte(`{"demo":{"nested":{"added":null}}}`))
	case "script":
		return sse.PatchElements(`<script id="status">throw new Error("Unsupported")</script>`)
	case "selector":
		return sse.PatchElements(target, datastar.WithSelector("#status"))
	case "inner":
		return sse.PatchElements(target, datastar.WithModeInner())
	case "missing-target":
		return sse.PatchElements(`<text xmlns="https://hyperview.org/hyperview" id="missing">Missing</text>`)
	case "multiline":
		return sse.PatchElements(`<view xmlns="https://hyperview.org/hyperview" id="status">
<text>Chapter one</text>
<text>Chapter two</text>
</view>`)
	}
	return nil
}

func (l *library) stream(w http.ResponseWriter, r *http.Request) {
	events := make(chan string, 16)
	l.Lock()
	l.clients[events] = brackethttp.Native(r)
	l.connections++
	pending := l.pending
	l.Unlock()
	defer func() { l.Lock(); delete(l.clients, events); l.Unlock() }()
	w.Header().Add("Vary", "Accept")
	sse := datastar.NewSSE(w, r)
	if err := sse.MarshalAndPatchSignals(map[string]any{
		"pending": pending,
		"demo":    map[string]any{"title": map[bool]string{true: "Paused", false: "Ready"}[pending]},
	}); err != nil {
		return
	}
	heartbeat := time.NewTicker(15 * time.Second)
	defer heartbeat.Stop()
	event := "page"
	for {
		switch event {
		case "", "disconnect":
			return
		case "page":
			l.Lock()
			book := l.book
			l.Unlock()
			views := brackethttp.Views{HTML: webBook(book), HXML: nativeBook(book)}
			if err := sse.PatchElementTempl(views.Select(r)); err != nil {
				return
			}
		case "heartbeat":
			if _, err := fmt.Fprint(w, ": keepalive\n\n"); err != nil {
				return
			}
			if http.NewResponseController(w).Flush() != nil {
				return
			}
		default:
			if patch(sse, event) != nil {
				return
			}
		}
		select {
		case <-r.Context().Done():
			return
		case <-heartbeat.C:
			event = "heartbeat"
		case event = <-events:
		}
	}
}

func (l *library) preview(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 4096)
	var title string
	if strings.HasPrefix(r.Header.Get("Content-Type"), "application/json") {
		var data struct{ Draft struct{ Title string } }
		if datastar.ReadSignals(r, &data) != nil {
			http.Error(w, "Invalid signals", 400)
			return
		}
		title = data.Draft.Title
	} else {
		title = r.PostFormValue("title")
	}
	title = strings.TrimSpace(title)
	l.Lock()
	l.posts++
	mode, book := l.previewMode, l.book
	l.Unlock()
	w.Header().Add("Vary", "Accept")
	if !brackethttp.Native(r) {
		if r.Header.Get("Datastar-Request") == "true" {
			_ = datastar.NewSSE(w, r).PatchElementTempl(webPreview(title))
		} else {
			_ = web(book, title).Render(r.Context(), w)
		}
		return
	}
	w.Header().Set("Content-Type", brackethttp.Fragment+"; charset=utf-8")
	switch mode {
	case "wrong-type":
		w.Header().Set("Content-Type", "text/plain")
	case "mismatch":
		_, _ = fmt.Fprint(w, `<form xmlns="https://hyperview.org/hyperview" id="wrong"></form>`)
		return
	case "drop":
		panic(http.ErrAbortHandler)
	case "timeout":
		select {
		case <-r.Context().Done():
		case <-time.After(45 * time.Second):
		}
		return
	}
	_ = nativeForm(title).Render(r.Context(), w)
}

func main() {
	l := &library{book: "a", clients: make(map[chan string]bool)}
	mux := http.NewServeMux()
	mux.HandleFunc("GET /books/a", func(w http.ResponseWriter, r *http.Request) {
		l.Lock()
		book := l.book
		l.Unlock()
		brackethttp.Views{HTML: web(book, ""), HXML: native(book)}.Respond(w, r, false)
	})
	mux.HandleFunc("GET /events/b", func(w http.ResponseWriter, r *http.Request) {
		l.Lock()
		l.visits++
		mode := l.navigation
		l.Unlock()
		w.Header().Set("Content-Type", brackethttp.Document+"; charset=utf-8")
		switch mode {
		case "wrong-type":
			w.Header().Set("Content-Type", "text/plain")
		case "missing-body":
			_, _ = fmt.Fprint(w, `<doc xmlns="https://hyperview.org/hyperview"><screen id="event"/></doc>`)
			return
		}
		_ = event().Render(r.Context(), w)
	})
	mux.HandleFunc("GET /live", l.stream)
	mux.HandleFunc("POST /control", l.control)
	mux.HandleFunc("POST /books/preview", l.preview)
	mux.HandleFunc("GET /status", func(w http.ResponseWriter, r *http.Request) {
		l.Lock()
		defer l.Unlock()
		fmt.Fprintf(w, "posts=%d visits=%d clients=%d connections=%d book=%s navigation=%s preview=%s\n", l.posts, l.visits, len(l.clients), l.connections, l.book, l.navigation, l.previewMode)
	})
	for _, file := range []string{"ui/datastar.js", "site/shared/site.css", "site/bracket.css", "assets/bracket.svg"} {
		mux.HandleFunc("GET /"+file, func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, file) })
	}
	log.Fatal(http.ListenAndServe(":8791", http.NewCrossOriginProtection().Handler(mux)))
}
