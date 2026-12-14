package main

import (
	"cmp"
	"fmt"
	"io"
	"log"
	"net/http"
	"net/url"
	"slices"
	"strconv"
	"strings"
	"sync"
	"time"
	"unicode"
	"unicode/utf8"

	"github.com/peterszarvas94/bracket/brackethttp"
	"github.com/peterszarvas94/bracket/ui"
	"github.com/starfederation/datastar-go/datastar"
)

type expense struct {
	name, wallet, date, paidAt string
	amount, paid               int
}

type ledger struct {
	mu      sync.Mutex
	entries []expense
	changed chan struct{}
}

// Called with the ledger locked. Each stream reads a fresh snapshot on wakeup.
func (l *ledger) notify() {
	close(l.changed)
	l.changed = make(chan struct{})
}

func money(amount int) string {
	if amount < 0 {
		return "−" + money(-amount)
	}
	s := strconv.Itoa(amount)
	for i := len(s) - 3; i > 0; i -= 3 {
		s = s[:i] + " " + s[i:]
	}
	return s + " Ft"
}

func (e expense) item(id int) ui.Item {
	row := ui.Item{
		ID: fmt.Sprintf("entry-%d", id), Ref: fmt.Sprintf("#EXP-26-%d", id),
		Title: e.name, Detail: e.wallet, Date: e.date, PaidAt: e.paidAt, Value: money(e.amount),
		Status: "Unpaid", Tone: "pending",
	}
	if e.paid == e.amount {
		row.Status, row.Tone = "Paid", "paid"
	} else {
		if e.paid > 0 {
			row.Status, row.Tone, row.Progress = "Partly paid", "partial", money(e.paid)
		}
		row.Actions = []ui.Action{{
			Label: "Record payment", Href: fmt.Sprintf("/expenses/%d/pay", id),
			Confirm: &ui.Alert{Title: "Record payment?", Message: row.Title + " · " + money(e.amount-e.paid), Cancel: "Cancel"},
		}}
	}
	return row
}

var wallets = []string{"Band account", "Cash box", "Tour card"}

func form(name, amount, wallet, message string) ui.Form {
	return ui.Form{
		ID: "add", Error: message,
		Fields: []ui.Field{
			{Name: "name", Label: "Title", Value: name},
			{Name: "amount", Label: "Amount (Ft)", Value: amount, Numeric: true},
			{Name: "wallet", Label: "Wallet", Value: wallet, Options: wallets},
		},
		Submit: ui.Action{Label: "Add expense", Href: "/expenses"},
	}
}

// Snapshot and subscribe under the same lock so updates can't fall in between.
func (l *ledger) screen(page ui.Page, query url.Values) (ui.Screen, <-chan struct{}) {
	l.mu.Lock()
	entries, changed := slices.Clone(l.entries), l.changed
	l.mu.Unlock()
	view, order := query.Get("view"), query.Get("sort")
	if view != "paid" && view != "unpaid" {
		view = "all"
	}
	if order != "high" && order != "low" {
		order = "new"
	}
	params := func(v, s string) string { return "?view=" + v + "&sort=" + s }
	screen := ui.Screen{
		Title: page.Label, Band: "Silver Pines", Current: page,
		Pages: pages, Form: form("", "", wallets[0], ""),
		List: ui.List{ID: "entries", Label: "Expenses", Empty: "No expenses yet."},
	}
	switch page.ID {
	case "dashboard", "wallets":
		overview(&screen, entries)
		screen.Stream = "/live?page=" + page.ID
		return screen, changed
	case "expenses":
		screen.Stream = "/live" + params(view, order)
	case "events":
		if view == "unpaid" {
			screen.Current.Rows = unpaidEvents
			screen.Title = "Unpaid events"
		}
		return screen, changed
	default:
		return screen, changed
	}
	for _, tab := range []struct{ key, label string }{
		{"all", "All expenses"}, {"unpaid", "Outstanding"}, {"paid", "Paid"},
	} {
		screen.Filters = append(screen.Filters, ui.Link{Label: tab.label, Href: page.Path() + params(tab.key, order), Selected: view == tab.key})
	}
	for _, choice := range []struct{ key, label string }{
		{"new", "Newest first"}, {"high", "Highest amount first"}, {"low", "Lowest amount first"},
	} {
		screen.Sort = append(screen.Sort, ui.Link{Label: choice.label, Href: page.Path() + params(view, choice.key), Selected: order == choice.key})
	}
	ids := make([]int, 0, len(entries))
	var due, paid int
	for i, e := range slices.Backward(entries) {
		if view == "all" || (view == "paid") == (e.paid == e.amount) {
			ids = append(ids, i)
			paid += e.paid
			due += e.amount - e.paid
		}
	}
	if order != "new" {
		slices.SortStableFunc(ids, func(i, j int) int {
			if order == "high" {
				i, j = j, i
			}
			return cmp.Compare(entries[i].amount, entries[j].amount)
		})
	}
	for _, i := range ids {
		screen.List.Items = append(screen.List.Items, entries[i].item(i+1))
	}
	screen.Summary = ui.List{ID: "summary", Label: "Summary", Items: []ui.Item{
		{Title: "Total expenses", Value: money(paid + due), Tone: "total"},
		{Title: "Paid", Value: money(paid), Tone: "paid"},
		{Title: "Outstanding", Value: money(due), Tone: "pending"},
	}}
	if view == "unpaid" {
		screen.List.Empty = "All caught up."
	}
	return screen, changed
}

