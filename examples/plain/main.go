// A native-only HTTP example. No stream or Datastar dependencies.
package main

import (
	"log"
	"net/http"
	"strings"

	"github.com/peterszarvas94/bracket/brackethttp"
)

func main() {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /{$}", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", brackethttp.Document+"; charset=utf-8")
		if err := shelf(r.URL.Query().Get("book") == "solaris").Render(r.Context(), w); err != nil {
			log.Print(err)
		}
	})
	mux.HandleFunc("POST /preview", func(w http.ResponseWriter, r *http.Request) {
		log.Print("POST /preview")
		r.Body = http.MaxBytesReader(w, r.Body, 4096)
		title := strings.TrimSpace(r.PostFormValue("title"))
		w.Header().Set("Content-Type", brackethttp.Fragment+"; charset=utf-8")
		if err := preview(title, true).Render(r.Context(), w); err != nil {
			log.Print(err)
		}
	})
	log.Fatal(http.ListenAndServe(":8790", mux))
}
