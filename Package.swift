// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Bracket",
    platforms: [.iOS(.v17)],
    products: ["Bracket", "BracketRuntime", "BracketControls", "BracketDatastar"].map {
        .library(name: $0, targets: [$0])
    },
    targets: [
        .target(name: "Bracket"),
        .target(name: "BracketRuntime", dependencies: ["Bracket"]),
        .target(name: "BracketControls", dependencies: ["Bracket", "BracketRuntime"]),
        .target(name: "BracketDatastar", dependencies: ["BracketRuntime", "Bracket"])
    ]
)

// TextEditor requires the Xcode 16 SDK. Other products still build with Xcode 15.
#if compiler(>=6.0)
package.dependencies.append(.package(url: "https://github.com/nothingsh/TextEditor.git", exact: "2.0.0"))
package.products.append(.library(name: "BracketRichText", targets: ["BracketRichText"]))
package.targets.append(.target(name: "BracketRichText", dependencies: ["Bracket", "TextEditor"]))
#endif
