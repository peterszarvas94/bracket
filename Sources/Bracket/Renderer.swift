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
    private var containers: Set<String> = []
    private var fields: [String: (Element, Binding<String>, RenderContext) -> AnyView] = [:]
    private var attributes: [String: (String, inout Properties) -> Void] = [:]
    private var actions: [String: (Element) -> Void] = [:]

    public init() {}

    public func snapshot() -> Registry {
        let copy = Registry()
        copy.renderers = renderers
        copy.containers = containers
        copy.fields = fields
        copy.attributes = attributes
        copy.actions = actions
        return copy
    }

    public func element(_ namespace: String, _ name: String, render: @escaping Renderer) {
        let key = qualified(namespace, name)
        precondition(renderers[key] == nil && fields[key] == nil, "Duplicate element: \(key)")
        renderers[key] = render
    }

    /// Like element, but the children participate in the enclosing form.
    public func container(_ namespace: String, _ name: String, render: @escaping Renderer) {
        element(namespace, name, render: render)
        containers.insert(qualified(namespace, name))
    }

    /// Adapt a native control to a named draft value or a plugin-provided binding.
    public func field<Content: View>(_ namespace: String, _ name: String,
                                     @ViewBuilder render: @escaping (Element, Binding<String>, RenderContext) -> Content) {
        let key = qualified(namespace, name)
        precondition(renderers[key] == nil && fields[key] == nil, "Duplicate element: \(key)")
        fields[key] = { node, value, context in AnyView(render(node, value, context)) }
    }

    fileprivate func isField(_ tag: String) -> Bool {
        tag == "text-field" || tag == "picker-field" || tag == "switch" || fields[tag] != nil
    }

    // Bindings and submission must agree on which fields belong to this form.
    fileprivate func inputs(in form: Element, visit: (Element) -> Void) {
        func collect(_ node: Element) {
            switch node.tag {
            case "list", "section-list": node.listRows.forEach(collect)
            case "view", "section-title", "item", "header": node.children.forEach(collect)
            case let tag where containers.contains(tag): node.children.forEach(collect)
            default:
                if !node["name"].isEmpty && (isField(node.tag) || node.tag == "select-single" || node.tag == "select-multiple") {
                    visit(node)
                }
            }
        }
        form.children.forEach(collect)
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
        if node["disabled"] == "true" { result.disabled = true }
        return result
    }

    fileprivate func custom(_ node: Element, _ input: Binding<String>, _ context: RenderContext) -> AnyView? {
        fields[node.tag]?(node, input, context) ?? renderers[node.tag]?(node, context)
    }

    fileprivate func dispatch(_ action: Element, fallback: () -> Void) {
        if let run = actions[action["action"]] { run(action) } else { fallback() }
    }
}

public struct SelectionSnapshot {
    fileprivate var choices: [String: [String: [String: String]]] = [:]
    fileprivate var tabs: [String: [String: String]] = [:]
}

@Observable public final class Drafts {
    private var edits: [String: [String: [String]]] = [:]
    private var hidden: [String: Bool] = [:]
    public init() {}
    private var tabs: [String: [String: String]] = [:]

    public func clear(_ id: String) {
        edits[id] = nil
        tabs[id] = nil
    }

    public func activeTab(_ form: Element?, _ node: Element) -> String? {
        guard let form, form["retain-selection"] == "true" else { return nil }
        return tabs[form["id"]]?[node["id"]]
    }

    public func selectTab(_ form: Element?, _ node: Element, item: Element) {
        guard let form, form["retain-selection"] == "true", !node["id"].isEmpty, !item["id"].isEmpty else { return }
        tabs[form["id"], default: [:]][node["id"]] = item["id"]
    }

    private func retainedForms(_ screen: Element?) -> [Element] {
        screen?.child("body")?.children.filter {
            $0.tag == "form" && !$0["id"].isEmpty && $0["retain-selection"] == "true"
        } ?? []
    }

    public func snapshot(_ screen: Element?, registry: Registry) -> SelectionSnapshot {
        var saved = SelectionSnapshot()
        for form in retainedForms(screen) {
            saved.tabs[form["id"]] = tabs[form["id"]]
            registry.inputs(in: form) { field in
                guard field.tag == "select-multiple" else { return }
                let values = Set(selection(form, field).wrappedValue)
                var options: [String: String] = [:]
                for option in field.children where option.tag == "option" && values.contains(option["value"]) {
                    options[option["value"]] = option["amount"]
                }
                saved.choices[form["id"], default: [:]][field["name"]] = options
            }
        }
        return saved
    }

