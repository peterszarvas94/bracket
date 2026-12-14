import SwiftUI
import BracketRuntime
import BracketDatastar

@main struct Live: App {
    @StateObject private var runtime = Runtime(
        origin: URL(string: "http://localhost:8791/books/a")!, plugin: Datastar()
    )

    var body: some Scene {
        WindowGroup {
            RemoteScreen(runtime).padding().buttonStyle(.bordered)
        }
    }
}
