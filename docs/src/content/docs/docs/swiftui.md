---
title: SwiftUI
sidebar:
  order: 2
---

Use iOS 17+, Swift 5.9+ and Xcode 15+. Choose **File**, **Add Package Dependencies** and enter `https://github.com/peterszarvas94/bracket.git`. Select **Commit**, pin a full Git revision and link `Bracket`. To upgrade, update the revision and resolve packages again.

For local development, choose **Add Local** and select the checkout instead. The [package manifest](/source/Package.swift) lists the optional products.

Add [hello.hxml](/docs) to the app target’s **Copy Bundle Resources**. Load it once and pass the parsed document to `HXMLView`.

```swift
import SwiftUI
import Bracket

struct Welcome: View {
    private let document: Element? = {
        guard let url = Bundle.main.url(
            forResource: "hello", withExtension: "hxml"
        ) else { return nil }
        return try? Document.parse(Data(contentsOf: url))
    }()

    var body: some View {
        if let document {
            ScrollView { HXMLView(document).padding() }
        } else {
            Text("Couldn’t open hello.hxml.")
        }
    }
}
```

The host provides scrolling, padding and navigation. To embed just one screen, pass its element instead of the document. For a complete app, see [Reading.swift](/source/examples/offline/Reading.swift).
