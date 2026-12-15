---
title: Getting started
sidebar:
  order: 1
---

Bracket turns Hyperview XML (HXML) into SwiftUI views on iOS and Compose controls on Android. A document can live in your app bundle, on a server, or both.

## Quick setup

Create both apps in one folder. Replace `my-app` with your project name.

```sh
curl -fsSL https://bracket.peterszarvas.hu/new/my-app | tar -xzk
```

- **iOS:** Open `my-app/ios/App.xcodeproj` in Xcode and press **Run**.
- **Android:** Open `my-app/android` in Android Studio and press **Run**.

Type your name to see it appear below the field. Edit `my-app/screens/hello.hxml` and rebuild to change both apps.

You can also [download the starter](/new/my-app) or run `go run ./create my-app` from a Bracket checkout.

## Write a screen

Save this UTF-8 document as `hello.hxml`. The namespace identifies the elements as Hyperview. The first screen opens by default.

```xml
<doc xmlns="https://hyperview.org/hyperview">
  <screen id="welcome">
    <body>
      <header><text>Book club</text></header>
      <text>This month: Solaris</text>
      <form id="notes">
        <text-field name="note" multiline="true"
                    placeholder="Reading notes"/>
      </form>
    </body>
  </screen>
</doc>
```

Follow the [SwiftUI](/docs/swiftui) or [Compose](/docs/compose) setup to render it. You can type in the field without a network connection. The draft lasts as long as the view’s draft store.

## Add a cover

Put `covers/solaris.png` in the iOS app bundle or Android `src/main/assets`, keeping the `covers` directory. Reference the file from the resource root with `./` and set both dimensions in a style.

```xml
<screen xmlns="https://hyperview.org/hyperview">
  <styles>
    <style id="cover" width="80" height="112" resizeMode="contain"/>
  </styles>
  <body>
    <image source="./covers/solaris.png" style="cover"/>
  </body>
</screen>
```

For a small image that changes with the document, send a base64 data URI in `source`. [Book club](/examples/book-club) includes its cover in the HXML response.

## Choose the libraries you need

| Capability | Swift product | Android module |
| --- | --- | --- |
| Parse HXML and render native views | `Bracket` | `:renderer` |
| Fetch screens and submit forms | `BracketRuntime` | `:runtime` |

Both work without plugins. See the [HXML reference](/reference) for supported elements or [built-in plugins](/plugins) for optional extensions.

## When do I rebuild?

For remote screens, change the HXML or server logic and reload the screen. With Go and templ, run `make generate` after template edits and restart the server.

Rebuild the affected app when you change bundled files, the native shell, or the renderer and its plugins. Ship support for new elements before serving them to clients that need them.
