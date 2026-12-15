// Run from the repository root with `make docs`.
package main

import (
	"archive/tar"
	"compress/gzip"
	"html/template"
	"log"
	"net/http"
	"os"
	"strings"

	"github.com/peterszarvas94/bracket/starter"
	"github.com/yuin/goldmark"
	"github.com/yuin/goldmark/extension"
)

type page struct {
	Section, Title, Path string
	Content              template.HTML
}

type view struct {
	page
	Pages      []page
	Prev, Next *page
	Example    string
	Matrix     []family
}

func read(path string) string {
	data, err := os.ReadFile(path)
	if err != nil {
		log.Fatal(err)
	}
	return string(data)
}

// Each level-two heading gets its own URL. Reference pages come directly
// from the compatibility matrix maintained with the native libraries.
func chapters(section, base, path string) []page {
	md := goldmark.New(goldmark.WithExtensions(extension.Table, extension.Linkify))
	var pages []page
	for i, chapter := range strings.Split("\n"+read(path), "\n## ")[1:] {
		title, body, _ := strings.Cut(chapter, "\n")
		url := base
		if i > 0 {
			url += "/" + strings.ToLower(strings.ReplaceAll(title, " ", "-"))
		}
		var html strings.Builder
		if err := md.Convert([]byte(body), &html); err != nil {
			log.Fatal(err)
		}
		// Only repository-owned Markdown is rendered; raw HTML is disabled.
		content := strings.NewReplacer(
			`<h3>`, `<h2>`, `</h3>`, `</h2>`,
			`<table>`, `<div class="table-wrap" tabindex="0" role="region" aria-label="Compatibility"><table>`,
			`</table>`, `</table></div>`,
			`<pre>`, `<div class="code-block"><pre tabindex="0" role="region" aria-label="Code example">`,
			`</pre>`, `</pre></div>`,
			`href="examples/`, `href="/source/examples/`,
			`href="android/`, `href="/source/android/`,
		).Replace(html.String())
		pages = append(pages, page{section, title, url, template.HTML(content)})
	}
	return pages
}

func main() {
	layout := template.Must(template.ParseFiles("site/layout.html", "site/components.html"))
	pages := chapters("Guide", "/docs", "site/guide.md")
	pages = append(pages, chapters("Reference", "/reference", "COMPATIBILITY.md")...)
	pages = append(pages, page{Section: "Reference", Title: "Component matrix", Path: "/reference/components"})
	pages = append(pages, chapters("Examples", "/examples", "site/examples.md")...)
	plugins := chapters("Plugins", "/plugins", "site/plugins.md")
	pages = append(pages, plugins...)
	mux := http.NewServeMux()
	mux.HandleFunc("GET /new/{name}", downloadStarter)
	for old, current := range map[string]string{
		"/reference/extensions": "/plugins/custom-plugins",
		"/reference/datastar":   "/plugins/datastar",
		"/docs/live-updates":    "/plugins/live-updates",
		"/examples/live-books":  "/plugins/live-books",
	} {
		mux.Handle("GET "+old, http.RedirectHandler(current, http.StatusMovedPermanently))
	}
	render := func(path string, data view) {
		mux.HandleFunc("GET "+path, func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			if err := layout.Execute(w, data); err != nil {
				log.Print(err)
			}
		})
	}
	render("/{$}", view{Example: read("examples/kyoto/kyoto.hxml")})
	for i, p := range pages {
		data := view{page: p, Pages: pages}
		if p.Path == "/reference/components" {
			data.Matrix = components
		}
		// The core walkthrough and optional plugins have separate reading paths.
		if i > 0 && p.Path != "/plugins" {
			data.Prev = &pages[i-1]
		}
		if i+1 < len(pages) && pages[i+1].Path != "/plugins" {
			data.Next = &pages[i+1]
		}
		render(p.Path, data)
	}
	mux.Handle("GET /site/kyoto/{image}", http.StripPrefix("/site/kyoto/", http.FileServer(http.Dir("site/kyoto"))))
	for _, path := range []string{"assets/bracket.svg", "site/shared/site.css", "site/bracket.css", "site/site.js"} {
		mux.Handle("GET /"+path, http.FileServer(http.Dir(".")))
	}
	for _, path := range []string{
		"examples/offline/reading.hxml", "examples/offline/Reading.swift", "android/offline/src/main/java/demo/reading/Reading.kt",
		"examples/kyoto/kyoto.hxml", "examples/kyoto/Kyoto.swift", "android/kyoto/src/main/java/demo/kyoto/Kyoto.kt",
		"examples/plain/main.go", "examples/plain/shelf.templ", "examples/plain/Club.swift", "android/plain/src/main/java/demo/club/Club.kt",
		"examples/fields/DateField.swift", "examples/fields/DateField.kt",
		"examples/host/build.gradle.kts", "examples/live/README.md", "examples/live/main.go",
		"examples/live/live.templ", "examples/live/Live.swift", "examples/live/Live.kt",
		"Package.swift",
	} {
		mux.HandleFunc("GET /source/"+path, func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Content-Type", "text/plain; charset=utf-8")
			http.ServeFile(w, r, path)
		})
	}
	log.Fatal(http.ListenAndServe(":8788", mux))
}

func downloadStarter(w http.ResponseWriter, r *http.Request) {
	name := r.PathValue("name")
	files, err := starter.Files(name)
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
