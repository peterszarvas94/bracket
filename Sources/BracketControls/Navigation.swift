import SwiftUI
import Bracket

private func externalURL(_ href: String, mail: Bool = false, phone: Bool = false) -> URL? {
    guard href.rangeOfCharacter(from: .controlCharacters) == nil,
          !href.contains(where: { $0.isWhitespace || $0 == "\\" }),
          let url = URL(string: href), url.user == nil, url.password == nil else { return nil }
    switch url.scheme {
    case "https": return url.host?.isEmpty == false ? url : nil
    case "mailto" where mail, "tel" where phone:
        return !url.path.isEmpty && !url.path.hasPrefix("/") && url.host == nil ? url : nil
    default: return nil
    }
}

extension Registry {
    /// Register only for trusted documents. A custom action name keeps existing markup working.
    public func installExternalLinks(action: String = "open-external", mail: Bool = false, phone: Bool = false) {
        behavior(action) { node in
            guard let url = externalURL(node["href"], mail: mail, phone: phone) else { return }
            Task { @MainActor in UIApplication.shared.open(url) }
        }
    }

    func installNavigation() {
        element(controlsNamespace, "bar") { node, context in
            AnyView(HStack {
                Text(node["title"]).font(.headline)
                Spacer()
                context.children(node)
            })
        }
        container(controlsNamespace, "form-tabs") { node, context in
            AnyView(NavigationItems(kind: .tabs, node: node, context: context))
        }
        for kind in NavigationItems.Kind.allCases {
            element(controlsNamespace, kind.rawValue) { node, context in
                AnyView(NavigationItems(kind: kind, node: node, context: context))
            }
        }
        element(controlsNamespace, "fab") { node, context in
            AnyView(ZStack(alignment: .bottomTrailing) {
                VStack { context.children(node) }.frame(maxWidth: .infinity, minHeight: 64)
                Button { if let action = node.press { context.send(action) } } label: {
                    Label(node["label"], systemImage: "plus")
                }
                .disabled(node.press == nil)
                .buttonStyle(.borderedProminent).buttonBorderShape(.capsule)
                .shadow(radius: 3, y: 2).padding(8)
            })
        }
    }

    func installLinks() {
        element(controlsNamespace, "link") { node, _ in
            guard let url = externalURL(node["href"]) else { return AnyView(EmptyView()) }
            return AnyView(Link(node["label"], destination: url))
        }
        element(controlsNamespace, "share") { node, context in
            if !node["href"].isEmpty {
                AnyView(Button(node["label"].isEmpty ? "Share file" : node["label"]) {
                    context.shareFile(node["href"], node["label"])
                })
            } else {
                AnyView(ShareLink(item: node["text"]) { Text(node["label"]) }.disabled(node["text"].isEmpty))
            }
        }
    }
}

private struct NavigationItems: View {
    enum Kind: String, CaseIterable {
        case tabs, breadcrumbs, drawer, bottom = "bottom-bar"
    }
    let kind: Kind
    let node: Element
    let context: RenderContext
    @State private var selected: Int?
    @State private var open = false

    private func select(_ index: Int, from items: [Element]) {
        guard items.indices.contains(index) else { return }
        let item = items[index]
        guard !context.registry.properties(item).disabled else { return }
        selected = index
        if kind == .tabs { context.drafts.selectTab(context.form, node, item: item) }
        open = false
        if let action = item.press { context.send(action) }
    }

    var body: some View {
        let items = node.children.filter { $0.tag == "item" && context.visible($0) }
        let initial = items.firstIndex { $0["selected"] == "true" } ?? 0
        let saved = kind == .tabs ? context.drafts.activeTab(context.form, node) : nil
        let restored = items.firstIndex { $0["id"] == saved && !context.registry.properties($0).disabled }
        let current = restored ?? selected.flatMap { items.indices.contains($0) ? $0 : nil } ?? initial
        switch kind {
        case .drawer:
            Button(node["label"]) { open = true }
                .sheet(isPresented: $open) {
                    NavigationStack {
                        List(items.indices, id: \.self) { i in
                            let item = items[i]
                            Button(item["label"]) { select(i, from: items) }
                                .disabled(context.registry.properties(item).disabled)
                        }
                        .navigationTitle(node["label"])
                        .toolbar { ToolbarItem(placement: .cancellationAction) {
                            Button { open = false } label: {
                                Image(systemName: "xmark")
                            }
                            .accessibilityLabel(node["label"])
                        } }
                    }
                }
        case .tabs:
            VStack(alignment: .leading, spacing: 12) {
                Picker(node["label"], selection: Binding(
                    get: { current },
                    set: { select($0, from: items) }
                )) {
                    ForEach(items.indices, id: \.self) { i in
                        Text(items[i]["label"]).tag(i)
                            .disabled(context.registry.properties(items[i]).disabled)
                    }
                }
                .pickerStyle(.segmented)
                if !items.isEmpty { context.children(items[current]) }
            }
        case .breadcrumbs:
            ScrollView(.horizontal) {
                HStack(spacing: 14) {
                    ForEach(items.indices, id: \.self) { i in
                        Button(items[i]["label"]) { select(i, from: items) }
                            .disabled(context.registry.properties(items[i]).disabled)
                    }
                }
            }
        case .bottom:
            TabView(selection: Binding(
                get: { current },
                set: { select($0, from: items) }
            )) {
                ForEach(items.indices, id: \.self) { i in
                    VStack {
                        context.children(items[i])
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                    .disabled(context.registry.properties(items[i]).disabled)
                        .tabItem { Text(items[i]["label"]) }
                        .tag(i)
                }
            }
        }
    }
}
