package main

import (
	"archive/tar"
	"compress/gzip"
	"flag"
	"io"
	"log"
	"net/http"
	"os"
	"path"
	"strings"
	"time"

	"github.com/peterszarvas94/bracket/site/internal/inputs"
	"github.com/peterszarvas94/bracket/starter"
)

// Development reads the checkout. Embedded builds replace both roots.
var (
	public                     = os.DirFS(".")
	starterRoot                = os.DirFS(".")
	sourcePrefix, sourceSuffix string
	pages                      http.Handler
	basePath                   string
)

func main() {
	addr := flag.String("addr", ":8788", "HTTP listen address")
	flag.Parse()
	basePath = strings.TrimRight(basePath, "/")
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusNoContent) })
	mux.HandleFunc("GET /new/{name}", downloadStarter)
	for old, current := range map[string]string{
		"/reference/extensions": "/plugins/custom-plugins",
		"/reference/datastar":   "/plugins/datastar",
		"/docs/live-updates":    "/plugins/live-updates",
		"/examples/live-books":  "/plugins/live-books",
	} {
		redirect := func(w http.ResponseWriter, r *http.Request) {
			target := basePath + current
			if r.URL.RawQuery != "" {
				target += "?" + r.URL.RawQuery
			}
			http.Redirect(w, r, target, http.StatusMovedPermanently)
		}
		mux.HandleFunc("GET "+old, redirect)
		mux.HandleFunc("GET "+old+"/{$}", redirect)
	}
	for _, name := range inputs.Assets {
		mux.HandleFunc("GET /"+name, func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Cache-Control", "no-cache")
			if !serveFile(w, r, name) {
				http.NotFound(w, r)
			}
		})
	}
	for _, name := range inputs.Sources {
		mux.HandleFunc("GET /source/"+name, func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Content-Type", "text/plain; charset=utf-8")
			w.Header().Set("X-Content-Type-Options", "nosniff")
			w.Header().Set("Cache-Control", "no-cache")
			if !serveFile(w, r, sourcePrefix+name+sourceSuffix) {
				http.NotFound(w, r)
			}
		})
	}
	if pages != nil {
		mux.Handle("GET /", pages)
	}
	// Accept the public path in previews and the stripped path from Traefik.
	handler := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if basePath == "/bracket" && r.Host == "bracket.peterszarvas.hu" {
			http.Redirect(w, r, "https://hypernova.studio"+basePath+r.URL.RequestURI(), http.StatusPermanentRedirect)
			return
		}
		if basePath != "" && (r.URL.Path == basePath || strings.HasPrefix(r.URL.Path, basePath+"/")) {
			r.URL.Path = "/" + strings.TrimPrefix(strings.TrimPrefix(r.URL.Path, basePath), "/")
			r.URL.RawPath = ""
		}
		mux.ServeHTTP(w, r)
	})
	server := http.Server{Addr: *addr, Handler: handler, ReadHeaderTimeout: 5 * time.Second}
	log.Printf("Listening on %s", *addr)
	log.Fatal(server.ListenAndServe())
}

func serveFile(w http.ResponseWriter, r *http.Request, name string) bool {
	file, err := public.Open(name)
	if err != nil {
		return false
	}
	defer file.Close()
	content, ok := file.(io.ReadSeeker)
	if !ok {
		return false
	}
	if strings.HasPrefix(name, "_astro/") {
		w.Header().Set("Cache-Control", "public, max-age=31536000, immutable")
	}
	switch path.Ext(name) {
	case ".pf_fragment", ".pf_index", ".pf_meta", ".pagefind":
		w.Header().Set("Content-Type", "application/octet-stream")
	case ".wasm":
		w.Header().Set("Content-Type", "application/wasm")
	case ".webp":
		w.Header().Set("Content-Type", "image/webp")
	case ".mp4":
		w.Header().Set("Content-Type", "video/mp4")
	}
	http.ServeContent(w, r, name, time.Time{}, content)
	return true
}

func downloadStarter(w http.ResponseWriter, r *http.Request) {
	name := r.PathValue("name")
	files, err := starter.Files(starterRoot, name)
	if err == starter.ErrName {
		http.Error(w, err.Error(), http.StatusBadRequest)
		return
	}
	if err != nil {
		log.Print(err)
		http.Error(w, "Starter unavailable", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Content-Type", "application/gzip")
	w.Header().Set("Content-Disposition", `attachment; filename="`+name+`.tar.gz"`)
	gz := gzip.NewWriter(w)
	defer gz.Close()
	archive := tar.NewWriter(gz)
	defer archive.Close()
	for _, file := range files {
		header := &tar.Header{Name: file.Path, Mode: int64(file.Mode), Size: int64(len(file.Data))}
		if err := archive.WriteHeader(header); err != nil {
			log.Print(err)
			return
		}
		if _, err := archive.Write(file.Data); err != nil {
			log.Print(err)
			return
		}
	}
}
