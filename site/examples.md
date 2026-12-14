## Reading list

One [bundled document](examples/offline/reading.hxml) renders three books, a notes field and a status picker. Try typing a note and changing the status in airplane mode.

### Android emulator

From the repository root, with Android SDK 36 installed and an emulator running:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :offline:installDebug
adb -e shell am start -n demo.reading/.Reading
```

### iOS simulator

On an Apple silicon Mac with Xcode and a booted simulator:

```sh
EXAMPLE=offline bash ios/build.sh
xcrun simctl install booted ios/build/Bandcash.app
xcrun simctl launch booted demo.reading
```

Source: [SwiftUI](examples/offline/Reading.swift) and [Compose](android/offline/src/main/java/demo/reading/Reading.kt).

## Book club

Book club adds HTTP, menus and sheets. The app registers its own `books:featured` element through the same [registry](/reference/extensions) as the built-in controls.

Start the Go server on port 8790:

```sh
go run ./examples/plain
```

In another terminal, install the app on your emulator or simulator.

### Android

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :plain:installDebug
adb -e shell am start -n demo.club/.Club
```

### iOS

```sh
EXAMPLE=plain bash ios/build.sh
xcrun simctl install booted ios/build/Bandcash.app
xcrun simctl launch booted demo.club
```

Choose **Solaris**, open **Next meeting**, then try **Suggest a title**. Confirm an empty preview to see server validation. Enter **Dune**, tap **Preview** and cancel. Confirm the next preview to update the form. Only confirmed previews appear in the server log.

Source: [HXML template](examples/plain/shelf.templ), [SwiftUI](examples/plain/Club.swift) and [Compose](android/plain/src/main/java/demo/club/Club.kt).

## Live books

Start the server with `go run ./examples/live`. Open `http://localhost:8791/books/a` in a browser. Install either standalone host in another terminal.

### Android

```sh
make publish-android
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- bash android/host.sh live
adb -e install -r android/build/live.apk
adb -e shell am start -n demo.live/.Live
```

### iOS

```sh
bash ios/host.sh live
xcrun simctl install booted ios/build/Live.app
xcrun simctl launch booted demo.live
```

### Try a signal

Type a different title on each client. Click **Pause previews** in the browser. **Preview** becomes unavailable everywhere. Click **Resume**, then preview one title. Only that client sees its result.

Stop and restart the server. The native apps reconnect and keep their drafts. The [walkthrough](examples/live/README.md) also covers failed navigation, malformed responses and dropped submissions.

Source: [Go handlers](examples/live/main.go), [HTML and HXML](examples/live/live.templ), [SwiftUI](examples/live/Live.swift) and [Compose](examples/live/Live.kt).

## Bandcash

Bandcash serves HTML to browsers and HXML to native apps. The same Go handlers validate expenses, record payments and publish updates. Data is fictional and resets when the server restarts.

Start the server on port 8787 with Go 1.26 or later:

```sh
make run
```

### Android

With one emulator running, use another terminal:

```sh
make install
```

### iOS

On a Mac running the server:

```sh
bash ios/build.sh
xcrun simctl install booted ios/build/Bandcash.app
xcrun simctl launch booted demo.hypermedia
```

### Watch a payment arrive

1. Leave the dashboard open in a browser.
2. On the phone, tap **Unpaid expenses** and select **Van hire**.
3. Confirm **Record payment**. The remaining 48,000 Ft comes out of the tour card. Cash and unpaid expenses drop together on the dashboard.

Open the menu and choose **Expenses** to see all payments. Add another expense and watch the unpaid total rise.

Source: [Go handlers](/source/main.go), [HTML](ui/web.templ) and [HXML](ui/native.templ).
