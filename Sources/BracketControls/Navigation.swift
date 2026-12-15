import SwiftUI
import Bracket

extension Registry {
    func installNavigation() {
        element(controlsNamespace, "bar") { node, context in
            AnyView(HStack {
                Text(node["title"]).font(.headline)
                Spacer()
                context.children(node)
            })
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
            guard let url = URL(string: node["href"]), url.scheme == "https",
                  url.host?.isEmpty == false, url.user == nil, url.password == nil else { return AnyView(EmptyView()) }
            return AnyView(Link(node["label"], destination: url))
        }
        element(controlsNamespace, "share") { node, _ in
            AnyView(ShareLink(item: node["text"]) { Text(node["label"]) }.disabled(node["text"].isEmpty))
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
    @State private var selected = 0
    @State private var open = false

    var body: some View {
        let items = node.children.filter { $0.tag == "item" && context.visible($0) }
        let current = items.indices.contains(selected) ? selected : 0
        let choices = ForEach(items.indices, id: \.self) { i in
            let item = items[i]
            Button(item["label"]) {
                selected = i
                open = false
                if let action = item.press { context.send(action) }
            }
            .disabled(context.registry.properties(item).disabled)
            .fontWeight(kind != .breadcrumbs && i == current ? .bold : .regular)
            .accessibilityAddTraits(kind != .breadcrumbs && i == current ? .isSelected : [])
        }
        switch kind {
        case .drawer:
            Button(node["label"]) { open = true }
                .fullScreenCover(isPresented: $open) {
                    HStack(spacing: 0) {
                        ScrollView {
                            VStack(alignment: .leading, spacing: 24) {
                                Button("Close") { open = false }
                                choices
                            }.padding()
                        }.frame(maxWidth: 300).background(.regularMaterial)
                        Color.black.opacity(0.25).onTapGesture { open = false }
                    }.presentationBackground(.clear)
                }
        case .tabs:
            VStack(alignment: .leading, spacing: 12) {
                ScrollView(.horizontal) { HStack(spacing: 20) { choices } }
                if !items.isEmpty { context.children(items[current]) }
            }
        case .breadcrumbs:
            ScrollView(.horizontal) { HStack(spacing: 14) { choices } }
        case .bottom:
            HStack(spacing: 20) { choices }
                .padding().frame(maxWidth: .infinity).background(.bar)
        }
    }
}
