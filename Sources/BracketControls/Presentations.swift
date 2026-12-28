import SwiftUI
import Bracket

extension Registry {
    func installPresentations() {
        element(controlsNamespace, "submenu") { node, context in
            AnyView(NestedMenu(node: node, context: context))
        }
        element(controlsNamespace, "context-menu") { node, context in
            AnyView(
                Text(node["label"]).padding(10).contentShape(Rectangle()).contextMenu {
                    ForEach(node.children.indices.filter { context.visible(node.children[$0]) }, id: \.self) { i in
                        MenuAction(node: node.children[i], context: context)
                    }
                }
            )
        }
        element(controlsNamespace, "popover") { node, context in AnyView(Presentation(node: node, context: context, kind: .popover)) }
        element(controlsNamespace, "dialog") { node, context in AnyView(Presentation(node: node, context: context, kind: .dialog)) }
        element(controlsNamespace, "full-screen") { node, context in AnyView(Presentation(node: node, context: context, kind: .fullScreen)) }
        element(controlsNamespace, "tooltip") { node, context in AnyView(Tooltip(node: node, context: context)) }
        element(controlsNamespace, "snackbar") { node, context in AnyView(Snackbar(node: node, context: context)) }
        element(controlsNamespace, "inspector") { node, context in AnyView(Inspector(node: node, context: context)) }
    }
}

struct MenuAction: View {
    let node: Element
    let context: RenderContext
    var body: some View {
        if node.tag == qualified(controlsNamespace, "submenu") {
            NestedMenu(node: node, context: context)
                .disabled(context.registry.properties(node).disabled)
        } else {
            let props = context.registry.properties(node)
            Button(props.text) { context.send(node) }.disabled(props.disabled)
        }
    }
}

private struct NestedMenu: View {
    let node: Element
    let context: RenderContext
    var body: some View {
        Menu(node["label"]) {
            ForEach(node.children.indices.filter { context.visible(node.children[$0]) }, id: \.self) { i in
                MenuAction(node: node.children[i], context: context)
            }
        }.disabled(context.registry.properties(node).disabled)
    }
}

private struct Presentation: View {
    enum Kind { case popover, dialog, fullScreen }
    let node: Element
    let context: RenderContext
    let kind: Kind
    @State private var open = false
    var body: some View {
        Button(node["label"]) { open = true }
            .modifier(PresentationModifier(open: $open, kind: kind) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        if !node["title"].isEmpty { Text(node["title"]).font(.headline) }
                        context.children(node)
                        Button(node["close-label"].isEmpty ? "Done" : node["close-label"]) { open = false }
                    }.padding().frame(minWidth: 240)
                }
            })
    }
}

private struct PresentationModifier<Panel: View>: ViewModifier {
    @Binding var open: Bool
    let kind: Presentation.Kind
    @ViewBuilder let content: () -> Panel
    @ViewBuilder func body(content base: Content) -> some View {
        switch kind {
        case .popover: base.popover(isPresented: $open) { content() }
        case .dialog: base.sheet(isPresented: $open) { content() }
        case .fullScreen: base.fullScreenCover(isPresented: $open) { content() }
        }
    }
}

private struct Tooltip: View {
    let node: Element
    let context: RenderContext
    @State private var open = false
    var body: some View {
        Button(node["label"]) { open = true }
            .popover(isPresented: $open) {
                Text(node["message"]).padding()
                    .onTapGesture { open = false }
                    .presentationCompactAdaptation(.popover)
            }
    }
}

private struct Inspector: View {
    let node: Element
    let context: RenderContext
    @State private var open = false
    @Environment(\.horizontalSizeClass) private var width
    @ScaledMetric private var buttonHeight: CGFloat = 44
    var body: some View {
        Button(node["label"].isEmpty ? "Show details" : node["label"]) { open = true }
            .inspector(isPresented: $open) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        context.children(node)
                        Button(node["close-label"].isEmpty ? "Done" : node["close-label"]) { open = false }
                    }.padding()
                }.presentationDetents([.medium, .large])
            }
            // The inspector's hosting controller otherwise claims a full screen in a scroll view.
            .frame(height: open && width == .regular ? 320 : buttonHeight)
    }
}

private struct PopupMessage: Equatable {
    let id: String
    let text: String
}

private struct PopupPreference: PreferenceKey {
    static var defaultValue: PopupMessage? { nil }
    static func reduce(value: inout PopupMessage?, nextValue: () -> PopupMessage?) {
        value = nextValue() ?? value
    }
}

struct PopupHost: ViewModifier {
    @State private var message: PopupMessage?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver

    func body(content: Content) -> some View {
        content
            .onPreferenceChange(PopupPreference.self) { message = $0 }
            .overlay(alignment: .bottom) {
                if let message {
                    Text(message.text)
                        .font(.subheadline.weight(.medium))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 14)
                        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 24))
                        .shadow(color: .black.opacity(0.16), radius: 8, y: 3)
                        .onTapGesture { self.message = nil }
                        .padding(.horizontal, 24)
                        .padding(.bottom, 76)
                        .transition(reduceMotion ? .opacity : .move(edge: .bottom).combined(with: .opacity))
                        .task(id: message) {
                            UIAccessibility.post(notification: .announcement, argument: message.text)
                            try? await Task.sleep(for: .seconds(voiceOver ? 8 : 4))
                            if !Task.isCancelled && self.message == message { self.message = nil }
                        }
                }
            }
            .animation(.easeOut(duration: 0.2), value: message)
    }
}

private struct Snackbar: View {
    let node: Element
    let context: RenderContext
    @State private var shown = true
    var body: some View {
        if node["popup"] == "true" {
            Color.clear.frame(width: 0, height: 0)
                .preference(key: PopupPreference.self, value: PopupMessage(id: node.id, text: node["message"]))
        } else if shown {
            HStack {
                Text(node["message"])
                Spacer()
                Button(node["action-label"].isEmpty ? "Dismiss" : node["action-label"]) {
                    if let action = node.children.first(where: { context.visible($0) && !context.registry.properties($0).disabled }) {
                        context.send(action)
                    }
                    shown = false
                }
            }.padding().background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
        }
    }
}
