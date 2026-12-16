import SwiftUI
import UIKit
import Bracket

private let pickerTimeZone = TimeZone(secondsFromGMT: 0)!
private let pickerDateFormat = Date.ISO8601FormatStyle().year().month().day()
private let pickerMinimum = Calendar(identifier: .gregorian).date(from: DateComponents(year: 1, month: 1, day: 1))!
private let pickerMaximum = Calendar(identifier: .gregorian).date(from: DateComponents(year: 9999, month: 12, day: 31))!

extension Registry {
    func installPickers() {
        field(controlsNamespace, "date") { node, input, context in
            CalendarField(label: context.attribute(node, "label"), value: input, time: false,
                          optional: node["optional"] == "true", initial: node["default-value"],
                          switchTint: context.switchTint)
                .disabled(context.registry.properties(node).disabled)
        }
        field(controlsNamespace, "time") { node, input, context in
            CalendarField(label: context.attribute(node, "label"), value: input, time: true,
                          optional: node["optional"] == "true", initial: node["default-value"],
                          switchTint: context.switchTint)
                .disabled(context.registry.properties(node).disabled)
        }
        field(controlsNamespace, "date-range") { node, input, context in
            let label = context.attribute(node, "label")
            DateRangePicker(startLabel: context.attribute(node, "start-label").isEmpty ? "\(label) · Start" : context.attribute(node, "start-label"),
                            endLabel: context.attribute(node, "end-label").isEmpty ? "End" : context.attribute(node, "end-label"),
                            value: input,
                            disabled: context.registry.properties(node).disabled)
        }
        field(controlsNamespace, "color") { node, input, context in
            ColorPicker(context.attribute(node, "label"),
                        selection: Binding(get: { Color(hex: input.wrappedValue) ?? .accentColor },
                                           set: { input.wrappedValue = $0.hex }),
                        supportsOpacity: false)
                .disabled(context.registry.properties(node).disabled)
        }
    }
}

private struct CalendarField: View {
    let label: String
    @Binding var value: String
    let time: Bool
    let optional: Bool
    let initial: String
    let switchTint: SwitchTint
    @State private var previous = ""

    private func parse(_ raw: String) -> Date? {
        time ? parseTime(raw) : parseDate(raw)
    }

    private func format(_ date: Date) -> String {
        time ? timeString(date) : pickerDateFormat.format(date)
    }

    // Represent local wall-clock components in the picker's fixed time zone.
    private var fallback: Date {
        if let date = parse(initial) { return date }
        let now = Date.now
        return now.addingTimeInterval(TimeInterval(TimeZone.current.secondsFromGMT(for: now)))
    }

    private var selection: Binding<Date> {
        Binding(get: { parse(value) ?? fallback }, set: { value = format($0) })
    }

    @ViewBuilder private var picker: some View {
        if time {
            DatePicker(label, selection: selection, displayedComponents: .hourAndMinute)
        } else {
            DatePicker(label, selection: selection, in: pickerMinimum...pickerMaximum, displayedComponents: .date)
        }
    }

    var body: some View {
        HStack {
            if optional {
                Toggle(label, isOn: Binding(get: { !value.isEmpty }, set: { on in
                    if on { value = format(parse(previous) ?? fallback) }
                    else { previous = value; value = "" }
                }))
                .modifier(switchTint)
                if !value.isEmpty { picker.labelsHidden() }
            } else {
                picker
            }
        }
        .environment(\.timeZone, pickerTimeZone)
    }
}

private func parseDate(_ value: String) -> Date? {
    guard let date = try? pickerDateFormat.parse(value), pickerDateFormat.format(date) == value,
          (pickerMinimum...pickerMaximum).contains(date) else { return nil }
    return date
}

private func parseTime(_ value: String) -> Date? {
    guard value.range(of: #"^(?:[01][0-9]|2[0-3]):[0-5][0-9]$"#, options: .regularExpression) != nil else { return nil }
    let parts = value.split(separator: ":").compactMap { Int($0) }
    var components = DateComponents()
    components.calendar = Calendar(identifier: .gregorian)
    components.timeZone = pickerTimeZone
    components.year = 2000; components.month = 1; components.day = 1
    components.hour = parts[0]; components.minute = parts[1]
    return components.date
}

private func timeString(_ date: Date) -> String {
    var calendar = Calendar(identifier: .gregorian)
    calendar.timeZone = pickerTimeZone
    let parts = calendar.dateComponents([.hour, .minute], from: date)
    return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
}

private struct DateRangePicker: View {
    let startLabel: String
    let endLabel: String
    @Binding var value: String
    let disabled: Bool

    private var dates: (Date, Date) {
        let parts = value.split(separator: "/", omittingEmptySubsequences: false)
        let start = parts.indices.contains(0) ? (parseDate(String(parts[0])) ?? .now) : .now
        let end = parts.indices.contains(1) ? (parseDate(String(parts[1])) ?? start) : start
        return (min(start, end), max(start, end))
    }

    var body: some View {
        VStack(alignment: .leading) {
            DatePicker(startLabel, selection: Binding(
                get: { dates.0 },
                set: { value = "\(pickerDateFormat.format($0))/\(pickerDateFormat.format(max($0, dates.1)))" }
            ), in: pickerMinimum...pickerMaximum, displayedComponents: .date)
            Divider()
            DatePicker(endLabel, selection: Binding(
                get: { dates.1 },
                set: { value = "\(pickerDateFormat.format(min(dates.0, $0)))/\(pickerDateFormat.format($0))" }
            ), in: pickerMinimum...pickerMaximum, displayedComponents: .date)
        }
        .environment(\.timeZone, pickerTimeZone)
        .disabled(disabled)
    }
}

private extension Color {
    init?(hex: String) {
        guard hex.count == 7, hex.first == "#", let value = UInt32(hex.dropFirst(), radix: 16) else { return nil }
        self.init(.sRGB, red: Double((value >> 16) & 255) / 255, green: Double((value >> 8) & 255) / 255, blue: Double(value & 255) / 255, opacity: 1)
    }

    var hex: String {
        let converted = UIColor(self).cgColor.converted(to: CGColorSpace(name: CGColorSpace.sRGB)!, intent: .relativeColorimetric, options: nil)
        guard let components = converted?.components, components.count >= 2 else { return "#000000" }
        let rgba = components.count == 2 ? [components[0], components[0], components[0]] : Array(components.prefix(3))
        let rgb = rgba.map { Int((min(1, max(0, $0)) * 255).rounded()) }
        return String(format: "#%02X%02X%02X", rgb[0], rgb[1], rgb[2])
    }
}
