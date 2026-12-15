// Package inputs maps public URLs to checked-in files for development and staging.
package inputs

var Sources = []string{
	"examples/offline/reading.hxml", "examples/offline/Reading.swift", "android/offline/src/main/java/demo/reading/Reading.kt",
	"examples/kyoto/kyoto.hxml", "examples/kyoto/Kyoto.swift", "android/kyoto/src/main/java/demo/kyoto/Kyoto.kt",
	"examples/plain/main.go", "examples/plain/shelf.templ", "examples/plain/Club.swift", "android/plain/src/main/java/demo/club/Club.kt",
	"examples/fields/DateField.swift", "examples/fields/DateField.kt",
	"examples/host/build.gradle.kts", "examples/live/README.md", "examples/live/main.go",
	"examples/live/live.templ", "examples/live/Live.swift", "examples/live/Live.kt",
	"Package.swift",
}

// Keep the original icon and Live books styles available at their public URLs.
var Assets = []string{"assets/bracket.svg", "site/shared/site.css", "site/bracket.css"}
