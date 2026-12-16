// Serve the catalog directly from the checkout so edits show up on the next visit.
package main

import (
	"fmt"
	"html"
	"io"
	"log"
	"mime"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"

	"github.com/peterszarvas94/bracket/brackethttp"
)

func main() {
	mux := http.NewServeMux()
	var uploads sync.Mutex
	lastUploadedName := ""
	for _, name := range []string{"", "layouts", "inputs", "rich-text", "pickers", "presentations", "scrolling", "sign-in",
		"data-views", "navigation", "feedback", "media", "selection", "interactions"} {
		path := "/" + name
		if name == "" {
			path, name = "/{$}", "index"
		}
		mux.HandleFunc("GET "+path, func(w http.ResponseWriter, r *http.Request) {
			data, err := os.ReadFile("examples/catalog/" + name + ".hxml")
			if err != nil {
				http.NotFound(w, r)
				return
			}
			if name == "selection" {
				uploads.Lock()
				uploaded := lastUploadedName
				uploads.Unlock()
				if uploaded != "" {
					data = []byte(strings.Replace(string(data), `<text id="uploaded"/>`,
						`<text id="uploaded">`+html.EscapeString(uploaded)+`</text>`, 1))
				}
			}
			log.Print(brackethttp.Platform(r), " ", r.URL.Path)
			w.Header().Set("Content-Type", brackethttp.Document+"; charset=utf-8")
			w.Header().Set("Cache-Control", "no-store")
			w.Write(data)
		})
	}
	mux.HandleFunc("POST /selection/upload", func(w http.ResponseWriter, r *http.Request) {
		r.Body = http.MaxBytesReader(w, r.Body, 10<<20+(128<<10))
		if err := r.ParseMultipartForm(128 << 10); err != nil {
			http.Error(w, "Invalid file", http.StatusBadRequest)
			return
		}
		file, header, err := r.FormFile("file")
		if err != nil {
			http.Error(w, "Missing file", http.StatusBadRequest)
			return
		}
		defer file.Close()
		contentType := mime.TypeByExtension(strings.ToLower(filepath.Ext(header.Filename)))
		if contentType != "application/pdf" && !strings.HasPrefix(contentType, "image/") {
			w.Header().Set("Content-Type", brackethttp.Fragment+"; charset=utf-8")
			w.WriteHeader(http.StatusOK)
			_, _ = io.WriteString(w, `<text xmlns="https://hyperview.org/hyperview" id="feedback">Choose a PDF or image up to 10 MiB.</text>`)
			return
		}
		size, err := io.Copy(io.Discard, io.LimitReader(file, (10<<20)+1))
		if err != nil || size == 0 || size > 10<<20 {
			http.Error(w, "Invalid file", http.StatusBadRequest)
			return
		}
		uploads.Lock()
		lastUploadedName = filepath.Base(header.Filename)
		uploads.Unlock()
		w.Header().Set("Location", "/selection")
		w.WriteHeader(http.StatusSeeOther)
	})
	mux.HandleFunc("GET /selection/example.txt", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/plain; charset=utf-8")
		w.Header().Set("Content-Disposition", `attachment; filename="bracket-example.txt"`)
		_, _ = io.WriteString(w, "Shared from the Bracket native controls catalog.\n")
	})
	mux.HandleFunc("POST /rich-text/preview", func(w http.ResponseWriter, r *http.Request) {
		r.Body = http.MaxBytesReader(w, r.Body, 64<<10)
		if err := r.ParseForm(); err != nil {
			http.Error(w, "Invalid form", http.StatusBadRequest)
			return
		}
		w.Header().Set("Content-Type", brackethttp.Fragment+"; charset=utf-8")
		fmt.Fprintf(w, `<rich:text xmlns:rich="urn:bracket:rich-text" id="preview" value="%s"/>`,
			html.EscapeString(r.PostForm.Get("notes")))
	})
	mux.HandleFunc("POST /preview", func(w http.ResponseWriter, r *http.Request) {
		r.Body = http.MaxBytesReader(w, r.Body, 4096)
		if err := r.ParseForm(); err != nil {
			http.Error(w, "Invalid form", http.StatusBadRequest)
			return
		}
		w.Header().Set("Content-Type", brackethttp.Fragment+"; charset=utf-8")
		budget := strings.Replace(r.PostForm.Get("price"), ",", "–$", 1)
		fmt.Fprintf(w, `<text xmlns="https://hyperview.org/hyperview" id="summary">%s pages per night · $%s · %s books</text>`,
			html.EscapeString(r.PostForm.Get("pages")), html.EscapeString(budget), html.EscapeString(r.PostForm.Get("queue")))
	})
	port := os.Getenv("CATALOG_PORT")
	if port == "" {
		port = "8793"
	}
	log.Fatal(http.ListenAndServe(":"+port, mux))
}