    public func restore(_ snapshot: SelectionSnapshot, screen: Element?, registry: Registry) {
        for form in retainedForms(screen) {
            tabs[form["id"]] = snapshot.tabs[form["id"]]
            var remaining = Int(form["max-selected"]).flatMap { $0 > 0 ? $0 : nil } ?? Int.max
            registry.inputs(in: form) { field in
                guard field.tag == "select-multiple",
                      let values = snapshot.choices[form["id"]]?[field["name"]] else { return }
                let matched = field.children.filter {
                    $0.tag == "option" && !registry.properties($0).disabled && values[$0["value"]] == $0["amount"]
                }.prefix(remaining)
                edits[form["id"], default: [:]][field["name"]] = matched.map { $0["value"] }
                remaining -= matched.count
            }
        }
    }

    private func clearFeedback(_ form: Element?, name: String) {
        guard let form, form["dismiss-feedback"] == "true" else { return }
        func visit(_ node: Element) {
            let target = node["dismiss-on-edit"]
            if !node["id"].isEmpty && (target == "*" || target == name) { hidden[node["id"]] = true }
            node.children.forEach(visit)
        }
        visit(form)
    }

    /// Whether a form has edits that differ from its current document values.
    public func hasChanges(in form: Element, registry: Registry) -> Bool {
        if form["dirty"] == "true" { return true }
        let values = edits[form["id"]] ?? [:]
        func fields(_ node: Element) -> [Element] {
            (!node["name"].isEmpty ? [node] : []) + node.children.flatMap(fields)
        }
        for field in fields(form) {
            let name = field["name"]
            guard !name.isEmpty else { continue }
            let original: [String]
            if field.tag == "select-single" || field.tag == "select-multiple" {
                original = field.children.filter { $0.tag == "option" && $0["selected"] == "true" }.map { $0["value"] }
            } else {
                original = [field["value"]]
            }
            let current = registry.properties(field).input?.wrappedValue
            if let current, original != [current] { return true }
            if let edited = values[name], edited != original { return true }
        }
        return false
    }

    fileprivate func isHidden(_ node: Element) -> Bool {
        hidden[node["id"]] ?? (node["hide"] == "true")
    }

    // Replacement markup owns visibility within its subtree, not on sibling screens.
    public func resetVisibility(in node: Element) {
        guard !hidden.isEmpty else { return }
        if hidden[node["id"]] != nil { hidden[node["id"]] = nil }
        node.children.forEach(resetVisibility)
    }

    fileprivate func apply(_ action: Element, to node: Element, form: Element?, registry: Registry) {
        switch action["action"] {
        case "show": hidden[node["id"]] = false
        case "hide": hidden[node["id"]] = true
        case "toggle": hidden[node["id"]] = !isHidden(node)
        case "set-value":
            guard let value = action.attributes["new-value"] else { return }
            switch node.tag {
            case "select-single" where !node["name"].isEmpty:
                selection(form, node).wrappedValue = [value]
            case _ where registry.isField(node.tag):
                binding(form, node, registry: registry).wrappedValue = value
            default: break
            }
        case "select-all" where node.tag == "select-multiple":
            selection(form, node).wrappedValue = node.children.filter { $0.tag == "option" }.map { $0["value"] }
        case "unselect-all" where node.tag == "select-single" || node.tag == "select-multiple":
            selection(form, node).wrappedValue = []
        default: break
        }
    }

    public func binding(_ form: Element?, _ field: Element, registry: Registry? = nil) -> Binding<String> {
        if let input = registry?.properties(field).input { return input }
        let key = form?["id"] ?? ""
        let name = field["name"]
        guard !name.isEmpty else { return .constant(field["value"]) }
        return Binding(get: { self.edits[key]?[name]?.first ?? field["value"] },
                       set: {
                           if (self.edits[key]?[name]?.first ?? field["value"]) != $0 {
                               self.clearFeedback(form, name: name)
                           }
                           self.edits[key, default: [:]][name] = [$0]
                       })
    }

    // An empty selection is an edit. Return values in document order, even after a patch.
    fileprivate func selection(_ form: Element?, _ field: Element) -> Binding<[String]> {
        let key = form?["id"] ?? ""
        let name = field["name"]
        guard !name.isEmpty else {
            let selected = field.children.filter { $0.tag == "option" && $0["selected"] == "true" }
                .map { $0["value"] }
            return .constant(field.tag == "select-single" ? Array(selected.prefix(1)) : selected)
        }
        return Binding(get: {
            let edits = self.edits[key]?[name]
            let selected = field.children.filter { option in
                option.tag == "option" && (edits?.contains(option["value"]) ?? (option["selected"] == "true"))
            }.map { $0["value"] }
            return field.tag == "select-single" ? Array(selected.prefix(1)) : selected
        }, set: {
            self.clearFeedback(form, name: name)
            self.edits[key, default: [:]][name] = $0
        })
    }

