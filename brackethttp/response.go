// Package brackethttp negotiates HTML and Hyperview representations for templ.
package brackethttp

import (
	"bytes"
	"mime"
	"net/http"
	"strconv"
	"strings"

	"github.com/a-h/templ"
)

const (
	Document = "application/vnd.hyperview+xml"
	Fragment = "application/vnd.hyperview_fragment+xml"
)

// Platform returns the requested Bracket-Platform hint ("ios" or "android").
// It returns an empty string when the hint is missing, unknown, or conflicting.
// Responses with platform-specific HXML outside Views.Respond should vary their
// cache key on Bracket-Platform.
func Platform(r *http.Request) string {
	var platform string
	for _, line := range r.Header.Values("Bracket-Platform") {
		for _, value := range strings.Split(line, ",") {
			value = strings.ToLower(strings.TrimSpace(value))
			if value != "ios" && value != "android" {
				return ""
			}
			if platform != "" && platform != value {
				return ""
			}
			platform = value
		}
	}
	return platform
}

// Native requires an explicit HXML preference. Browsers and wildcard requests
// default to HTML. text/event-stream describes the envelope, not the payload.
func Native(r *http.Request) bool {
	var html, xml float64
	for _, line := range r.Header.Values("Accept") {
		for _, part := range strings.Split(line, ",") {
			kind, params, err := mime.ParseMediaType(strings.TrimSpace(part))
			if err != nil {
				continue
			}
			q := 1.0
			if value, ok := params["q"]; ok {
				q, err = strconv.ParseFloat(value, 64)
				if err != nil || !(q > 0 && q <= 1) {
					continue
				}
			}
			switch kind {
			case Document, Fragment:
				xml = max(xml, q)
			case "text/html":
				html = max(html, q)
			}
		}
	}
	return xml > 0 && xml >= html
}

// Views holds lazy components; only the selected component runs.
type Views struct{ HTML, HXML templ.Component }

func (v Views) Select(r *http.Request) templ.Component {
	return v.selectView(Native(r))
}

func (v Views) selectView(native bool) templ.Component {
	if native {
		return v.HXML
	}
	return v.HTML
}

// Respond buffers the selected view so rendering failures don't leave a
// partially written document. A missing representation returns 406.
func (v Views) Respond(w http.ResponseWriter, r *http.Request, fragment bool) {
	w.Header().Add("Vary", "Accept")
	native := Native(r)
	if native {
		w.Header().Add("Vary", "Bracket-Platform")
	}
	component := v.selectView(native)
	if component == nil {
		http.Error(w, "Representation unavailable", http.StatusNotAcceptable)
		return
	}
	var body bytes.Buffer
	if err := component.Render(r.Context(), &body); err != nil {
		http.Error(w, "Rendering failed", http.StatusInternalServerError)
		return
	}
	kind := "text/html"
	if native {
		kind = Document
		if fragment {
			kind = Fragment
		}
	}
	w.Header().Set("Content-Type", kind+"; charset=utf-8")
	w.Write(body.Bytes())
}
