import SwiftUI
import Bracket

extension Registry {
    func installLayouts() {
        container(controlsNamespace, "grid") { node, context in
            let columns = min(max(Int(node["columns"]) ?? 2, 1), 6)
            let gap = layoutDimension(node["gap"], fallback: 8)
            let children = node.children.filter { context.visible($0) }
            return AnyView(LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: gap), count: columns),
                                     spacing: gap) {
                ForEach(children.indices, id: \.self) { context.render(children[$0]) }
            })
        }
        container(controlsNamespace, "overlay") { node, context in
            let children = node.children.filter { context.visible($0) }
            return AnyView(ZStack(alignment: overlayAlignment(node["alignment"])) {
                ForEach(children.indices, id: \.self) { context.render(children[$0]) }
            })
        }
        container(controlsNamespace, "wrap") { node, context in
            let children = node.children.filter { context.visible($0) }
            return AnyView(LayoutFlow(spacing: layoutDimension(node["gap"], fallback: 8)) {
                ForEach(children.indices, id: \.self) { context.render(children[$0]) }
            })
        }
        container(controlsNamespace, "split") { node, context in
            AnyView(SplitLayout(node: node, context: context))
        }
        container(controlsNamespace, "resizable") { node, context in
            AnyView(ResizableLayout(node: node, context: context))
        }
        container(controlsNamespace, "fieldset") { node, context in
            AnyView(Fieldset(label: node["label"]) { context.children(node) })
        }
        container(controlsNamespace, "glass") { node, context in
            AnyView(GlassLayout { context.children(node) })
        }
    }
}

private func layoutDimension(_ value: String, fallback: CGFloat) -> CGFloat {
    guard let result = Double(value), result.isFinite, (0...128).contains(result) else { return fallback }
    return CGFloat(result)
}

private func overlayAlignment(_ value: String) -> Alignment {
    switch value {
    case "top": .top
    case "bottom": .bottom
    case "leading": .leading
    case "trailing": .trailing
    case "top-leading": .topLeading
    case "top-trailing": .topTrailing
    case "bottom-leading": .bottomLeading
    case "bottom-trailing": .bottomTrailing
    default: .center
    }
}

private struct Fieldset<Content: View>: View {
    let label: String
    @ViewBuilder var content: Content
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if !label.isEmpty { Text(label).font(.headline) }
            content
        }.padding(14).frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(uiColor: .secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 14))
    }
}

private struct GlassLayout<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *) {
            content.padding(14).glassEffect(.regular, in: .rect(cornerRadius: 18))
        } else {
            fallback
        }
        #else
        fallback
        #endif
    }
    private var fallback: some View {
        content.padding(14).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 18))
    }
}

private struct SplitLayout: View {
    let node: Element
    let context: RenderContext
    private var children: [Element] { node.children.filter { context.visible($0) } }
    var body: some View {
        if node["compact"] == "true", children.count == 2 {
            CompactSplitLayout(first: context.render(children[0]), second: context.render(children[1]))
        } else {
            regular
        }
    }

    private var regular: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .top, spacing: 16) {
                ForEach(children.indices, id: \.self) { context.render(children[$0]) }
            }
            VStack(alignment: .leading, spacing: 16) {
                ForEach(children.indices, id: \.self) { context.render(children[$0]) }
            }
        }
    }
}

private struct CompactSplitLayout<First: View, Second: View>: View {
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    let first: First
    let second: Second

    var body: some View {
        ViewThatFits(in: .horizontal) {
            if !dynamicTypeSize.isAccessibilitySize {
                HStack(alignment: .center, spacing: 12) {
                    first
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .layoutPriority(0)
                    second
                        .fixedSize(horizontal: true, vertical: false)
                        .layoutPriority(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            VStack(alignment: .leading, spacing: 8) {
                first.frame(maxWidth: .infinity, alignment: .leading)
                second.frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

private struct ResizableLayout: View {
    let node: Element
    let context: RenderContext
    private var children: [Element] { node.children.filter { context.visible($0) } }
    @State private var fraction: CGFloat = 0.5
    @GestureState private var drag: CGFloat = 0
    var body: some View {
        GeometryReader { proxy in
            let width = min(max(proxy.size.width * fraction + drag, proxy.size.width * 0.25), proxy.size.width * 0.75)
            HStack(spacing: 0) {
                if let first = children.first { context.render(first).frame(width: width) }
                RoundedRectangle(cornerRadius: 2).fill(.secondary.opacity(0.45))
                    .frame(width: 4).frame(maxHeight: .infinity)
                    .frame(width: 44).contentShape(Rectangle())
                    .gesture(DragGesture().updating($drag) { value, state, _ in state = value.translation.width }
                        .onEnded { value in fraction = min(max(fraction + value.translation.width / max(proxy.size.width, 1), 0.25), 0.75) })
                    .accessibilityLabel("Resize panel")
                if children.count > 1 { context.render(children[1]).frame(maxWidth: .infinity) }
            }.frame(maxWidth: .infinity, alignment: .leading)
        }.frame(minHeight: 100)
    }
}

private struct LayoutFlow<Content: View>: View {
    let spacing: CGFloat
    @ViewBuilder var content: Content
    var body: some View { Flow(spacing: spacing) { content } }
}

private struct Flow: Layout {
    let spacing: CGFloat
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let limit = proposal.width?.isFinite == true ? proposal.width! : .infinity
        var x: CGFloat = 0, y: CGFloat = 0, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(ProposedViewSize(width: limit.isFinite ? limit : nil, height: nil))
            if x > 0 && x + spacing + size.width > limit {
                x = 0; y += rowHeight + spacing; rowHeight = 0
            }
            x += size.width + (x == 0 ? 0 : spacing)
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: limit.isFinite ? limit : x, height: y + rowHeight)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, rowHeight: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(ProposedViewSize(width: bounds.width, height: nil))
            if x > bounds.minX && x + spacing + size.width > bounds.maxX {
                x = bounds.minX; y += rowHeight + spacing; rowHeight = 0
            }
            let actualGap = x > bounds.minX ? spacing : 0
            view.place(at: CGPoint(x: x + actualGap, y: y), proposal: ProposedViewSize(width: bounds.width, height: nil))
            x += actualGap + size.width
            rowHeight = max(rowHeight, size.height)
        }
    }
}
