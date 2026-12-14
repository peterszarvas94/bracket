.PHONY: run docs generate android install publish-android

publish-android:
	mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android publishAllPublicationsToBracketRepository

docs:
	go run ./site

generate:
	mise x aqua:a-h/templ@v0.3.1100 -- templ generate

run:
	go run .

android:
	mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android assembleDebug

install: android
	mise x android-sdk@22.0 -- adb -e install -r android/build/outputs/apk/debug/Bracket-debug.apk
	mise x android-sdk@22.0 -- adb -e shell am start -n demo.hypermedia/.MainActivity
