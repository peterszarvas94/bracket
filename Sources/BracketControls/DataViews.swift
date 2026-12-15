import SwiftUI
import Bracket

extension Registry {
    func installDataViews() {
        element(controlsNamespace, "table") { node, context in AnyView(DataTable(node: node, context: context)) }
        element(controlsNamespace, "tree") { node, context in AnyView(DataTree(node: node, context: context)) }
        element(controlsNamespace, "pages") { node, context in AnyView(DataPages(node: node, context: context)) }
        element(controlsNamespace, "reorder") { node, context in AnyView(DataReorder(node: node, context: context)) }
        element(controlsNamespace, "swipe") { node, context in AnyView(DataSwipe(node: node, context: context)) }
        element(controlsNamespace, "sticky-list") { node, context in AnyView(DataSticky(node: node, context: context)) }
    }
}

private func rows(_ node: Element) -> [Element] {
    node.children.flatMap { $0.tag == "items" ? $0.children : [$0] }
        .filter { $0.tag == "item" }
}
private func label(_ node: Element) -> String { node.text.isEmpty ? node["label"] : node.text }
private struct DataTable: View {
    let node: Element; let context: RenderContext
    var body: some View {
        let headings = node.child("headers")?.children ?? node.children.filter { $0.tag == "header" }
        let records = rows(node).filter(context.visible)
        ScrollView(.horizontal) {
            VStack(alignment: .leading, spacing: 0) {
                HStack { ForEach(headings.indices, id: \.self) { i in Text(label(headings[i])).fontWeight(.semibold).frame(width: 120, alignment: .leading) } }.padding(10).background(.quaternary)
                ForEach(records.indices, id: \.self) { r in
                    HStack { ForEach(records[r].children.indices, id: \.self) { c in context.render(records[r].children[c]).frame(width: 120, alignment: .leading) } }.padding(10)
                    Divider()
                }
            }
        }.accessibilityElement(children: .contain)
    }
}
private struct DataTree: View {
    let node: Element; let context: RenderContext
    var body: some View { VStack(alignment: .leading, spacing: 4) { ForEach(node.children.indices, id: \.self) { i in TreeRow(node: node.children[i], context: context, depth: 0) } } }
}
private struct TreeRow: View {
    let node: Element; let context: RenderContext; let depth: Int
    @State private var open = true
    private var titleIndex: Int? { node.tag == "view" ? node.children.firstIndex(where: { $0.tag == "text" }) : nil }
    private var title: Element? { titleIndex.map { node.children[$0] } }
    private var branches: [Element] { node.children.enumerated().filter { $0.offset != titleIndex }.map { $0.element } }
    var body: some View {
        if !context.visible(node) { EmptyView() } else {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 8) {
                if !branches.isEmpty { Button { open.toggle() } label: { Image(systemName: open ? "chevron.down" : "chevron.right") }.buttonStyle(.plain).accessibilityLabel(open ? "Collapse" : "Expand") }
                if let title { context.render(title).frame(maxWidth: .infinity, alignment: .leading) }
                else if node.tag == "text" { context.render(node).frame(maxWidth: .infinity, alignment: .leading) }
                else { Text(label(node)).frame(maxWidth: .infinity, alignment: .leading) }
            }.padding(.leading, CGFloat(min(depth, 12)) * 16)
            if open { ForEach(branches.indices, id: \.self) { i in TreeRow(node: branches[i], context: context, depth: depth + 1) } }
        }
        }
    }
}
private struct DataPages: View {
    let node: Element; let context: RenderContext
    @State private var page = 0
    private var records: [Element] { rows(node).filter(context.visible) }
    private var size: Int { max(1, min(100, Int(node["page-size"]) ?? 4)) }
    private var count: Int { max(1, (records.count + size - 1) / size) }
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(Array(records.enumerated()).filter { $0.offset >= page * size && $0.offset < (page + 1) * size }, id: \.offset) { _, row in context.render(row) }
            HStack {
                Button("Previous") { page = max(0, page - 1) }.disabled(page == 0)
                Text("Page \(page + 1) of \(count)")
                Button("Next") { page = min(count - 1, page + 1) }.disabled(page + 1 >= count)
            }.buttonStyle(.borderless)
        }.onChange(of: count) { _, _ in page = min(page, count - 1) }
    }
}
private struct DataReorder: View {
    let node: Element; let context: RenderContext
    @State private var order: [String] = []
    private var records: [Element] { rows(node).filter(context.visible) }
    private func keys(_ records: [Element]) -> [String] {
        var used = Set<String>()
        return records.enumerated().map { i, row in
            let base = row["key"].isEmpty ? (row["id"].isEmpty ? "index:\(i)" : "id:\(row["id"])") : "key:\(row["key"])"
            var candidate = base
            var suffix = 1
            while used.contains(candidate) {
                candidate = "\(base)#\(suffix)"
                suffix += 1
            }
            used.insert(candidate)
            return candidate
        }
    }
    var body: some View {
        let currentKeys = keys(records)
        let keyed = Dictionary(zip(currentKeys, records), uniquingKeysWith: { first, _ in first })
        let displayKeys = order.filter { keyed[$0] != nil } + currentKeys.filter { !order.contains($0) }
        ScrollView {
        VStack(alignment: .leading) {
            ForEach(Array(displayKeys.enumerated()), id: \.element) { index, id in
                if let row = keyed[id] {
                    HStack { context.render(row); Spacer()
                        Button { shift(id, by: -1) } label: { Image(systemName: "arrow.up") }.disabled(index == 0)
                        Button { shift(id, by: 1) } label: { Image(systemName: "arrow.down") }.disabled(index == displayKeys.count - 1)
                    }.frame(minHeight: 44).draggable(id)
                     .dropDestination(for: String.self) { values, _ in
                         guard let source = values.first, let from = order.firstIndex(of: source),
                               let to = order.firstIndex(of: id) else { return false }
                         order.insert(order.remove(at: from), at: to)
                         return true
                     }
                }
            }
        }
        }.frame(height: min(240, CGFloat(displayKeys.count) * 54))
            .onAppear { if order.isEmpty { order = currentKeys } }
            .onChange(of: currentKeys) { _, value in order = order.filter { value.contains($0) } + value.filter { !order.contains($0) } }
    }
    private func shift(_ id: String, by delta: Int) { var values = order; guard let i = values.firstIndex(of: id) else { return }; let j = i + delta; guard values.indices.contains(j) else { return }; values.swapAt(i, j); order = values }
}
private struct DataSwipe: View {
    let node: Element; let context: RenderContext
    var body: some View {
        let visible = rows(node).filter(context.visible)
        List(visible.indices, id: \.self) { i in
            let row = visible[i]
            let action = row.child("behavior") ?? row.press
            HStack { context.children(row); Spacer() }
                .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                    if let action, !context.registry.properties(row).disabled {
                        Button(row["action-label"].isEmpty ? "Action" : row["action-label"]) { context.send(action) }.tint(.orange)
                    }
                }
        }.listStyle(.plain).frame(height: min(240, CGFloat(visible.count) * 54))
    }
}
private struct DataSticky: View {
    let node: Element; let context: RenderContext
    var body: some View {
        ScrollView {
        LazyVStack(alignment: .leading, pinnedViews: [.sectionHeaders]) {
            ForEach(node.children.indices, id: \.self) { i in
                let section = node.children[i]
                if section.tag == "section" && context.visible(section) {
                    Section {
                        ForEach(section.children.indices, id: \.self) { j in
                            if section.children[j].tag == "item" { context.render(section.children[j]).padding(.vertical, 8) }
                        }
                    } header: {
                        if let title = section.child("section-title") {
                            context.render(title).frame(maxWidth: .infinity, alignment: .leading).padding(8).background(.background)
                        }
                    }
                }
            }
        }
        }.frame(height: 240)
    }
}
