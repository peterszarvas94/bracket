// Serve the catalog directly from the checkout so edits show up on the next visit.
package main

import (
	"fmt"
	"html"
	"log"
	"net/http"
	"os"
	"strings"

	"github.com/peterszarvas94/bracket/brackethttp"
)

func main() {
	mux := http.NewServeMux()
	for _, name := range []string{"", "layouts", "inputs", "pickers", "presentations", "scrolling", "sign-in",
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
			log.Print(brackethttp.Platform(r), " ", r.URL.Path)
			w.Header().Set("Content-Type", brackethttp.Document+"; charset=utf-8")
			w.Header().Set("Cache-Control", "no-store")
			w.Write(data)
		})
	}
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
