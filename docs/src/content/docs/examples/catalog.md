---
title: Controls catalog
sidebar:
  order: 4
---

Try the same HXML on iOS and Android. Open **Inputs**, change the reading preferences and tap **Preview**. The server returns a summary without replacing your draft.

## Run the catalog

From the repository root, start the [Go server](/source/examples/catalog/main.go):

```sh
go run ./examples/catalog
```

In another terminal, launch the [Compose host](/source/android/catalog/src/main/java/demo/catalog/Catalog.kt) on an Android emulator:

```sh
mise x java@21 gradle@8.13.0 android-sdk@22.0 -- gradle -p android :catalog:installDebug
adb -e shell am start -n demo.catalog/.Catalog
```

Or launch the [SwiftUI host](/source/examples/catalog/Catalog.swift) on a booted iOS simulator:

```sh
bash ios/host.sh catalog
xcrun simctl install booted ios/build/Catalog.app
xcrun simctl launch booted demo.catalog
```

## Try a control

Edit a file in `examples/catalog`, go back to the [catalog](/source/examples/catalog/index.hxml) and reopen the screen. The server reads the file on each visit.

| Screen source | Try it |
| --- | --- |
| [Layouts](/source/examples/catalog/layouts.hxml) | Drag the divider between books. |
| [Inputs](/source/examples/catalog/inputs.hxml) | Search by author or set a price range. |
| [Rich text](/source/examples/catalog/rich-text.hxml) | Edit the notes, tap **Done**, then **Preview**. Compare the compact toolbar in **Short review**. |
| [Pickers](/source/examples/catalog/pickers.hxml) | Change the date and bookmark color. |
| [Presentations](/source/examples/catalog/presentations.hxml) | Hold **Quick actions** or open the nested menu. |
| [Scrolling](/source/examples/catalog/scrolling.hxml) | Expand a shelf, jump to an item or swipe through pages. |
| [Data views](/source/examples/catalog/data-views.hxml) | Reorder rows or swipe to save. |
| [Navigation](/source/examples/catalog/navigation.hxml) | Switch tabs or open the drawer. |
| [Feedback](/source/examples/catalog/feedback.hxml) | Change the chart values in HXML. |
| [Media](/source/examples/catalog/media.hxml) | Play a bundled movie or sound. |
| [Selection](/source/examples/catalog/selection.hxml) | Pick a file or preview a photo. |
| [Interactions](/source/examples/catalog/interactions.hxml) | Double-tap a title or copy an ISBN. |

Both hosts enable [Controls and device controls](/plugins/controls) and [Rich text](/plugins/rich-text). The iOS catalog requires Xcode 16 or later. See the [component matrix](/reference/components) for platform availability and individual snippets.
