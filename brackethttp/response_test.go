package brackethttp_test

import (
	"net/http"
	"testing"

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
