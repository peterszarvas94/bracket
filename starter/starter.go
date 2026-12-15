// Package starter assembles the same standalone app for the CLI and the guide.
package starter

import (
	"bytes"
	"errors"
	"io/fs"
	"os"
	"regexp"
	"strings"
)

type File struct {
	Path string
	Data []byte
	Mode fs.FileMode
}

var appName = regexp.MustCompile(`^[a-zA-Z][a-zA-Z0-9-]{0,62}$`)
var ErrName = errors.New("use a project name like my-app (letters, digits and hyphens, starting with a letter)")

// Files reads from the Bracket checkout. Include only library sources and
// starter files, never local build output or developer settings.
func Files(name string) ([]File, error) {
	if !appName.MatchString(name) {
		return nil, ErrName
	}
	id := "com.example.app" + strings.ToLower(strings.ReplaceAll(name, "-", ""))
	var files []File
	patterns := []string{
		"starter/app/.gitignore", "starter/app/screens/hello.hxml",
		"starter/app/ios/App.swift", "starter/app/ios/App.xcconfig", "starter/app/ios/App.xcodeproj/project.pbxproj",
		"starter/app/android/*.gradle.kts", "starter/app/android/gradlew", "starter/app/android/gradlew.bat",
		"starter/app/android/gradle/wrapper/gradle-wrapper.jar", "starter/app/android/gradle/wrapper/gradle-wrapper.properties",
		"starter/app/android/src/main/AndroidManifest.xml", "starter/app/android/src/main/java/MainActivity.kt",
		"android/gradle.properties", "Package.swift", "Sources/*/*.swift",
		"android/runtime/src/main/AndroidManifest.xml",
	}
	for _, module := range []string{"renderer", "runtime", "controls", "datastar"} {
		dir := "android/" + module
		patterns = append(patterns, dir+"/build.gradle.kts", dir+"/src/main/java/dev/bracket/"+module+"/*.kt")
	}
	for _, pattern := range patterns {
		paths, err := fs.Glob(os.DirFS("."), pattern)
		if err != nil {
			return nil, err
		}
		if len(paths) == 0 {
			return nil, errors.New("missing " + pattern + "; run from the Bracket checkout")
		}
		for _, path := range paths {
			dest, template := strings.CutPrefix(path, "starter/app/")
			if !template && path != "android/gradle.properties" {
				dest = "bracket/" + path
			}
			data, err := os.ReadFile(path)
			if err != nil {
				return nil, err
			}
			if template && !strings.HasSuffix(path, ".jar") {
				data = bytes.ReplaceAll(data, []byte("APP_ID"), []byte(id))
				data = bytes.ReplaceAll(data, []byte("APP_NAME"), []byte(name))
			}
			mode := fs.FileMode(0644)
			if dest == "android/gradlew" {
				mode = 0755
			}
			files = append(files, File{name + "/" + dest, data, mode})
		}
	}
	return files, nil
}