    public func fields(in form: Element, registry: Registry) -> [URLQueryItem] {
        var result: [URLQueryItem] = []
        registry.inputs(in: form) { node in
            switch node.tag {
            case "select-single", "select-multiple":
                for value in selection(form, node).wrappedValue {
                    result.append(URLQueryItem(name: node["name"], value: value))
                }
            default:
                let value = binding(form, node, registry: registry).wrappedValue
                result.append(URLQueryItem(name: node["name"], value: node.tag == "switch" && value != "on" ? "off" : value))
            }
        }
        return result
    }
}

private struct ListRow: Identifiable {
    let node: Element
    let id: String

    init(index: Int, node: Element) {
        self.node = node
        if node.tag == "item", !node["key"].isEmpty { id = "key:" + node["key"] }
        else if !node["id"].isEmpty { id = "id:" + node["id"] }
        else { id = "index:\(index)" }
    }
}

public struct RenderContext {
    public let registry: Registry
    public let drafts: Drafts
    public fileprivate(set) var switchTint = SwitchTint(color: nil)
    public private(set) var form: Element?
    fileprivate let root: Element
    fileprivate let styles: [Element]
    fileprivate var formFields: [String: Binding<String>] = [:]
    fileprivate let follow: (Element, Element?) -> Void
    public let uploadFile: (String, String, String, Data, String?) async -> Void
    public let shareFile: (String, String) -> Void
    public let downloadPreview: (String, String, Int) async throws -> Data
    fileprivate var inSectionTitle = false
    fileprivate var horizontalRow = false

    public func send(_ action: Element) {
        registry.dispatch(action) {
            switch action["action"] {
            case "show", "hide", "toggle", "set-value", "select-all", "unselect-all":
                let id = action["target"]
                guard !id.isEmpty else { return }
                // A control may live outside the form it edits, even while the form is hidden.
                func visit(_ node: Element, form: Element?) -> Bool {
                    if node["id"] == id {
                        drafts.apply(action, to: node, form: form, registry: registry)
                        return true
                    }
                    let owner = node.tag == "form" ? node : form
                    return node.children.contains { visit($0, form: owner) }
                }
                _ = visit(root, form: nil)
            default: follow(action, form)
            }
        }
    }

    public func render(_ node: Element) -> some View {
        Node(node: node, context: self)
    }

    /// The named control remains the only owner of the value.
    public func binding(_ name: String) -> Binding<String>? {
        formFields[name]
    }

    // A read-only integer total. Only named controls are submitted.
    fileprivate func total(_ node: Element) -> String? {
        guard node.tag == "text" else { return nil }
        if let kind = node.attributes["selection-total"], kind == "count" || kind == "amount" {
            var count: Int64 = 0
            var overflow = false
            if let form {
                registry.inputs(in: form) { field in
                    guard field.tag == "select-multiple" else { return }
                    let selected = Set(drafts.selection(form, field).wrappedValue)
                    for option in field.children where option.tag == "option" &&
                        selected.contains(option["value"]) {
                        let amount = kind == "count" ? 1 : (Int64(option["amount"]) ?? 0)
                        let (next, didOverflow) = count.addingReportingOverflow(amount)
                        count = next
                        overflow = overflow || didOverflow
                    }
                }
            }
            if overflow { return "—" }
            return formattedTotal(count, node)
        }
        guard let terms = node.attributes["sum"] else { return nil }
        var result = Int64(node["initial"]) ?? 0
        for term in terms.split(separator: " ") {
            let subtract = term.first == "-"
            let name = String(subtract ? term.dropFirst() : term)
            let value = Int64(binding(name)?.wrappedValue ?? "") ?? 0
            let (next, overflow) = subtract ? result.subtractingReportingOverflow(value)
                                           : result.addingReportingOverflow(value)
            if overflow { return "—" }
            result = next
        }
        if node["positive-only"] == "true" && result <= 0 { return "" }
        return formattedTotal(result, node)
    }

    private func formattedTotal(_ result: Int64, _ node: Element) -> String {
        let digits = String(result.magnitude)
        var text = result < 0 ? "-" : ""
        for (i, digit) in digits.enumerated() {
            if i > 0 && (digits.count - i) % 3 == 0 { text += node["grouping"] }
            text.append(digit)
        }
        return node["prefix"] + text + node["suffix"]
    }

    /// Hidden markup and ds:show both control visibility.
    public func visible(_ node: Element) -> Bool {
        registry.properties(node).visible && !drafts.isHidden(node)
    }

    public func attribute(_ node: Element, _ name: String) -> String {
        binding(node["urn:bracket:bind", name])?.wrappedValue ?? node[name]
    }

    public func children(_ node: Element) -> some View {
        children(node, horizontal: false)
    }

