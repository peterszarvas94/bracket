import SwiftUI
import Bracket

extension Registry {
    func installFeedback() {
        element(controlsNamespace, "rich-text") { node, context in
            var content = AttributedString()
            for child in node.children where child.tag == "text" && context.visible(child) {
                var span = AttributedString(context.registry.properties(child).text)
                if child["weight"] == "bold" { span.inlinePresentationIntent = .stronglyEmphasized }
                content.append(span)
            }
            return AnyView(Text(content))
        }
        element(controlsNamespace, "icon") { node, _ in
            AnyView(Image(systemName: NativeScreen.symbol(node["name"]))
                .accessibilityLabel(node["label"]))
        }
        element(controlsNamespace, "badge") { node, _ in
            AnyView(Text(node.text).font(.caption.weight(.semibold))
                .padding(.horizontal, 9).padding(.vertical, 4)
                .background(Color.accentColor.opacity(0.14), in: Capsule()))
        }
        element(controlsNamespace, "progress") { node, context in
            let value = bounded(context.attribute(node, "value"), fallback: 0, range: 0...1)
            return AnyView(ProgressView(value: value).accessibilityLabel(node["label"].isEmpty ? "Progress" : node["label"]))
        }
        element(controlsNamespace, "spinner") { node, _ in
            AnyView(ProgressView().accessibilityLabel(node["label"].isEmpty ? "Loading" : node["label"]))
        }
        element(controlsNamespace, "gauge") { node, context in
            let value = bounded(context.attribute(node, "value"), fallback: 0, range: 0...100)
            return AnyView(Gauge(value: value, in: 0...100) {
                Text(node["label"])
            } currentValueLabel: {
                Text(value.formatted(.number.precision(.fractionLength(0))))
            })
        }
        element(controlsNamespace, "empty") { node, context in
            AnyView(ContentUnavailableView(node["title"].isEmpty ? node.text : node["title"],
                systemImage: node["icon"].isEmpty ? "tray" : node["icon"],
                description: Text(node["message"])))
        }
        element(controlsNamespace, "notice") { node, _ in
            let problem = node["tone"] == "error"
            let symbol = problem ? "exclamationmark.circle" : "info.circle"
            return AnyView(Label(node.text, systemImage: node["icon"].isEmpty ? symbol : node["icon"])
                .tint(problem ? .red : .accentColor)
                .padding(12).frame(maxWidth: .infinity, alignment: .leading)
                .background((problem ? Color.red : Color.accentColor).opacity(0.12), in: RoundedRectangle(cornerRadius: 12))
                .task(id: node.text) { @MainActor in
                    if node["announce"] == "true" {
                        UIAccessibility.post(notification: .announcement, argument: node.text)
                    }
                })
        }
        element(controlsNamespace, "chart") { node, context in
            let bars = node.children.filter { context.visible($0) }
            return AnyView(VStack(alignment: .leading, spacing: 8) {
                ForEach(bars.indices, id: \.self) { index in
                    let bar = bars[index]
                    let value = bounded(context.attribute(bar, "value"), fallback: 0, range: 0...100)
                    HStack {
                        Text(bar["label"].isEmpty ? bar.text : bar["label"]).frame(width: 76, alignment: .leading)
                        GeometryReader { proxy in
                            RoundedRectangle(cornerRadius: 4).fill(Color.accentColor)
                                .frame(width: proxy.size.width * value / 100, height: 12)
                        }.frame(height: 12)
                        Text("\(Int(value))").monospacedDigit()
                    }.accessibilityElement(children: .ignore)
                        .accessibilityLabel("\(bar["label"].isEmpty ? bar.text : bar["label"]), \(Int(value))")
                }
            }.accessibilityLabel(node["label"]))
        }
    }
}

private func bounded(_ raw: String, fallback: Double, range: ClosedRange<Double>) -> Double {
    guard let value = Double(raw), value.isFinite else { return fallback }
    return min(max(value, range.lowerBound), range.upperBound)
}
