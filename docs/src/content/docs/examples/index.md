---
title: Reading list
sidebar:
  order: 1
---

Open the [bundled document](/source/examples/offline/reading.hxml) in airplane mode. Tap a cover to show its publication year. Type a note, choose **Finished** and turn on **Share at book club**. Tapping the cover again hides the year and keeps your edits.

## Group rows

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

## Android emulator

From the repository root, with Android SDK 36 installed and an emulator running:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :offline:installDebug
adb -e shell am start -n demo.reading/.Reading
```

## iOS simulator

On an Apple silicon Mac with Xcode and a booted simulator:

```sh
bash ios/host.sh offline
xcrun simctl install booted ios/build/Reading.app
xcrun simctl launch booted demo.reading
```

Source: [SwiftUI](/source/examples/offline/Reading.swift) and [Compose](/source/android/offline/src/main/java/demo/reading/Reading.kt).