    public func children(_ node: Element, excludingTopLevel tags: Set<String>) -> some View {
        let next = childContext(node, horizontal: false)
        return ForEach(node.children.indices.filter { !tags.contains(node.children[$0].tag) }, id: \.self) { i in
            Node(node: node.children[i], context: next)
        }
    }

    @ViewBuilder fileprivate func children(_ node: Element, horizontal: Bool) -> some View {
        if node.tag == "list" || node.tag == "section-list" {
            let rows = node.listRows.enumerated().map { ListRow(index: $0.offset, node: $0.element) }
            ForEach(rows) { row in Node(node: row.node, context: self) }
        } else {
            let next = childContext(node, horizontal: horizontal)
            ForEach(node.children.indices, id: \.self) { i in
                Node(node: node.children[i], context: next)
            }
        }
    }

    fileprivate func childContext(_ node: Element, horizontal: Bool) -> RenderContext {
        var next = self
        if node.tag == "form" {
            next.form = node
            next.formFields = [:]
            registry.inputs(in: node) { field in
                if registry.isField(field.tag) {
                    next.formFields[field["name"]] = drafts.binding(node, field, registry: registry)
                }
            }
        }
        next.inSectionTitle = node.tag == "section-title"
        next.horizontalRow = horizontal
        return next
    }
}

public struct HXMLView: View {
    private let node: Element
    private let registry: Registry
    private let follow: (Element, Element?) -> Void
    private let uploadFile: (String, String, String, Data, String?) async -> Void
    private let shareFile: (String, String) -> Void
    private let downloadPreview: (String, String, Int) async throws -> Data
    @State private var localDrafts = Drafts()
    private let drafts: Drafts?
    private let scrollable: Bool
    private let excludedTopLevel: Set<String>

    public init(_ root: Element, registry: Registry = Registry(), drafts: Drafts? = nil,
                 scrollable: Bool = false,
                 excludingTopLevel tags: Set<String> = [],
                 uploadFile: @escaping (String, String, String, Data, String?) async -> Void = { _, _, _, _, _ in },
                 shareFile: @escaping (String, String) -> Void = { _, _ in },
                 downloadPreview: @escaping (String, String, Int) async throws -> Data = { _, _, _ in throw URLError(.unsupportedURL) },
                 follow: @escaping (Element, Element?) -> Void = { _, _ in }) {
        node = root.tag == "doc" ? root.child("screen") ?? root : root
        self.registry = registry
        self.follow = follow
        self.uploadFile = uploadFile
        self.shareFile = shareFile
        self.downloadPreview = downloadPreview
        self.drafts = drafts
        self.scrollable = scrollable
        excludedTopLevel = tags
    }

    public var body: some View {
        let context = RenderContext(registry: registry, drafts: drafts ?? localDrafts, form: nil, root: node,
            styles: node.child("styles")?.children ?? [], follow: follow, uploadFile: uploadFile,
            shareFile: shareFile, downloadPreview: downloadPreview)
        if !excludedTopLevel.isEmpty {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    context.children(node, excludingTopLevel: excludedTopLevel.union(["footer"]))
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .safeAreaInset(edge: .bottom, spacing: 0) {
                if let footer = node.child("footer"),
                   let owner = node.child("body")?.children.first(where: { $0.tag == "form" && $0["id"] == footer["form"] }),
                   context.visible(owner), context.visible(footer) {
                    VStack { context.childContext(owner, horizontal: false).children(footer) }
                        .background(Color(uiColor: .systemBackground))
                }
            }
            .safeAreaInset(edge: .bottom, spacing: 0) {
                if !node["keyboard-dismiss-label"].isEmpty {
                    KeyboardDismissBar(label: node["keyboard-dismiss-label"])
                }
            }
        } else if !scrollable || node.containsBottomBar {
            Node(node: node, context: context)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if let body = node.child("body"), node.plainContainer, body.plainContainer,
                  body.children.contains(where: \.plainList) {
            if context.visible(node) && context.visible(body) {
                List {
                    ForEach(body.children.indices, id: \.self) { i in
                        let child = body.children[i]
                        if child.plainList {
                            if context.visible(child) { context.children(child) }
                        } else { Node(node: child, context: context) }
                    }
                }
                .listStyle(.plain)
                .buttonStyle(.borderless)
            }
        } else {
            ScrollView { Node(node: node, context: context) }
        }
    }
}

private struct KeyboardDismissBar: View {
    let label: String
    @State private var visible = false

