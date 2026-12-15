// Run from the repository root: go run ./create my-app
package main

import (
	"fmt"
	"log"
	"os"
	"path/filepath"

	"github.com/peterszarvas94/bracket/starter"
)

func main() {
	log.SetFlags(0)
	if len(os.Args) != 2 {
		log.Fatal("usage: go run ./create my-app")
	}
	name := os.Args[1]
	files, err := starter.Files(os.DirFS("."), name)
	if err != nil {
		log.Fatal(err)
	}
	if err := os.Mkdir(name, 0755); err != nil {
		log.Fatal(err)
	}
	for _, f := range files {
		if err := os.MkdirAll(filepath.Dir(f.Path), 0755); err != nil {
			log.Fatal(err)
		}
		if err := os.WriteFile(f.Path, f.Data, f.Mode); err != nil {
			log.Fatal(err)
		}
	}
	fmt.Printf("Open %s/ios/App.xcodeproj in Xcode or %s/android in Android Studio.\nEdit %s/screens/hello.hxml for both.\n", name, name, name)
}
