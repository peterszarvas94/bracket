import SwiftUI
import Bracket

@main struct Reading: App {
    let document = try? Document.parse(Data(contentsOf: Bundle.main.url(forResource: "reading", withExtension: "hxml")!))

    var body: some Scene {
        WindowGroup {
            if let document { ScrollView { HXMLView(document).padding() } }
        }
    }
}
