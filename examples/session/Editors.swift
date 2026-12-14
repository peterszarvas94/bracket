import SwiftUI
import Bracket
import BracketDatastar

private let namespace = "urn:example:fields"

extension Registry {
    func installEditors(_ signals: Signals) {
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

        element(namespace, "date") { node, context in
            guard let input = context.registry.properties(node).input else { return AnyView(EmptyView()) }
            // A calendar day has no local midnight offset on the wire.
            let format = Date.ISO8601FormatStyle().year().month().day()
            let value = Binding<Date>(
                get: { (try? format.parse(input.wrappedValue)) ?? Date() },
                set: { input.wrappedValue = format.format($0) }
            )
            return AnyView(DatePicker(node["label"], selection: value, displayedComponents: .date)
                .environment(\.timeZone, .gmt))
        }
    }
}
