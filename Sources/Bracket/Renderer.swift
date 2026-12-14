import SwiftUI

public struct Properties {
    public var text: String
    public var visible = true
    public var disabled = false
    public var input: Binding<String>?
}

public final class Registry {
    public typealias Renderer = (Element, RenderContext) -> AnyView
    private var renderers: [String: Renderer] = [:]
    private var attributes: [String: (String, inout Properties) -> Void] = [:]
    private var actions: [String: (Element) -> Void] = [:]

    public init() {}

    public func element(_ namespace: String, _ name: String, render: @escaping Renderer) {
        let key = qualified(namespace, name)
        precondition(renderers[key] == nil, "Duplicate element: \(key)")
        renderers[key] = render
    }

    public func attribute(_ namespace: String, _ name: String,
                          apply: @escaping (String, inout Properties) -> Void) {
        let key = qualified(namespace, name)
        precondition(attributes[key] == nil, "Duplicate attribute: \(key)")
        attributes[key] = apply
    }

    public func behavior(_ action: String, run: @escaping (Element) -> Void) {
        precondition(actions[action] == nil, "Duplicate behavior: \(action)")
        actions[action] = run
    }

    public func properties(_ node: Element) -> Properties {
        var result = Properties(text: node.text)
        for (key, value) in node.attributes { attributes[key]?(value, &result) }
        return result
    }

    fileprivate func custom(_ node: Element, _ context: RenderContext) -> AnyView? {
        renderers[node.tag]?(node, context)
    }

    fileprivate func dispatch(_ action: Element, fallback: () -> Void) {
        if let run = actions[action["action"]] { run(action) } else { fallback() }
    }
}

@Observable public final class Drafts {
    private var edits: [String: [String: String]] = [:]
    public init() {}
    public func clear(_ id: String) { edits[id] = nil }
    public func binding(_ form: Element?, _ field: Element) -> Binding<String> {
        let key = form?["id"] ?? ""
        let name = field["name"]
        return Binding(get: { self.edits[key]?[name] ?? field["value"] },
                       set: { self.edits[key, default: [:]][name] = $0 })
    }
}

public struct RenderContext {
    public let registry: Registry
    public let drafts: Drafts
    public let form: Element?
    fileprivate let styles: [Element]
    fileprivate let follow: (Element, Element?) -> Void

    public func send(_ action: Element) {
        registry.dispatch(action) { follow(action, form) }
    }

    public func render(_ node: Element) -> some View {
        Node(node: node, context: self)
    }

    public func children(_ node: Element) -> some View {
        let next = node.tag == "form" ? RenderContext(registry: registry, drafts: drafts,
            form: node, styles: styles, follow: follow) : self
        return ForEach(node.children.indices, id: \.self) { i in
            Node(node: node.children[i], context: next)
        }
    }
}

public struct HXMLView: View {
    private let node: Element
    private let registry: Registry
    private let follow: (Element, Element?) -> Void
    @State private var localDrafts = Drafts()
    private let drafts: Drafts?

    public init(_ root: Element, registry: Registry = Registry(), drafts: Drafts? = nil,
                follow: @escaping (Element, Element?) -> Void = { _, _ in }) {
        node = root.tag == "doc" ? root.child("screen") ?? root : root
        self.registry = registry
        self.follow = follow
        self.drafts = drafts
    }

    public var body: some View {
        Node(node: node, context: RenderContext(registry: registry, drafts: drafts ?? localDrafts, form: nil,
            styles: node.child("styles")?.children ?? [], follow: follow))
    }
}

private struct Node: View {
    let node: Element
    let context: RenderContext
    @State private var confirming = false

    private var style: [String: String] {
        var result: [String: String] = [:]
        for key in node["style"].split(separator: " ") {
            if let rule = context.styles.first(where: { $0["id"] == key }) {
                result.merge(rule.attributes) { _, new in new }
            }
        }
        return result
    }

    private func color(_ hex: String?) -> Color? {
        guard let hex, hex.count == 7, hex.first == "#", let rgb = UInt64(hex.dropFirst(), radix: 16) else { return nil }
        return Color(red: Double(rgb >> 16) / 255, green: Double(rgb >> 8 & 255) / 255,
                     blue: Double(rgb & 255) / 255)
    }

    var body: some View {
        let props = context.registry.properties(node)
        let rule = style
        if props.visible {
            content(props, rule)
                .disabled(props.disabled)
                .padding(CGFloat(Double(rule["padding"] ?? "") ?? 0))
                .background(color(rule["backgroundColor"]) ?? .clear)
        }
    }

    @ViewBuilder private func content(_ props: Properties, _ rule: [String: String]) -> some View {
        let input = props.input ?? context.drafts.binding(context.form, node)
        if let custom = context.registry.custom(node, context) {
            custom
        } else {
            switch node.tag {
            case "text-field":
                TextField(node["placeholder"], text: input)
                    .textFieldStyle(.roundedBorder)
                    .keyboardType(node["keyboard-type"] == "number-pad" ? .numberPad : .default)
            case "picker-field":
                Picker(node["placeholder"], selection: input) {
                    ForEach(node.children) { option in Text(option["label"]).tag(option["value"]) }
                }
                .pickerStyle(.menu)
                .buttonStyle(.borderless)
            case "form", "view", "header", "item", "text", "screen", "body", "list":
                if let action = node.press {
                    Button {
                        if action["action"] == "alert" { confirming = true } else { context.send(action) }
                    } label: { label(props, rule) }
                    .confirmationDialog(action[alertNamespace, "title"], isPresented: $confirming, titleVisibility: .visible) {
                        ForEach(action.children.indices, id: \.self) { i in
                            let option = action.children[i]
                            let cancel = option[alertNamespace, "style"] == "cancel"
                            Button(option[alertNamespace, "label"], role: cancel ? .cancel : nil) {
                                if !cancel { context.send(option) }
                            }
                        }
                    } message: { Text(action[alertNamespace, "message"]) }
                } else { label(props, rule) }
            case "behavior", "styles", "style": EmptyView()
            default: Color.clear.frame(height: 0).onAppear { print("Unsupported HXML element: \(node.tag)") }
            }
        }
    }

    @ViewBuilder private func label(_ props: Properties, _ rule: [String: String]) -> some View {
        if node.tag == "text" {
            let size = Double(rule["fontSize"] ?? "")
            Text(props.text)
                .font(size.map { .system(size: CGFloat($0)) } ?? .body)
                .fontWeight(rule["fontWeight"] == "bold" ? .bold : nil)
                .foregroundColor(color(rule["color"]))
        } else if rule["flexDirection"] == "row" {
            HStack { context.children(node) }
        } else if node.tag == "list" {
            LazyVStack(alignment: .leading) { context.children(node) }
        } else {
            VStack(alignment: .leading, spacing: 12) { context.children(node) }
        }
    }
}