// Only shared regions travel on this stream. Edits stay local to each form.
func (l *ledger) live(w http.ResponseWriter, r *http.Request) {
	query := r.URL.Query()
	id := query.Get("page")
	if id != "wallets" && id != "dashboard" {
		id = "expenses"
	}
	w.Header().Set("Vary", "Accept")
	sse := datastar.NewSSE(w, r)
	heartbeat := time.NewTicker(15 * time.Second)
	defer heartbeat.Stop()
	var changed <-chan struct{}
	for {
		if changed == nil {
			var screen ui.Screen
			screen, changed = l.screen(ui.Page{ID: id}, query)
			if len(screen.Balances) > 0 {
				views := brackethttp.Views{HTML: ui.WebBalances(screen.Balances), HXML: ui.NativeBalances(screen.Balances)}
				if sse.PatchElementTempl(views.Select(r)) != nil {
					return
				}
				continue
			}
			summary := brackethttp.Views{HTML: ui.WebSummary(screen.Summary, "summary"), HXML: ui.NativeSummary(screen.Summary)}
			if sse.MarshalAndPatchSignals(map[string]int{"count": len(screen.List.Items)}) != nil ||
				sse.PatchElementTempl(screen.List.Views().Select(r)) != nil ||
				sse.PatchElementTempl(summary.Select(r)) != nil {
				return
			}
			if !brackethttp.Native(r) && sse.PatchElementTempl(ui.WebSummary(screen.Summary, "dialog-summary")) != nil {
				return
			}
		}
		select {
		case <-r.Context().Done():
			return
		case <-changed:
			changed = nil
		case <-heartbeat.C:
			if _, err := io.WriteString(w, ": keepalive\n\n"); err != nil {
				return
			}
			if http.NewResponseController(w).Flush() != nil {
				return
			}
		}
	}
}

func (l *ledger) submit(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 4096)
	var name, raw, wallet string
	if strings.HasPrefix(r.Header.Get("Content-Type"), "application/json") {
		var signals struct {
			Draft struct{ Name, Amount, Wallet string }
		}
		if err := datastar.ReadSignals(r, &signals); err != nil {
			http.Error(w, "Invalid signals", 400)
			return
		}
		name, raw, wallet = signals.Draft.Name, signals.Draft.Amount, signals.Draft.Wallet
	} else {
		name, raw, wallet = r.PostFormValue("name"), r.PostFormValue("amount"), r.PostFormValue("wallet")
	}
	amount, err := strconv.Atoi(raw)
	var message, invalid string
	switch trimmed := strings.TrimSpace(name); {
	case trimmed == "" || utf8.RuneCountInString(trimmed) > 48 || strings.IndexFunc(trimmed, unicode.IsControl) >= 0 || xmlText(trimmed) != trimmed:
		message = "Use a title of 1–48 characters."
		invalid = "name"
	case err != nil || amount < 1 || amount > 9999999:
		message = "Enter a whole amount from 1 to 9 999 999 Ft."
		invalid = "amount"
	case !slices.Contains(wallets, wallet):
		message = "Choose a wallet."
		invalid = "wallet"
	default:
		l.mu.Lock()
		l.entries = append(l.entries, expense{name: trimmed, wallet: wallet, amount: amount, date: time.Now().Format("2 Jan 2006")})
		l.notify()
		l.mu.Unlock()
		name, raw, wallet = "", "", wallets[0]
	}
	// Only the submitting client gets the new form or validation message.
	// Invalid form data must still produce an XML 1.0 document on re-render.
	if message != "" {
		name, raw = xmlText(name), xmlText(raw)
		if !slices.Contains(wallets, wallet) {
			wallet = wallets[0]
		}
	}
	result := form(name, raw, wallet, message)
	result.Saved = message == ""
	result.Invalid = invalid
	switch {
	case brackethttp.Native(r):
		result.Views().Respond(w, r, true)
	case r.Header.Get("Datastar-Request") == "true":
		sse := datastar.NewSSE(w, r)
		_ = sse.PatchElementTempl(ui.WebForm(result), datastar.WithModeReplace())
	case message != "":
		screen, _ := l.screen(ui.Page{ID: "expenses", Label: "Expenses"}, nil)
		screen.Form = result
		screen.Views().Respond(w, r, false)
	default:
		http.Redirect(w, r, "/expenses", http.StatusSeeOther)
	}
}

