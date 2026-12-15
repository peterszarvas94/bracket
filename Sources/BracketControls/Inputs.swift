import SwiftUI
import Bracket

extension Registry {
    func installInputs() {
        field(controlsNamespace, "slider") { node, value, _ in
            let bounds = inputBounds(node)
            let number = Double(value.wrappedValue).flatMap { $0.isFinite ? $0 : nil } ?? bounds.lowerBound
            VStack(alignment: .leading) {
                Text(node["label"].isEmpty ? node["name"] : node["label"])
                Slider(value: Binding(get: { min(max(number, bounds.lowerBound), bounds.upperBound) }, set: { value.wrappedValue = inputNumber($0) }), in: bounds, step: inputStep(node))
            }
        }
        field(controlsNamespace, "range-slider") { node, value, _ in
            let bounds = inputBounds(node)
            let parts = value.wrappedValue.split(separator: ",").compactMap { part in
                Double(part).flatMap { $0.isFinite ? $0 : nil }
            }
            let first = min(max(parts.first ?? bounds.lowerBound, bounds.lowerBound), bounds.upperBound)
            let second = min(max(parts.count > 1 ? parts[1] : bounds.upperBound, bounds.lowerBound), bounds.upperBound)
            let low = min(first, second)
            let high = max(first, second)
            VStack(alignment: .leading) {
                Text(node["label"].isEmpty ? node["name"] : node["label"])
                Slider(value: Binding(get: { low }, set: { value.wrappedValue = "\(inputNumber(min($0, high))),\(inputNumber(high))" }), in: bounds, step: inputStep(node))
                    .accessibilityLabel("Minimum")
                Slider(value: Binding(get: { high }, set: { value.wrappedValue = "\(inputNumber(low)),\(inputNumber(max($0, low)))" }), in: bounds, step: inputStep(node))
                    .accessibilityLabel("Maximum")
            }
        }
        field(controlsNamespace, "stepper") { node, value, _ in
            let bounds = inputBounds(node)
            let n = Double(value.wrappedValue).flatMap { $0.isFinite ? $0 : nil } ?? bounds.lowerBound
            let current = min(max(n, bounds.lowerBound), bounds.upperBound)
            let label = node["label"].isEmpty ? node["name"] : node["label"]
            Stepper("\(label): \(inputNumber(current))", value: Binding(get: { current }, set: { value.wrappedValue = inputNumber($0) }), in: bounds, step: inputStep(node))
        }
        field(controlsNamespace, "chip") { node, value, _ in
            Toggle(node["label"].isEmpty ? node["name"] : node["label"], isOn: inputBoolean(value))
                .toggleStyle(.button)
        }
        field(controlsNamespace, "tri-state") { node, value, _ in
            Button {
                value.wrappedValue = value.wrappedValue == "on" ? "mixed" : value.wrappedValue == "mixed" ? "off" : "on"
            } label: {
                Label(node["label"].isEmpty ? node["name"] : node["label"], systemImage: value.wrappedValue == "on" ? "checkmark.square.fill" : value.wrappedValue == "mixed" ? "minus.square.fill" : "square")
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(value.wrappedValue == "on" ? .isSelected : [])
        }
        field(controlsNamespace, "toggle-button") { node, value, _ in
            Toggle(node["label"].isEmpty ? node["name"] : node["label"], isOn: inputBoolean(value)).toggleStyle(.button)
        }
        field(controlsNamespace, "search") { node, value, context in
            SearchInput(node: node, context: context, value: value)
        }
    }
}

private func inputBounds(_ node: Element) -> ClosedRange<Double> {
    let limit = 1_000_000.0
    let minValue = (Double(node["min"]).flatMap { $0.isFinite ? $0 : nil } ?? 0).clamped(to: -limit...limit)
    let maxValue = (Double(node["max"]).flatMap { $0.isFinite ? $0 : nil } ?? 100).clamped(to: -limit...limit)
    let lower = min(minValue, maxValue)
    let upper = max(minValue, maxValue)
    return lower < upper ? lower...upper : (lower - 0.5)...(upper + 0.5)
}
private func inputStep(_ node: Element) -> Double {
    let bounds = inputBounds(node)
    let width = bounds.upperBound - bounds.lowerBound
    let step = Double(node["step"]).flatMap { $0.isFinite && $0 > 0 ? $0 : nil } ?? 1
    return min(max(step, width / 1_000_000), width)
}
private func inputNumber(_ value: Double) -> String { value.rounded() == value ? String(Int(value)) : String(value) }
private extension Comparable {
    func clamped(to bounds: ClosedRange<Self>) -> Self { min(max(self, bounds.lowerBound), bounds.upperBound) }
}
private func inputBoolean(_ value: Binding<String>) -> Binding<Bool> {
    Binding(get: { value.wrappedValue == "on" || value.wrappedValue == "true" }, set: { value.wrappedValue = $0 ? "on" : "off" })
}

private struct SearchInput: View {
    let node: Element
    let context: RenderContext
    @Binding var value: String
    @FocusState private var focused: Bool
    private var suggestions: [Element] { node.children.filter { $0.tag == "option" && context.visible($0) && (value.isEmpty || $0["value"].localizedCaseInsensitiveContains(value) || $0["label"].localizedCaseInsensitiveContains(value)) } }
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                TextField(node["placeholder"].isEmpty ? "Search" : node["placeholder"], text: $value).focused($focused)
                    .submitLabel(.search)
                    .onSubmit { submit() }
                if !value.isEmpty {
                    Button(node["clear-label"].isEmpty ? "Clear" : node["clear-label"], systemImage: "xmark.circle.fill") {
                        value = ""
                        if !node["value"].isEmpty { submit() }
                    }.labelStyle(.iconOnly)
                }
            }
            .padding(10)
            .background(.quaternary, in: RoundedRectangle(cornerRadius: 12))
            if node["autocomplete"] == "true" && focused {
                ForEach(suggestions.indices, id: \.self) { i in
                    let option = suggestions[i]
                    Button(option["label"].isEmpty ? option["value"] : option["label"]) { value = option["value"]; focused = false }
                        .buttonStyle(.plain)
                        .disabled(context.registry.properties(option).disabled)
                }
            }
        }
    }
    private func submit() {
        if let action = node.children.first(where: { $0.tag == "behavior" && $0["trigger"] == "submit" }) {
            focused = false
            context.send(action)
        }
    }
}
