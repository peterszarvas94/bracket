// Run from the repository root with `make docs`.
package main

import (
	"html/template"
	"log"
	"net/http"
	"os"
	"strings"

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
	Reading    string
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
			`href="ui/`, `href="/source/ui/`,
			`href="examples/`, `href="/source/examples/`,
			`href="android/`, `href="/source/android/`,
			`href="COMPATIBILITY.md"`, `href="/reference"`,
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
	pages = append(pages, chapters("Reference", "/reference/platform", "PLATFORM.md")...)
	pages = append(pages, chapters("Examples", "/examples", "site/examples.md")...)
	mux := http.NewServeMux()
	render := func(path string, data view) {
		mux.HandleFunc("GET "+path, func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Content-Type", "text/html; charset=utf-8")
			if err := layout.Execute(w, data); err != nil {
				log.Print(err)
			}
		})
	}
	render("/{$}", view{Reading: read("examples/offline/reading.hxml")})
	for i, p := range pages {
		data := view{page: p, Pages: pages}
		switch p.Path {
		case "/reference/components":
			data.Matrix = components
		case "/reference/platform":
			data.Matrix = capabilities
		}
		if i > 0 {
			data.Prev = &pages[i-1]
		}
		if i+1 < len(pages) {
			data.Next = &pages[i+1]
		}
		render(p.Path, data)
	}
	for _, path := range []string{"assets/bracket.svg", "site/shared/site.css", "site/bracket.css", "site/site.js", "site/reading-ios.png", "site/reading-android.png"} {
		mux.Handle("GET /"+path, http.FileServer(http.Dir(".")))
	}
	for _, path := range []string{
		"examples/offline/reading.hxml", "examples/offline/Reading.swift", "android/offline/src/main/java/demo/reading/Reading.kt",
		"examples/plain/shelf.templ", "examples/plain/Club.swift", "android/plain/src/main/java/demo/club/Club.kt",
		"examples/host/build.gradle.kts", "examples/live/README.md", "examples/live/main.go",
		"examples/live/live.templ", "examples/live/Live.swift", "examples/live/Live.kt",
		"examples/session/Sessions.swift", "android/session/src/main/java/demo/sessions/Sessions.kt",
		"examples/session/Editors.swift", "android/session/src/main/java/demo/sessions/Editors.kt",
		"android/session/src/main/java/demo/sessions/Cookies.kt",
		"ui/native.templ", "ui/web.templ", "android/build.gradle.kts", "main.go", "Package.swift",
	} {
		mux.HandleFunc("GET /source/"+path, func(w http.ResponseWriter, r *http.Request) {
			w.Header().Set("Content-Type", "text/plain; charset=utf-8")
			http.ServeFile(w, r, path)
		})
	}
	log.Fatal(http.ListenAndServe(":8788", mux))
}
