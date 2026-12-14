// A native-only HTTP example. No stream or Datastar dependencies.
package main

import (
	"log"
	"net/http"
	"slices"
	"strings"
	"time"

	"github.com/peterszarvas94/bracket/brackethttp"
)

type suggestion struct {
	title, format, day string
	topics             []string
	bring              bool
}

func (s suggestion) summary() string {
	parts := []string{s.day, s.format}
	parts = append(parts, s.topics...)
	if s.bring {
		parts = append(parts, "Bringing a copy")
	}
	return strings.Join(parts, " · ")
}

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
		if err := r.ParseForm(); err != nil {
			http.Error(w, "Invalid form", http.StatusBadRequest)
			return
		}
		pick := suggestion{
			title:  strings.TrimSpace(r.PostForm.Get("title")),
			day:    r.PostForm.Get("day"),
			format: r.PostForm.Get("format"),
			bring:  r.PostForm.Get("bring") == "on",
		}
		if _, err := time.Parse(time.DateOnly, pick.day); err != nil {
			http.Error(w, "Invalid meeting date", http.StatusUnprocessableEntity)
			return
		}
		if pick.format != "Audio" {
			pick.format = "Print"
		}
		for _, topic := range topics {
			if slices.Contains(r.PostForm["topic"], topic) {
				pick.topics = append(pick.topics, topic)
			}
		}
		w.Header().Set("Content-Type", brackethttp.Fragment+"; charset=utf-8")
		if err := preview(pick, true).Render(r.Context(), w); err != nil {
			log.Print(err)
		}
	})
	log.Fatal(http.ListenAndServe(":8790", mux))
}
