//go:build embedded

package main

import (
	"embed"
	"io/fs"
	"net/http"
	"path"
	"strings"
)

//go:embed all:webdist all:starterdist
var output embed.FS

func init() {
	public, _ = fs.Sub(output, "webdist")
	starterRoot, _ = fs.Sub(output, "starterdist")
	sourcePrefix, sourceSuffix = "source/", ".txt"
	pages = http.HandlerFunc(serveDocs)
}

func serveDocs(w http.ResponseWriter, r *http.Request) {
	name := strings.TrimPrefix(r.URL.Path, "/")
	w.Header().Set("Cache-Control", "no-cache")
	// Only the explicitly registered source URLs can serve staged examples.
	if !strings.HasPrefix(name, "source/") && !strings.Contains(name, "..") {
		if name != "" && !strings.HasSuffix(name, "/") && serveFile(w, r, name) {
			return
		}
		if serveFile(w, r, path.Join(name, "index.html")) {
			return
		}
	}
	body, err := fs.ReadFile(public, "404.html")
	if err != nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.WriteHeader(http.StatusNotFound)
	w.Write(body)
}
