// swift-tools-version: 5.9
// Package manifest for the independent example host built by host.sh.
import Foundation
import PackageDescription

let environment = ProcessInfo.processInfo.environment
let name = environment["HOST_NAME"]!
let root = environment["BRACKET_ROOT"]!
let products = environment["HOST_PRODUCTS"]!.split(separator: " ")
let dependency: Package.Dependency
if let revision = environment["BRACKET_REVISION"] {
    dependency = .package(url: URL(fileURLWithPath: root).absoluteString, revision: revision)
} else {
    dependency = .package(path: root)
}
let identity = URL(fileURLWithPath: root).lastPathComponent
let package = Package(
    name: name,
    platforms: [.iOS(.v17)],
    dependencies: [dependency],
    targets: [
        .executableTarget(name: name, dependencies: products.map {
            .product(name: String($0), package: identity)
        })
    ]
)
