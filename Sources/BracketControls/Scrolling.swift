import SwiftUI
import Bracket

extension Registry {
    func installScrolling() {
        container(controlsNamespace, "disclosure") { node, context in
            AnyView(Disclosure(node: node, context: context))
        }
        container(controlsNamespace, "accordion") { node, context in
            AnyView(Accordion(node: node, context: context))
        }
        container(controlsNamespace, "scroll") { node, context in
            AnyView(ScrollControl(node: node, context: context))
        }
        container(controlsNamespace, "safe-area") { node, context in
            AnyView(SafeAreaPanel(node: node, context: context))
        }
        container(controlsNamespace, "pager") { node, context in
            AnyView(Pager(node: node, context: context))
        }
        container(controlsNamespace, "carousel") { node, context in
            AnyView(Carousel(node: node, context: context))
        }
        container(controlsNamespace, "refresh") { node, context in
            AnyView(Refresh(node: node, context: context))
        }
    }
}

private struct Disclosure: View {
    let node: Element
    let context: RenderContext
    @State private var open: Bool
    init(node: Element, context: RenderContext) {
        self.node = node
        self.context = context
        _open = State(initialValue: node["open"] == "true")
    }
    var body: some View {
        DisclosureGroup(node["label"], isExpanded: $open) {
            VStack(alignment: .leading) { context.children(node) }
        }.disabled(context.registry.properties(node).disabled)
    }
}

private struct Accordion: View {
    let node: Element
    let context: RenderContext
    @State private var openID: String?
    var body: some View {
        VStack(alignment: .leading) {
            ForEach(node.children.indices, id: \.self) { index in
                let child = node.children[index]
                if context.visible(child) {
                    DisclosureGroup(child["label"], isExpanded: Binding(
                        get: { openID == String(index) },
                        set: { openID = $0 ? String(index) : nil }
                    )) { context.render(child) }.disabled(context.registry.properties(child).disabled)
                }
            }
        }
    }
}

private struct ScrollControl: View {
    let node: Element
    let context: RenderContext
    var body: some View {
        ScrollViewReader { proxy in
            VStack(alignment: .leading, spacing: 8) {
                if !node["scroll-to"].isEmpty {
                    Button(node["scroll-label"].isEmpty ? "Scroll to item" : node["scroll-label"]) {
                        withAnimation { proxy.scrollTo(node["scroll-to"], anchor: .top) }
                    }
                }
                ScrollView(node["axis"] == "horizontal" ? .horizontal : .vertical) {
                    Group {
                        if node["axis"] == "horizontal" {
                            HStack(alignment: .top) { directChildren }
                        } else {
                            VStack(alignment: .leading) { directChildren }
                        }
                    }
                }
                .frame(height: node["axis"] == "horizontal" ? nil : boundedHeight)
            }
        }
    }
    private var boundedHeight: CGFloat { scrollHeight(node["max-height"]) }
    @ViewBuilder private var directChildren: some View {
        ForEach(node.children.indices, id: \.self) { index in
            let child = node.children[index]
            context.render(child).id(child["id"].isEmpty ? "scroll-item-\(index)" : child["id"])
        }
    }
}

private func scrollHeight(_ raw: String, fallback: Double = 320) -> CGFloat {
    guard let value = Double(raw), value.isFinite else { return CGFloat(fallback) }
    return CGFloat(min(max(value, 1), 2048))
}

private struct SafeAreaPanel: View {
    let node: Element
    let context: RenderContext

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 8) {
                ForEach(node.children.indices, id: \.self) { i in
                    if node.children[i]["inset"] != "true" { context.render(node.children[i]) }
                }
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
        .safeAreaInset(edge: node["edge"] == "top" ? .top : .bottom, spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(node.children.indices, id: \.self) { i in
                    if node.children[i]["inset"] == "true" { context.render(node.children[i]) }
                }
            }.frame(maxWidth: .infinity).background(.bar)
        }
        .frame(height: max(scrollHeight(node["max-height"]), 120))
    }
}

private struct Pager: View {
    let node: Element
    let context: RenderContext
    @State private var page = 0
    var body: some View {
        let pages = node.children.filter(context.visible)
        if !pages.isEmpty {
            VStack {
                TabView(selection: $page) {
                    ForEach(pages.indices, id: \.self) { i in context.render(pages[i]).tag(i) }
                }.tabViewStyle(.page(indexDisplayMode: .automatic))
                HStack {
                    Button("Previous") { page = max(0, page - 1) }.disabled(page == 0)
                    Spacer()
                    Text("\(page + 1) of \(pages.count)")
                    Spacer()
                    Button("Next") { page = min(pages.count - 1, page + 1) }
                        .disabled(page >= pages.count - 1)
                }
            }.frame(height: min(max(scrollHeight(node["height"], fallback: 220), 120), 800))
            .onChange(of: pages.count, initial: true) { _, count in page = min(page, count - 1) }
        }
    }
}

private struct Carousel: View {
    let node: Element
    let context: RenderContext
    var body: some View {
        ScrollView(.horizontal) {
            HStack(alignment: .top, spacing: 12) { context.children(node) }.scrollTargetLayout()
        }
        .scrollTargetBehavior(.viewAligned)
    }
}

private struct Refresh: View {
    let node: Element
    let context: RenderContext
    var body: some View {
        ScrollView {
            VStack(alignment: .leading) { context.children(node) }
        }
        .frame(height: max(scrollHeight(node["max-height"]), 120))
        .refreshable {
            if let action = node.children.first(where: { $0.tag == "behavior" }) { context.send(action) }
        }
    }
}