func xmlText(value string) string {
	return strings.Map(func(r rune) rune {
		if r < 0x20 && r != '\t' && r != '\n' && r != '\r' || r == 0xfffe || r == 0xffff {
			return unicode.ReplacementChar
		}
		return r
	}, value)
}

func (l *ledger) pay(w http.ResponseWriter, r *http.Request) {
	id, err := strconv.Atoi(r.PathValue("id"))
	l.mu.Lock()
	if err != nil || id < 1 || id > len(l.entries) {
		l.mu.Unlock()
		http.NotFound(w, r)
		return
	}
	// A stale button or concurrent request can't pay twice.
	e := &l.entries[id-1]
	if e.paid < e.amount {
		e.paid, e.paidAt = e.amount, time.Now().Format("2 Jan 2006")
		l.notify()
	}
	row := e.item(id)
	l.mu.Unlock()
	if brackethttp.Native(r) {
		brackethttp.Views{HXML: ui.NativeItem(row)}.Respond(w, r, true)
	} else if r.Header.Get("Datastar-Request") == "true" {
		// The live stream refreshes the filtered table; dismiss the confirmation immediately.
		_ = datastar.NewSSE(w, r).RemoveElementByID("confirm-" + row.ID)
	} else {
		http.Redirect(w, r, "/expenses", http.StatusSeeOther)
	}
}

func main() {
	l := &ledger{changed: make(chan struct{}), entries: []expense{
		{"Poster printing", "Cash box", "24 Nov 2026", "24 Nov 2026", 13500, 13500},
		{"Drum heads", "Band account", "26 Nov 2026", "27 Nov 2026", 26800, 26800},
		{"Merch stand", "Cash box", "30 Nov 2026", "", 19500, 0},
		{"Fuel to Pécs", "Tour card", "2 Dec 2026", "2 Dec 2026", 32600, 32600},
		{"Rehearsal studio", "Band account", "4 Dec 2026", "5 Dec 2026", 24000, 24000},
		{"Van hire", "Tour card", "8 Dec 2026", "", 96000, 48000},
		{"Guitar strings", "Cash box", "10 Dec 2026", "10 Dec 2026", 8900, 8900},
		{"Sound engineer", "Band account", "12 Dec 2026", "", 65000, 0},
	}}
	mux := http.NewServeMux()
	for _, page := range pages {
		path := page.Path()
		if path == "/" {
			path = "/{$}"
		}
		mux.HandleFunc("GET "+path, func(w http.ResponseWriter, r *http.Request) {
			screen, _ := l.screen(page, r.URL.Query())
			w.Header().Set("Cache-Control", "no-store")
			screen.Views().Respond(w, r, false)
		})
	}
	mux.HandleFunc("GET /live", l.live)
	mux.HandleFunc("GET /datastar.js", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/datastar.js") })
	mux.HandleFunc("POST /expenses", l.submit)
	mux.HandleFunc("POST /expenses/{id}/pay", l.pay)
	mux.HandleFunc("GET /client.js", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/client.js") })
	mux.HandleFunc("GET /commands.js", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/commands.js") })
	mux.HandleFunc("GET /style.css", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/style.css") })
	mux.HandleFunc("GET /icons.svg", func(w http.ResponseWriter, r *http.Request) {
		http.ServeFile(w, r, "ui/icons.svg")
	})
	mux.HandleFunc("GET /inter.ttf", func(w http.ResponseWriter, r *http.Request) {
		http.ServeFile(w, r, "ui/inter.ttf")
	})
	log.Print("Listening on :8787")
	log.Fatal(http.ListenAndServe(":8787", http.NewCrossOriginProtection().Handler(mux)))
}
