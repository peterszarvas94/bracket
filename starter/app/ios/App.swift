import SwiftUI
import Bracket

@main struct StarterApp: App {
    private let document = try? Document.parse(Data(contentsOf: Bundle.main.url(forResource: "hello", withExtension: "hxml")!))

    var body: some Scene {
        WindowGroup {
            if let document {
                ScrollView { HXMLView(document).padding() }
            } else {
                Text("Couldn’t open hello.hxml.")
            }
        }
    }
}
