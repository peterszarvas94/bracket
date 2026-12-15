import SwiftUI
import Bracket
import UIKit

extension Registry {
    func installInteractions() {
        element(controlsNamespace, "gesture") { node, context in
            let action = node.children.first { $0.tag == "behavior" }
            let active = !context.registry.properties(node).disabled
            let fire: () -> Void = { if active, let action { context.send(action) } }
            return AnyView(VStack(alignment: .leading) { context.children(node) }
                .simultaneousGesture(TapGesture(count: node["trigger"] == "double-tap" ? 2 : 1).onEnded { _ in
                    if node["trigger"] == "tap" || node["trigger"] == "double-tap" { fire() }
                })
                .simultaneousGesture(LongPressGesture().onEnded { _ in
                    if node["trigger"] == "long-press" { fire() }
                })
                .simultaneousGesture(DragGesture(minimumDistance: 28).onEnded { value in
                    guard node["trigger"] == "swipe",
                          abs(value.translation.width) > abs(value.translation.height),
                          abs(value.translation.width) > 48 else { return }
                    fire()
                }))
        }
        element(controlsNamespace, "haptic") { node, context in
            AnyView(Button(node["label"]) {
                guard !context.registry.properties(node).disabled else { return }
                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                if let action = node.children.first { context.send(action) }
            }.disabled(context.registry.properties(node).disabled))
        }
        element(controlsNamespace, "copy") { node, context in
            AnyView(Button(node["label"]) {
                guard !context.registry.properties(node).disabled else { return }
                UIPasteboard.general.string = node["value"]
            }.disabled(context.registry.properties(node).disabled))
        }
        element(controlsNamespace, "shortcut") { node, context in
            AnyView(ShortcutControl(node: node, context: context))
        }
        field(controlsNamespace, "focus") { node, value, _ in
            FocusControl(node: node, value: value)
        }
        element(controlsNamespace, "announce") { node, context in
            AnyView(Button(node["label"]) {
                guard !context.registry.properties(node).disabled else { return }
                UIAccessibility.post(notification: .announcement, argument: node["message"])
            }.disabled(context.registry.properties(node).disabled))
        }
        element(controlsNamespace, "drag-drop") { node, context in
            AnyView(LocalDrop(node: node, content: context.children(node)))
        }
        element(controlsNamespace, "orientation") { node, context in
            AnyView(OrientedContent(preferred: node["preferred"], content: context.children(node)))
        }
        element(controlsNamespace, "motion") { node, context in
            AnyView(MotionContent(content: context.children(node)))
        }
        element(controlsNamespace, "accessibility-focus") { node, context in
            AnyView(AccessibilityTarget(label: node["label"], content: context.children(node)))
        }
    }
}

private struct ShortcutControl: View {
    let node: Element
    let context: RenderContext
    var body: some View {
        Button(node["label"]) { if let action = node.children.first { context.send(action) } }
            .disabled(context.registry.properties(node).disabled)
            .keyboardShortcut(KeyEquivalent(node["key"].first ?? " "),
                              modifiers: node["modifiers"] == "command" ? .command : [])
    }
}

private struct FocusControl: View {
    let node: Element
    @FocusState private var focused: Bool
    @Binding var value: String
    var body: some View {
        VStack(alignment: .leading) {
            Button(node["label"]) { focused = true }
            TextField(node["placeholder"].isEmpty ? node["label"] : node["placeholder"], text: $value)
                .focused($focused)
                .textFieldStyle(.roundedBorder)
        }
    }
}

private struct OrientedContent<Content: View>: View {
    let preferred: String
    let content: Content
    @Environment(\.verticalSizeClass) private var vertical
    @State private var landscape: Bool?
    var body: some View {
        let current = (landscape ?? (vertical == .compact)) ? "landscape" : "portrait"
        VStack(alignment: .leading) {
            if preferred.isEmpty || preferred == current { content }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIDevice.orientationDidChangeNotification)) { _ in
            let orientation = UIDevice.current.orientation
            if orientation.isValidInterfaceOrientation { landscape = orientation.isLandscape }
        }
    }
}

private struct LocalDrop<Content: View>: View {
    let node: Element
    let content: Content
    @State private var dropped = false
    var body: some View {
        VStack(alignment: .leading) {
            content.draggable(node["value"])
            Text(dropped ? "Added: \(node["value"])" : "Drop here")
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(.quaternary, in: RoundedRectangle(cornerRadius: 8))
                .dropDestination(for: String.self) { items, _ in
                    guard items.contains(node["value"]) else { return false }
                    dropped = true
                    return true
                }
        }
    }
}

private struct MotionContent<Content: View>: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let content: Content
    var body: some View {
        content.transaction { transaction in
            if reduceMotion { transaction.animation = nil }
            else if transaction.animation == nil { transaction.animation = .easeInOut(duration: 0.25) }
        }
    }
}

private struct AccessibilityTarget<Content: View>: View {
    @AccessibilityFocusState private var focused: Bool
    let label: String
    let content: Content
    var body: some View {
        VStack(alignment: .leading) {
            Button(label) { focused = true }
            content.accessibilityElement(children: .combine).accessibilityFocused($focused)
        }
    }
}
