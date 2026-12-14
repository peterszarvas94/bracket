package main

import (
	"cmp"
	"fmt"
	"html/template"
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

	"hypermedia-demo/ui"
)

const (
	hxml     = "application/vnd.hyperview+xml"
	fragment = "application/vnd.hyperview_fragment+xml"
)

type expense struct {
	name, source, category string
	amount                 int
	paid                   bool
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
	s := strconv.Itoa(amount)
	for i := len(s) - 3; i > 0; i -= 3 {
		s = s[:i] + " " + s[i:]
	}
	return s + " Ft"
}

func (e expense) item(id int) ui.Item {
	row := ui.Item{
		ID: fmt.Sprintf("entry-%d", id), Title: e.name, Detail: e.category + " · " + e.source, Value: money(e.amount), Icon: e.category,
	}
	if e.paid {
		row.Status = "Paid"
	} else {
		row.Actions = []ui.Action{{
			Label: "Pay", Href: fmt.Sprintf("/expenses/%d/pay", id),
			Confirm: &ui.Alert{Title: "Mark as paid?", Message: row.Title + " · " + row.Value, Cancel: "Cancel"},
		}}
	}
	return row
}

var categories = []string{"Other", "Equipment", "Food", "Lodging", "Studio", "Travel"}

func form(name, amount, category, message string) ui.Form {
	return ui.Form{
		ID: "add", Error: message,
		Fields: []ui.Field{
			{Name: "name", Label: "Description", Value: name},
			{Name: "amount", Label: "Amount (Ft)", Value: amount, Numeric: true},
			{Name: "category", Label: "Category", Value: category, Options: categories},
		},
		Submit: ui.Action{Label: "Add expense", Href: "/expenses"},
	}
}