    var body: some View {
        VStack(spacing: 0) {
            if visible {
                Divider()
                HStack {
                    Spacer()
                    Button(label) {
                        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                    }
                    .font(.body.weight(.semibold))
                    .frame(minHeight: 44)
                }
                .padding(.horizontal)
                .background(.bar)
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in
            visible = true
        }
        .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
            visible = false
        }
    }
}

private extension Element {
    var containsBottomBar: Bool {
        tag == "bottom-bar" || children.contains(where: \.containsBottomBar)
    }
}

// Only flatten structural containers. Styled or interactive groups must
// keep their own renderer and stay inside their parent's scroll view.
private extension Element {
    var plainContainer: Bool { attributes.keys.allSatisfy { $0 == "id" } && press == nil }
    var plainList: Bool { (tag == "list" || tag == "section-list") && plainContainer }
}

private func dimension(_ value: String?) -> CGFloat? {
    guard let value, let number = Double(value), number.isFinite, (0...2048).contains(number) else { return nil }
    return CGFloat(number)
}

/// Tint just the native switch, leaving other controls in the field alone.
public struct SwitchTint: ViewModifier {
    fileprivate let color: Color?

    @ViewBuilder public func body(content: Content) -> some View {
        if let color { content.tint(color) }
        else { content }
    }
}

private extension View {
    @ViewBuilder func roundedCorners(_ radius: CGFloat) -> some View {
        if radius > 0 { clipShape(RoundedRectangle(cornerRadius: radius)) }
        else { self }
    }
}

// Keep secondary text legible on grouped backgrounds as well as plain pages.
private let secondaryText = Color.primary.opacity(0.7)

private struct FilledField<Content: View>: View {
    let label: String
    let raised: Bool
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            if raised && !label.isEmpty {
                Text(label).font(.footnote.weight(.medium)).foregroundStyle(secondaryText)
                    .accessibilityHidden(true)
            }
            content()
        }
        .font(.body)
        .frame(maxWidth: .infinity, minHeight: 40, alignment: .leading)
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(Color(uiColor: .secondarySystemBackground), in: RoundedRectangle(cornerRadius: 14))
        .contentShape(Rectangle())
    }
}

private struct FilledInput: View {
    let label: String
    let secure: Bool
    let multiline: Bool
    @Binding var value: String
    @FocusState private var focused: Bool

    var body: some View {
        let raised = focused || !value.isEmpty || (!secure && multiline)
        FilledField(label: label, raised: raised) {
            let prompt = Text(raised ? "" : label).foregroundColor(secondaryText)
            Group {
                if secure {
                    SecureField(label, text: $value, prompt: prompt)
                } else if multiline {
                    TextField(label, text: $value, prompt: prompt, axis: .vertical).lineLimit(3...)
                } else {
                    TextField(label, text: $value, prompt: prompt)
                }
            }
            .textFieldStyle(.plain)
            .focused($focused)
            .accessibilityLabel(label)
        }
        .onTapGesture { focused = true }
    }
}

@ViewBuilder private func pickerLabel(_ label: String, _ value: String, _ style: String?) -> some View {
    let chevron = Image(systemName: "chevron.up.chevron.down").font(.footnote.weight(.semibold))
    if style == "filled" {
        FilledField(label: label, raised: !value.isEmpty) {
            HStack {
                Text(value.isEmpty ? label : value).multilineTextAlignment(.leading)
                Spacer()
                chevron
            }
        }
    } else {
        LabeledContent(label) {
            HStack(spacing: 6) { Text(value).multilineTextAlignment(.trailing); chevron }
                .foregroundStyle(secondaryText)
        }
        .frame(maxWidth: .infinity, minHeight: 44)
        .contentShape(Rectangle())
    }
}

private struct Node: View {
    let node: Element
    let context: RenderContext
    @State private var confirming = false
    @Environment(\.displayScale) private var displayScale
    @Environment(\.multilineTextAlignment) private var inheritedAlignment
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var style: [String: String] {
        var result: [String: String] = [:]
        for key in node["style"].split(separator: " ") {
            if let rule = context.styles.first(where: { $0["id"] == key }) {
                result.merge(rule.attributes) { _, new in new }
            }
        }
        return result
    }

    private func color(_ value: String?) -> Color? {
        switch value {
        case "primary": return .primary
        case "secondary": return secondaryText
        case "accent": return .accentColor
        case "surface": return Color(uiColor: .systemBackground)
        case "surfaceVariant": return Color(uiColor: .secondarySystemBackground)
        default: break
        }
        guard let hex = value, hex.count == 7, hex.first == "#", let rgb = UInt64(hex.dropFirst(), radix: 16) else { return nil }
        return Color(red: Double(rgb >> 16) / 255, green: Double(rgb >> 8 & 255) / 255,
                     blue: Double(rgb & 255) / 255)
    }

