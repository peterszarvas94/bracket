import SwiftUI
import Bracket
import BracketDatastar

private let namespace = "urn:example:fields"

extension Registry {
    @MainActor func installEditors(_ signals: Datastar) {
        // Start empty. Keep the integer in the document's signal store so
        // ds:send serializes a JSON number, not the keyboard's display text.
        element(namespace, "integer") { node, _ in
            let path = node["signal"]
            let input = Binding<String>(
                get: { (signals[path] as? Int64).map(String.init) ?? "" },
                set: { text in
                    if text.isEmpty { signals[path] = nil }
                    else if text.utf8.allSatisfy({ (48...57).contains($0) }), let number = Int64(text) {
                        signals[path] = number
                    }
                }
            )
            return AnyView(TextField(node["label"], text: input)
                .textFieldStyle(.roundedBorder).keyboardType(.numberPad))
        }

        installDateField()
    }
}
