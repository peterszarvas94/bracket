---
title: Kyoto
sidebar:
  order: 2
---

The [homepage](/) plays recordings of the same offline city guide in SwiftUI and Compose. Both apps read one [Kyoto document](/source/examples/kyoto/kyoto.hxml). Each host registers `trip:guide` as a [custom element](/plugins/custom-plugins) and supplies its own navigation and controls.

Open the **Places** sidebar and choose **Philosopher’s Path**. Tap the heart to add it to **Saved**. Open **Day plan** to see the stops in time order, or sort by name from the **Explore** menu.

## Android emulator

From the repository root with SDK 36 and a running emulator:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :kyoto:installDebug
adb -e shell am start -n demo.kyoto/.Kyoto
```

## iOS simulator

On an Apple silicon Mac with Xcode and a booted simulator:

```sh
bash ios/host.sh kyoto
xcrun simctl install booted ios/build/Kyoto.app
xcrun simctl launch booted demo.kyoto
```

Source: [SwiftUI](/source/examples/kyoto/Kyoto.swift) and [Compose](/source/android/kyoto/src/main/java/demo/kyoto/Kyoto.kt).