// Snapshot and subscribe under the same lock so updates can't fall in between.
func (l *ledger) screen(query url.Values) (ui.Screen, <-chan struct{}) {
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
		Title: "Tour fund", Stream: "/live" + params(view, order),
		Form: form("", "", categories[0], ""),
		List: ui.List{ID: "entries", Label: "Expenses", Empty: "No expenses yet."},
	}
	for _, tab := range []struct{ key, label, icon string }{
		{"all", "All", "list"}, {"unpaid", "Unpaid", "clock"}, {"paid", "Paid", "check"},
	} {
		screen.Tabs = append(screen.Tabs, ui.Link{Label: tab.label, Icon: tab.icon, Href: "/" + params(tab.key, order), Selected: view == tab.key})
	}
	for _, choice := range []struct{ key, label string }{
		{"new", "Newest first"}, {"high", "Highest amount first"}, {"low", "Lowest amount first"},
	} {
		screen.Menu = append(screen.Menu, ui.Link{Label: choice.label, Href: "/" + params(view, choice.key), Selected: order == choice.key})
	}
	ids := make([]int, 0, len(entries))
	totals := make(map[string]int)
	var due, paid int
	for i, e := range slices.Backward(entries) {
		totals[e.category] += e.amount
		if e.paid {
			paid += e.amount
		} else {
			due += e.amount
		}
		if view == "all" || (view == "paid" && e.paid) || (view == "unpaid" && !e.paid) {
			ids = append(ids, i)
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
	screen.Summary = ui.List{ID: "summary", Label: "Spending by category"}
	screen.Breakdown = ui.Destination{ID: "breakdown", Label: screen.Summary.Label, Icon: "chart"}
	screen.Create = ui.Destination{ID: "create", Label: screen.Form.Submit.Label, Icon: "add"}
	for _, category := range categories {
		if total := totals[category]; total > 0 {
			screen.Summary.Items = append(screen.Summary.Items, ui.Item{
				ID: "category-" + category, Title: category, Value: money(total), Icon: category,
				Percent: (100*total + (due+paid)/2) / (due + paid),
			})
		}
	}
	screen.Summary.Items = append(screen.Summary.Items, ui.Item{ID: "grand-total", Title: "Total", Value: money(due + paid)})
	screen.Metric = ui.Metric{ID: "total", Label: "Left to pay", Value: money(due)}
	switch view {
	case "paid":
		screen.Metric = ui.Metric{ID: "total", Label: "Total paid", Value: money(paid)}
		screen.List.Label, screen.List.Empty = "Paid expenses", "No payments yet."
	case "unpaid":
		screen.List.Label, screen.List.Empty = "Unpaid expenses", "All caught up."
	}
	return screen, changed
}

func renderer(r *http.Request) *template.Template {
	accept := r.Header.Get("Accept")
	if strings.Contains(accept, hxml) || strings.Contains(accept, fragment) {
		return ui.HXML
	}
	return ui.HTML
}

func respond(w http.ResponseWriter, r *http.Request, part string, data any) {
	t := renderer(r)
	body, err := ui.Render(t, part, data)
	if err != nil {
		http.Error(w, err.Error(), 500)
		return
	}
	contentType := "text/html"
	if t == ui.HXML {
		contentType = fragment
		if part == "screen" {
			contentType = hxml
		}
	}
	w.Header().Set("Vary", "Accept")
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", contentType+"; charset=utf-8")
	io.WriteString(w, body)
}

// Only shared regions travel on this stream. Edits stay local to each form.
func (l *ledger) live(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Vary", "Accept")
	w.Header().Set("Content-Type", "text/event-stream")
	w.Header().Set("Cache-Control", "no-store")
	rc := http.NewResponseController(w)
	patch := func(part string, data any) bool {
		body, err := ui.Render(renderer(r), part, data)
		if err != nil {
			return false
		}
		_, err = fmt.Fprintf(w, "data: %s\n\n", strings.ReplaceAll(body, "\n", "\ndata: "))
		return err == nil
	}
	heartbeat := time.NewTicker(15 * time.Second)
	defer heartbeat.Stop()
	var changed <-chan struct{}
	for {
		if changed == nil {
			var screen ui.Screen
			screen, changed = l.screen(r.URL.Query())
			if !patch("metric", screen.Metric) || !patch("list", screen.List) {
				return
			}
			if !patch("summary", screen.Summary) {
				return
			}
		}
		if rc.Flush() != nil {
			return
		}
		select {
		case <-r.Context().Done():
			return
		case <-changed:
			changed = nil
		case <-heartbeat.C:
			io.WriteString(w, ": keepalive\n\n")
		}
	}
}

func wantsFragment(r *http.Request) bool {
	return renderer(r) == ui.HXML || r.Header.Get("X-Fragment") == "true"
}

func (l *ledger) submit(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 4096)
	name, raw := r.PostFormValue("name"), r.PostFormValue("amount")
	category := r.PostFormValue("category")
	if category == "" {
		category = categories[0]
	}
	amount, err := strconv.Atoi(raw)
	var message string
	switch trimmed := strings.TrimSpace(name); {
	case trimmed == "" || utf8.RuneCountInString(trimmed) > 48 || strings.IndexFunc(trimmed, unicode.IsControl) >= 0:
		message = "Use a description of 1–48 characters."
	case err != nil || amount < 1 || amount > 9999999:
		message = "Enter a whole amount from 1 to 9 999 999 Ft."
	case !slices.Contains(categories, category):
		message = "Choose a category."
		category = categories[0]
	default:
		source := "Web"
		if renderer(r) == ui.HXML {
			source = "Android"
		}
		l.mu.Lock()
		l.entries = append(l.entries, expense{name: trimmed, source: source, amount: amount, category: category})
		l.notify()
		l.mu.Unlock()
		name, raw, category = "", "", categories[0]
	}
	// Only the submitting client gets the new form or validation message.
	result := form(name, raw, category, message)
	result.Saved = message == ""
	switch {
	case wantsFragment(r):
		respond(w, r, "form", result)
	case message != "":
		screen, _ := l.screen(nil)
		screen.Form = result
		respond(w, r, "screen", screen)
	default:
		http.Redirect(w, r, "/", http.StatusSeeOther)
	}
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
	if !e.paid {
		e.paid = true
		l.notify()
	}
	row := e.item(id)
	l.mu.Unlock()
	if wantsFragment(r) {
		respond(w, r, "item", row)
	} else {
		http.Redirect(w, r, "/", http.StatusSeeOther)
	}
}

func main() {
	l := &ledger{changed: make(chan struct{}), entries: []expense{
		{name: "Van rental", source: "Demo", category: "Travel", amount: 42000, paid: true},
		{name: "Rehearsal room", source: "Demo", category: "Studio", amount: 18000},
		{name: "Guitar strings", source: "Demo", category: "Equipment", amount: 4800, paid: true},
		{name: "Dinner after soundcheck", source: "Demo", category: "Food", amount: 12500},
	}}
	mux := http.NewServeMux()
	mux.HandleFunc("GET /{$}", func(w http.ResponseWriter, r *http.Request) {
		screen, _ := l.screen(r.URL.Query())
		respond(w, r, "screen", screen)
	})
	mux.HandleFunc("GET /live", l.live)
	mux.HandleFunc("POST /expenses", l.submit)
	mux.HandleFunc("POST /expenses/{id}/pay", l.pay)
	mux.HandleFunc("GET /client.js", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/client.js") })
	mux.HandleFunc("GET /commands.js", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/commands.js") })
	mux.HandleFunc("GET /style.css", func(w http.ResponseWriter, r *http.Request) { http.ServeFile(w, r, "ui/style.css") })
	log.Print("Listening on :8787")
	log.Fatal(http.ListenAndServe(":8787", http.NewCrossOriginProtection().Handler(mux)))
}
