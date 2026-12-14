import SwiftUI
import Bracket
import BracketControls
import BracketRuntime

@main struct Club: App {
    @StateObject private var runtime: Runtime

    init() {
        let registry = Registry()
        registry.installDateField()
        let omit = ProcessInfo.processInfo.environment["OMIT_PLUGIN"]
        if omit != "controls" { registry.installControls() }
        if omit != "featured" {
            registry.element("urn:example:shelf", "featured") { node, context in
                AnyView(GroupBox {
                    VStack(alignment: .leading) { context.children(node) }
                } label: { Label("This month", systemImage: "book") })
            }
        }
        _runtime = StateObject(wrappedValue: Runtime(origin: URL(string: "http://localhost:8790/")!,
                                                     registry: registry))
    }

    var body: some Scene {
        WindowGroup { RemoteScreen(runtime).contentMargins(16, for: .scrollContent) }
    }
}
