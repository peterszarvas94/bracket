---
title: Book club
sidebar:
  order: 3
next: false
---

Book club uses the HTTP runtime for navigation and plain form submissions. The [Controls plugin](/plugins/controls) adds the menu and sheet. The app registers its own `books:featured` element through the same [registry](/plugins/custom-plugins).

Start the Go server on port 8790:

```sh
go run ./examples/plain
```

In another terminal, install the app on your emulator or simulator.

## Android

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :plain:installDebug
adb -e shell am start -n demo.club/.Club
```

## iOS

```sh
bash ios/host.sh plain
xcrun simctl install booted ios/build/Club.app
xcrun simctl launch booted demo.club
```

Choose **Solaris**. The new cover arrives in the same response as the title and author. Open **Suggest a title** and choose a **Meeting date**. The [native date picker](/plugins/custom-plugins) submits a calendar day alongside the other fields.

1. Select **Audio**, tap **All** and turn on **Bring a copy**. Open the **Discussion guide**. Confirm a preview without a title. The server returns an error, closes the guide and keeps your choices.
2. Enter **Dune**, tap **Preview** and cancel. Only confirmed previews appear in the server log.
3. Confirm the next preview. Tap **None**, turn off **Bring a copy** and preview again. The summary now shows the date and **Audio**.

Source: [HXML template](/source/examples/plain/shelf.templ), [SwiftUI](/source/examples/plain/Club.swift) and [Compose](/source/android/plain/src/main/java/demo/club/Club.kt).

To try the form without the built-in controls, launch with `OMIT_PLUGIN=controls` on iOS or add `--es omit controls` to the Android launch command after stopping the app. The menu and sheet disappear. The form still works.
