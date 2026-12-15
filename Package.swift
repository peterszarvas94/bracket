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
