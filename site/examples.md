## Reading list

Open the [bundled document](examples/offline/reading.hxml) in airplane mode. Tap a cover to show its publication year. Type a note, choose **Finished** and turn on **Share at book club**. Tapping the cover again hides the year and keeps your edits.

### Group rows

Put each heading before its rows. Use `items` to group rows without adding another stack. Keep keys unique across the list.

```xml
<section-list xmlns="https://hyperview.org/hyperview" sticky-section-titles="false">
  <section-title><text>This month</text></section-title>
  <item key="winter"><text>The Left Hand of Darkness</text></item>
  <section-title><text>Up next</text></section-title>
  <items>
    <item key="solaris"><text>Solaris</text></item>
    <item key="kindred"><text>Kindred</text></item>
  </items>
</section-list>
```

### Android emulator

From the repository root, with Android SDK 36 installed and an emulator running:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :offline:installDebug
adb -e shell am start -n demo.reading/.Reading
```

### iOS simulator

On an Apple silicon Mac with Xcode and a booted simulator:

```sh
bash ios/host.sh offline
xcrun simctl install booted ios/build/Reading.app
xcrun simctl launch booted demo.reading
```

Source: [SwiftUI](examples/offline/Reading.swift) and [Compose](android/offline/src/main/java/demo/reading/Reading.kt).

## Kyoto

The [homepage](/) plays recordings of the same offline city guide in SwiftUI and Compose. Both apps read one [Kyoto document](examples/kyoto/kyoto.hxml). Each host registers `trip:guide` as a [custom element](/plugins/custom-plugins) and supplies its own navigation and controls.

Open the **Places** sidebar and choose **Philosopher’s Path**. Tap the heart to add it to **Saved**. Open **Day plan** to see the stops in time order, or sort by name from the **Explore** menu.

### Android emulator

From the repository root with SDK 36 and a running emulator:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :kyoto:installDebug
adb -e shell am start -n demo.kyoto/.Kyoto
```

### iOS simulator

On an Apple silicon Mac with Xcode and a booted simulator:

```sh
bash ios/host.sh kyoto
xcrun simctl install booted ios/build/Kyoto.app
xcrun simctl launch booted demo.kyoto
```

Source: [SwiftUI](examples/kyoto/Kyoto.swift) and [Compose](android/kyoto/src/main/java/demo/kyoto/Kyoto.kt).

## Book club

Book club uses the HTTP runtime for navigation and plain form submissions. The [Controls plugin](/plugins/controls) adds the menu and sheet. The app registers its own `books:featured` element through the same [registry](/plugins/custom-plugins).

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
bash ios/host.sh plain
xcrun simctl install booted ios/build/Club.app
xcrun simctl launch booted demo.club
```

Choose **Solaris**. The new cover arrives in the same response as the title and author. Open **Suggest a title** and choose a **Meeting date**. The [native date picker](/plugins/custom-plugins) submits a calendar day alongside the other fields.

1. Select **Audio**, tap **All** and turn on **Bring a copy**. Open the **Discussion guide**. Confirm a preview without a title. The server returns an error, closes the guide and keeps your choices.
2. Enter **Dune**, tap **Preview** and cancel. Only confirmed previews appear in the server log.
3. Confirm the next preview. Tap **None**, turn off **Bring a copy** and preview again. The summary now shows the date and **Audio**.

Source: [HXML template](examples/plain/shelf.templ), [SwiftUI](examples/plain/Club.swift) and [Compose](android/plain/src/main/java/demo/club/Club.kt).

To try the form without the built-in controls, launch with `OMIT_PLUGIN=controls` on iOS or add `--es omit controls` to the Android launch command after stopping the app. The menu and sheet disappear. The form still works.
