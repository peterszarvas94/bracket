import SwiftUI
import Bracket
import BracketRuntime
import BracketControls
import BracketRichText

@main struct Catalog: App {
    @StateObject private var runtime: Runtime

    init() {
        let registry = Registry()
        registry.installControls()
        registry.installRichText()
        registry.installDeviceControls()
        let screen = ProcessInfo.processInfo.environment["CATALOG_SCREEN"] ?? ""
        let origin = ProcessInfo.processInfo.environment["CATALOG_ORIGIN"] ?? "http://localhost:8793/"
        let url = URL(string: origin)!.appendingPathComponent(screen)
        _runtime = StateObject(wrappedValue: Runtime(origin: url, registry: registry))
    }

    var body: some Scene {
        WindowGroup {
            NativeScreen(runtime: runtime) { runtime.back() }
                .tint(.indigo)
                .contentMargins(20, for: .scrollContent)
        }
    }
}
