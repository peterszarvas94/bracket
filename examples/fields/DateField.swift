import SwiftUI
import Bracket

extension Registry {
    func installDateField() {
        field("urn:example:fields", "date") { node, input, context in
            // Use the same time zone for parsing, display and formatting.
            let format = Date.ISO8601FormatStyle().year().month().day()
            let value = Binding<Date>(
                get: { (try? format.parse(input.wrappedValue)) ?? Date() },
                set: { input.wrappedValue = format.format($0) }
            )
            DatePicker(context.attribute(node, "label"), selection: value, displayedComponents: .date)
                .environment(\.timeZone, .gmt)
        }
    }
}
