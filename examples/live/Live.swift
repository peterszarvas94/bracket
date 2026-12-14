import SwiftUI
import BracketRuntime
import BracketDatastar

@main struct Live: App {
    @StateObject private var runtime = Runtime(
        origin: URL(string: "http://localhost:8791/books/a")!, plugin: Datastar()
    )

    var body: some Scene {
        WindowGroup {
            RemoteScreen(runtime).contentMargins(16, for: .scrollContent).buttonStyle(.bordered)
        }
    }
}
