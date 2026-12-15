---
title: Live books
sidebar:
  order: 5
---

This example uses the **Datastar plugin** on iOS and Android and stock Datastar JS in the browser. The server renders [separate HTML and HXML templates](/source/examples/live/live.templ) from shared data.

Start the server with `go run ./examples/live`. Open `http://localhost:8791/books/a` in a browser. Install either standalone host in another terminal.

## Android

```sh
make publish-android
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- bash android/host.sh live
adb -e install -r android/build/live.apk
adb -e shell am start -n demo.live/.Live
```

## iOS

```sh
bash ios/host.sh live
xcrun simctl install booted ios/build/Live.app
xcrun simctl launch booted demo.live
```

## Try a signal

Type a different title on each client. Click **Pause previews** in the browser. **Preview** becomes unavailable everywhere. Click **Resume**, then preview one title. Only that client sees its result.

Stop and restart the server. The native apps reconnect and keep their drafts. The [walkthrough](/source/examples/live/README.md) also covers failed navigation, malformed responses and dropped submissions.

Source: [Go handlers](/source/examples/live/main.go), [SwiftUI](/source/examples/live/Live.swift) and [Compose](/source/examples/live/Live.kt).
