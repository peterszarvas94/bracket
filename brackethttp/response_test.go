package brackethttp_test

import (
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"testing"

	"github.com/a-h/templ"
	"github.com/peterszarvas94/bracket/brackethttp"
)

func TestNative(t *testing.T) {
	for _, tc := range []struct {
		accept string
		native bool
	}{
		{"", false},
		{"text/html, application/xhtml+xml, */*;q=0.8", false},
		{"text/event-stream, text/html, application/json", false},
		{"text/event-stream, " + brackethttp.Document, true},
		{brackethttp.Fragment + "; charset=utf-8", true},
		{brackethttp.Document + ";q=0", false},
		{"text/html;q=0.9, " + brackethttp.Document + ";q=0.3", false},
		{"text/html;q=0.4, " + brackethttp.Fragment + ";q=0.6", true},
		{brackethttp.Document + "-other", false},
	} {
		r, err := http.NewRequest(http.MethodGet, "/", nil)
		if err != nil {
			t.Fatal(err)
		}
		r.Header.Set("Accept", tc.accept)
		if got := brackethttp.Native(r); got != tc.native {
			t.Errorf("Accept %q: native = %t, want %t", tc.accept, got, tc.native)
		}
	}
}

func TestPlatform(t *testing.T) {
	for _, tc := range []struct {
		values []string
		want   string
	}{
		{nil, ""},
		{[]string{"ios"}, "ios"},
		{[]string{" Android "}, "android"},
		{[]string{"ios", "ios"}, "ios"},
		{[]string{"ios, android"}, ""},
		{[]string{"ios", "android"}, ""},
		{[]string{"windows"}, ""},
		{[]string{"ios, unknown"}, ""},
	} {
		r, err := http.NewRequest(http.MethodGet, "/", nil)
		if err != nil {
			t.Fatal(err)
		}
		for _, value := range tc.values {
			r.Header.Add("Bracket-Platform", value)
		}
		if got := brackethttp.Platform(r); got != tc.want {
			t.Errorf("Bracket-Platform %q: platform = %q, want %q", tc.values, got, tc.want)
		}
	}
}

func TestPlatformDoesNotReplaceNegotiation(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Add("Vary", "Accept-Language")
		views := brackethttp.Views{HTML: templ.Raw("<p>Web</p>"), HXML: templ.Raw("<text>" + brackethttp.Platform(r) + "</text>")}
		views.Respond(w, r, false)
	}))
	defer server.Close()
	for accept, want := range map[string]string{
		"*/*":                "<p>Web</p>",
		brackethttp.Document: "<text>ios</text>",
	} {
		request, err := http.NewRequest(http.MethodGet, server.URL, nil)
		if err != nil {
			t.Fatal(err)
		}
		request.Header.Set("Accept", accept)
		request.Header.Set("Bracket-Platform", "ios")
		res, err := server.Client().Do(request)
		if err != nil {
			t.Fatal(err)
		}
		body, err := io.ReadAll(res.Body)
		res.Body.Close()
		if err != nil || string(body) != want {
			t.Fatalf("Accept %q: body = %q, err = %v, want %q", accept, body, err, want)
		}
		vary := res.Header.Values("Vary")
		if !slices.Contains(vary, "Accept") || !slices.Contains(vary, "Accept-Language") ||
			(accept == brackethttp.Document && !slices.Contains(vary, "Bracket-Platform")) {
			t.Errorf("Accept %q: Vary = %q", accept, vary)
		}
	}
}
