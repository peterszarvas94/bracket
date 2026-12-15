// Stage public files and private starter inputs separately for go:embed.
package main

import (
	"log"
	"os"
	"path/filepath"

	"github.com/peterszarvas94/bracket/site/internal/inputs"
	"github.com/peterszarvas94/bracket/starter"
)

func main() {
	paths, err := starter.Inputs(os.DirFS("."))
	check(err)
	check(os.RemoveAll("site/starterdist"))
	check(os.RemoveAll("site/webdist"))
	check(os.CopyFS("site/webdist", os.DirFS("docs/dist")))
	for _, path := range paths {
		stage(path, "site/starterdist/"+path)
	}
	for _, path := range inputs.Assets {
		stage(path, "site/webdist/"+path)
	}
	for _, path := range inputs.Sources {
		// Avoid compiling the example Go files as packages under ./site.
		stage(path, "site/webdist/source/"+path+".txt")
	}
}

func stage(src, dst string) {
	data, err := os.ReadFile(src)
	check(err)
	check(os.MkdirAll(filepath.Dir(dst), 0755))
	check(os.WriteFile(dst, data, 0644))
}

func check(err error) {
	if err != nil {
		log.Fatal(err)
	}
}