    var body: some View {
        let props = context.registry.properties(node)
        let rule = style
        let padding = dimension(rule["padding"]) ?? 0
        let radius = dimension(rule["cornerRadius"]) ?? 0
        if props.visible && !context.drafts.isHidden(node) && context.total(node) != "" {
            content(props, rule, fieldContext(rule))
                .disabled(props.disabled || (node["requires-selection"] == "true" && selectionCount() == 0))
                .padding(.horizontal, dimension(rule["paddingHorizontal"]) ?? padding)
                .padding(.vertical, dimension(rule["paddingVertical"]) ?? padding)
                .background(color(rule["backgroundColor"]) ?? .clear)
                .roundedCorners(radius)
                .overlay {
                    if let width = dimension(rule["borderWidth"]), width > 0, let border = color(rule["borderColor"]) {
                        RoundedRectangle(cornerRadius: radius).strokeBorder(border, lineWidth: width)
                            .allowsHitTesting(false)
                    }
                }
        }
    }

    private func fieldContext(_ rule: [String: String]) -> RenderContext {
        var field = context
        field.switchTint = SwitchTint(color: color(rule["switchTintColor"]))
        return field
    }

    @ViewBuilder private func content(_ props: Properties, _ rule: [String: String], _ context: RenderContext) -> some View {
        let name = node["name"].isEmpty ? node["bind"] : node["name"]
        let input = props.input ?? context.binding(name) ?? context.drafts.binding(context.form, node)
        if let custom = context.registry.custom(node, input, context) {
            custom
        } else {
            switch node.tag {
            case "divider":
                Rectangle().fill(Color(uiColor: .separator)).frame(height: 1 / displayScale)
                    .accessibilityHidden(true)
            case "spacer":
                let minimum = dimension(node["min"]) ?? 0
                if context.horizontalRow {
                    Spacer(minLength: minimum)
                } else {
                    Color.clear.frame(height: minimum)
                }
            case "text-field":
                if rule["fieldStyle"] == "filled" {
                    FilledInput(label: node["placeholder"], secure: node["secure"] == "true",
                                multiline: node["multiline"] == "true", value: input)
                        .keyboardType(keyboard)
                } else {
                    Group {
                        if node["secure"] == "true" { SecureField(node["placeholder"], text: input) }
                        else { TextField(node["placeholder"], text: input, axis: node["multiline"] == "true" ? .vertical : .horizontal) }
                    }
                    .textFieldStyle(.roundedBorder)
                    .keyboardType(keyboard)
                }
            case "switch":
                let state = Binding(get: { input.wrappedValue == "on" }, set: { input.wrappedValue = $0 ? "on" : "off" })
                Group {
                    if node["label"].isEmpty { Toggle(node["name"], isOn: state).labelsHidden() }
                    else { Toggle(node["label"], isOn: state) }
                }
                .modifier(context.switchTint)
            case "select-single", "select-multiple":
                choices(rule)
            case "picker-field":
                let options = node.children.filter { $0.tag == "picker-item" && context.visible($0) }
                let picker = Picker(node["placeholder"], selection: input) {
                    ForEach(options) { option in
                        Text(option["label"]).tag(option["value"]).disabled(context.registry.properties(option).disabled)
                    }
                }
                let label = node["placeholder"]
                let value = options.first { $0["value"] == input.wrappedValue }?["label"] ?? input.wrappedValue
                if node["searchable"] == "true" {
                    SearchPicker(node: node, options: options, registry: context.registry, value: input) {
                        pickerLabel(label, value, rule["fieldStyle"])
                    }
                    .accessibilityLabel(label)
                    .accessibilityValue(value)
                } else if rule["fieldStyle"] == "filled" || rule["fieldStyle"] == "row" {
                    Menu {
                        picker.pickerStyle(.inline)
                    } label: {
                        pickerLabel(label, value, rule["fieldStyle"])
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(label)
                    .accessibilityValue(value)
                } else {
                    picker.pickerStyle(.menu).buttonStyle(.borderless)
                }
            case "section-list":
                LazyVStack(alignment: .leading) { context.children(node) }
            case "form", "view", "header", "section-title", "item", "text", "image", "screen", "body", "list":
                if let action = node.press {
                    let button = Button {
                        if action["action"] == "alert" { confirming = true } else { context.send(action) }
                    } label: {
                        label(props, rule)
                            .frame(maxWidth: node.tag == "text" && rule["width"] == "100%" ? .infinity : nil)
                    }
                    .confirmationDialog(action[alertNamespace, "title"], isPresented: $confirming, titleVisibility: .visible) {
                        ForEach(action.children.indices, id: \.self) { i in
                            let option = action.children[i]
                            let cancel = option[alertNamespace, "style"] == "cancel"
                            Button(option[alertNamespace, "label"], role: cancel ? .cancel : nil) {
                                if !cancel { context.send(option) }
                            }
                        }
                    } message: {
                        if !action[alertNamespace, "message"].isEmpty {
                            Text(action[alertNamespace, "message"])
                        }
                    }
                    if node.tag == "text" && rule["buttonStyle"] == "prominent" {
                        let prominent = button.buttonStyle(.borderedProminent).controlSize(.large)
                        if let tint = color(rule["tintColor"]) {
                            prominent.tint(tint)
                        } else {
                            prominent
                        }
                    } else {
                        button
                    }
                } else { label(props, rule) }
            case "behavior", "styles", "style": EmptyView()
            default: Color.clear.frame(height: 0).onAppear { print("Unsupported HXML element: \(node.tag)") }
            }
        }
    }

    private var keyboard: UIKeyboardType {
        switch node["keyboard-type"] {
        case "number-pad": .numberPad
        case "decimal-pad": .decimalPad
        case "phone-pad": .phonePad
        case "email-address": .emailAddress
        case "url": .URL
        default: .default
        }
    }

    private func selectionCount() -> Int {
        guard let form = context.form else { return 0 }
        var count = 0
        context.registry.inputs(in: form) { field in
            if field.tag == "select-multiple" {
                count += context.drafts.selection(form, field).wrappedValue.count
            }
        }
        return count
    }

    private func groupToggle(_ options: [Element], selection: Binding<[String]>, limit: Int, count: Int) -> some View {
        let values = options.filter { !context.registry.properties($0).disabled }.map { $0["value"] }
        let eligible = Set(values)
        let selected = Set(selection.wrappedValue).intersection(eligible)
        let checked = !eligible.isEmpty && selected == eligible
        let mixed = !selected.isEmpty && !checked
        let state = checked ? "on" : mixed ? "mixed" : "off"
        let fallback = checked ? "Checked" : mixed ? "Partially checked" : "Unchecked"
        let stateLabel = node["group-\(state)-label"]
        let title = node["group-label"]
        let subtitle = node["group-subtitle"]
        let toggle = Binding(get: { checked }, set: { on in
            let current = selection.wrappedValue
            if on {
                var existing = Set(current)
                let additions = values.filter { existing.insert($0).inserted }
                guard limit <= 0 || selectionCount() + additions.count <= limit else { return }
                selection.wrappedValue = current + additions
            } else {
                selection.wrappedValue = current.filter { !eligible.contains($0) }
            }
        })
        return Toggle(isOn: toggle) {
            HStack(spacing: 10) {
                Image(systemName: checked ? "checkmark.square.fill" : mixed ? "minus.square.fill" : "square")
                    .foregroundStyle(selected.isEmpty ? secondaryText : Color.accentColor)
                    .accessibilityHidden(true)
                VStack(alignment: .leading) {
                    Text(title).font(.headline)
                    if !subtitle.isEmpty {
                        Text(subtitle).font(.subheadline).foregroundStyle(secondaryText)
                    }
                }
                .multilineTextAlignment(.leading)
            }
            .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
            .contentShape(Rectangle())
        }
        .toggleStyle(.button)
        .accessibilityLabel(subtitle.isEmpty ? title : "\(title), \(subtitle)")
        .accessibilityValue(stateLabel.isEmpty ? fallback : stateLabel)
        .disabled(eligible.isEmpty || (!checked && limit > 0 && count + eligible.count - selected.count > limit))
    }

    @ViewBuilder private func choices(_ rule: [String: String]) -> some View {
        let selection = context.drafts.selection(context.form, node)
        let multiple = node.tag == "select-multiple"
        let options = node.children.filter {
            $0.tag == "option" && context.registry.properties($0).visible && !context.drafts.isHidden($0)
        }
        let selectionLimit = Int(context.form?["max-selected"] ?? "") ?? 0
        let selectedCount = selectionLimit > 0 ? selectionCount() : 0
        let horizontal = rule["flexDirection"] == "row"
        if !multiple && node["allow-deselect"] != "true" && horizontal &&
            options.allSatisfy({ $0.children.count == 1 && $0.child("text") != nil && !context.registry.properties($0).disabled }) {
            Picker(node["name"], selection: Binding<String?>(get: { selection.wrappedValue.first },
                set: { if let value = $0 { selection.wrappedValue = [value] } })) {
                ForEach(options) { option in
                    if let text = option.child("text") {
                        Text(context.binding(text["bind"])?.wrappedValue ?? context.registry.properties(text).text)
                            .tag(Optional(option["value"]))
                    }
                }
            }
            .pickerStyle(.segmented)
        } else {
            let grouped = multiple && !node["group-label"].isEmpty
            let hasDuplicates = grouped && {
                var seen = Set<String>()
                return node.children.contains { option in
                    option.tag == "option" && !seen.insert(option["value"]).inserted
                }
            }()
            let layout = horizontal ? AnyLayout(HStackLayout()) : AnyLayout(VStackLayout(alignment: .leading))
            let rows = layout {
                ForEach(options) { option in
                    let value = option["value"]
                    Toggle(isOn: Binding(get: { selection.wrappedValue.contains(value) }, set: { on in
                        let selected = selection.wrappedValue
                        if on { selection.wrappedValue = multiple ? selected + [value] : [value] }
                        else if multiple || node["allow-deselect"] == "true" {
                            selection.wrappedValue = selected.filter { $0 != value }
                        }
                    })) {
                        HStack(alignment: .center, spacing: 10) {
                            VStack(alignment: .leading) { context.children(option) }
                            if multiple {
                                Spacer(minLength: 0)
                                Image(systemName: selection.wrappedValue.contains(value) ? "checkmark.circle.fill" : "circle")
                                    .font(.body)
                                    .foregroundStyle(selection.wrappedValue.contains(value) ? Color.accentColor : secondaryText)
                                    .accessibilityHidden(true)
                            }
                        }
                        .frame(maxWidth: multiple ? .infinity : nil, minHeight: multiple ? 44 : nil, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .disabled(context.registry.properties(option).disabled ||
                              (multiple && selectionLimit > 0 && selectedCount >= selectionLimit &&
                               !selection.wrappedValue.contains(value)))
                }
            }
            .toggleStyle(.button)
            if grouped {
                VStack(alignment: .leading) {
                    groupToggle(options, selection: selection, limit: selectionLimit, count: selectedCount)
                    rows.padding(.leading, 16)
                }
                .disabled(hasDuplicates)
            } else {
                rows
            }
        }
    }

    @ViewBuilder private func label(_ props: Properties, _ rule: [String: String]) -> some View {
        if node.tag == "image" {
            HXMLImage(source: node["source"], style: rule)
                .id(node["source"])
                .accessibilityLabel(node["id"].isEmpty ? "Image" : node["id"])
                .accessibilityHidden(node.press == nil)
        } else if node.tag == "text" {
            let size = Double(rule["fontSize"] ?? "")
            let role: Font? = switch rule["fontRole"] {
            case "largeTitle": .largeTitle
            case "title": .title
            case "headline": .headline
            case "subheadline": .subheadline
            case "footnote": .footnote
            case "caption": .caption
            default: nil
            }
            let weight: Font.Weight? = switch rule["fontWeight"] {
            case "bold": .bold
            case "semibold": .semibold
            case "medium": .medium
            default: nil
            }
            let design: Font.Design? = switch rule["fontFamily"] {
            case "serif": .serif
            case "monospace": .monospaced
            default: nil
            }
            let wide = horizontalSizeClass == .regular && !node["wide-text"].isEmpty
            let label = wide ? node["wide-text"] : props.text
            Text(context.total(node) ?? context.binding(node["bind"])?.wrappedValue ?? label)
                .font(role ?? size.map { .system(size: CGFloat($0)) } ?? .body)
                .fontWeight(weight)
                .foregroundColor(node["requires-selection"] == "true" && selectionCount() == 0 ? .primary : color(rule["color"]))
                .multilineTextAlignment(textAlignment(rule["textAlign"]))
                .lineLimit(positiveLineCount(rule["numberOfLines"]))
                .minimumScaleFactor(rule["numberOfLines"] == "1" ? 0.75 : 1)
                .fontDesign(design)
                .frame(minWidth: dimension(rule["minWidth"]))
                .accessibilityAddTraits(context.inSectionTitle && node.press == nil ? .isHeader : [])
        } else if rule["flexDirection"] == "row" {
            HStack(alignment: verticalAlignment(rule), spacing: dimension(rule["gap"])) {
                context.children(node, horizontal: true)
            }
        } else if node.tag == "list" {
            LazyVStack(alignment: .leading) { context.children(node) }
        } else {
            VStack(alignment: crossAlignment(rule), spacing: dimension(rule["gap"]) ?? 12) { context.children(node) }
        }
    }

    private func crossAlignment(_ rule: [String: String]) -> HorizontalAlignment {
        switch rule["alignItems"] { case "center": .center; case "end": .trailing; default: .leading }
    }
    private func verticalAlignment(_ rule: [String: String]) -> VerticalAlignment {
        switch rule["alignItems"] { case "start": .top; case "end": .bottom; default: .center }
    }
    private func textAlignment(_ value: String?) -> TextAlignment {
        switch value { case "start": .leading; case "center": .center; case "end": .trailing; default: inheritedAlignment }
    }
    private func positiveLineCount(_ value: String?) -> Int? {
        guard let value, let count = Int(value), count > 0 else { return nil }
        return count
    }
}
