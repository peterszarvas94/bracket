import SwiftUI
import Bracket
import BracketRuntime
import BracketControls

@main struct Catalog: App {
    @StateObject private var runtime: Runtime

    init() {
        let registry = Registry()
        registry.installControls()
        registry.installDeviceControls()
        let screen = ProcessInfo.processInfo.environment["CATALOG_SCREEN"] ?? ""
        let url = URL(string: "http://localhost:8792/")!.appendingPathComponent(screen)
        _runtime = StateObject(wrappedValue: Runtime(origin: url, registry: registry))
    }

    var body: some Scene {
        WindowGroup {
            RemoteScreen(runtime).tint(.indigo).contentMargins(20, for: .scrollContent)
        }
    }
}
