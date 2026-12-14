import SwiftUI
import Bracket
import BracketRuntime
import BracketDatastar

@main
struct Bandcash: App {
    @StateObject private var runtime = Runtime(origin: URL(string: "http://localhost:8787/")!, plugin: Datastar())

    var body: some Scene {
        WindowGroup {
            Group {
                if let doc = runtime.document, let home = doc.children.first?.child("body") {
                    Pages(home: home)
                } else if let error = runtime.error {
                    ContentUnavailableView {
                        Label(error, systemImage: "wifi.slash")
                    } description: {
                        Text("Check the demo server connection.")
                    } actions: {
                        Button("Reconnect") { runtime.navigate() }
                    }
                } else {
                    ProgressView()
                }
            }
            .environmentObject(runtime)
            .tint(Color(uiColor: UIColor { traits in
                traits.userInterfaceStyle == .dark
                    ? UIColor(red: 1, green: 0.72, blue: 0.42, alpha: 1)
                    : UIColor(red: 0.76, green: 0.25, blue: 0.05, alpha: 1)
            }))
            .task(id: runtime.revision) { await runtime.connect() }
        }
    }
}

extension Element {
    var role: String { self["urn:bandcash", "role"] }
    var selected: Bool { self["urn:bandcash", "selected"] == "true" }
    func part(_ role: String) -> Element? { children.first { $0.role == role } }
    func value(_ role: String) -> String { part(role)?.text ?? "" }

    var symbol: String {
        switch role {
        case "dashboard": "square.grid.2x2"
        case "calendar": "calendar"
        case "wallet": "wallet.pass"
        case "payouts": "banknote"
        case "members": "person.2"
        case "music": "music.note"
        case "vehicles": "car"
        case "coins": "creditcard"
        case "filter": "line.3.horizontal.decrease.circle"
        case "sort": "arrow.up.arrow.down"
        case "summary": "chart.pie"
        default: "circle"
        }
    }

    var facts: [Element] { children.filter { $0.role == "fact" } }
    var rows: [Element] { children.first { $0.part("count") != nil }?.child("list")?.children ?? [] }
}

struct Pages: View {
    let home: Element
    @EnvironmentObject private var runtime: Runtime
    @State private var search = ""
    @State private var menu = false

    var body: some View {
        let header = home.child("header")
        let pages = header?.part("drawer")?.children ?? []
        let tabs = home.part("navigation")?.children ?? []
        NavigationStack {
            Group {
                if home.part("facts") != nil {
                    Expenses(home: home)
                } else {
                    Overview(home: home)
                }
            }
            .navigationTitle(home.value("heading"))
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Open menu", systemImage: "line.3.horizontal") { menu = true }
                }
            }
            .safeAreaInset(edge: .bottom, spacing: 0) {
                HStack(spacing: 0) {
                    ForEach(tabs) { link in
                        Button {
                            if !link.selected { runtime.navigate(link) }
                        } label: {
                            VStack(spacing: 4) {
                                Image(systemName: link.symbol).font(.title3)
                                Text(link.text).font(.caption2).lineLimit(1).minimumScaleFactor(0.7)
                            }
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .contentShape(Rectangle())
                        }
                        .foregroundStyle(link.selected ? AnyShapeStyle(.tint) : AnyShapeStyle(.secondary))
                        .accessibilityAddTraits(link.selected ? .isSelected : [])
                    }
                }
                .background(Color(uiColor: .systemBackground))
                .overlay(alignment: .top) { Divider() }
            }
        }
        .sheet(isPresented: $menu, onDismiss: { search = "" }) {
            NavigationStack {
                List(pages.filter { search.isEmpty || $0.text.localizedCaseInsensitiveContains(search) }) { link in
                    Button {
                        menu = false
                        if !link.selected { runtime.navigate(link) }
                    } label: {
                        HStack {
                            Label(link.text, systemImage: link.symbol)
                            Spacer()
                            if link.selected { Image(systemName: "checkmark") }
                        }
                    }
                    .foregroundStyle(.primary)
                }
                .navigationTitle(header?.value("title") ?? "")
                .searchable(text: $search, prompt: "Find a page")
                .toolbar { Button("Done") { menu = false } }
            }
        }
    }
}

private struct Overview: View {
    let home: Element
    @EnvironmentObject private var runtime: Runtime

    var body: some View {
        List {
            ConnectionNotice()
            if let balances = home.part("balances") {
                Section { Facts(items: balances.facts) }
            }
            if let preview = home.part("preview") {
                Facts(items: preview.facts)
            }
            ForEach(home.children.filter { $0.role == "card" }) { card in
                Section {
                    if card.id == "income" {
                        HStack(alignment: .bottom, spacing: 3) {
                            ForEach(card.facts.indices, id: \.self) { i in
                                let month = card.facts[i]
                                VStack {
                                    RoundedRectangle(cornerRadius: 3).fill(.tint)
                                        .frame(height: CGFloat(Int(month["urn:bandcash", "percent"]) ?? 0))
                                    Text(month.children.first?.text ?? "").font(.caption2).minimumScaleFactor(0.6).lineLimit(1)
                                }
                                .accessibilityElement(children: .combine)
                                .accessibilityValue(month.children.last?.text ?? "")
                            }
                        }
                    } else {
                        Facts(items: card.facts)
                    }
                } header: {
                    Button { runtime.navigate(card) } label: {
                        HStack { Text(card.value("heading")); Spacer(); Image(systemName: "chevron.right") }
                    }
                }
            }
        }
        .id(home.value("heading"))
    }
}

struct Facts: View {
    let items: [Element]
    @EnvironmentObject private var runtime: Runtime

    var body: some View {
        ForEach(items.indices, id: \.self) { i in
            let item = items[i]
            if item.press != nil {
                Button { runtime.navigate(item) } label: {
                    HStack { row(item); Image(systemName: "chevron.right").font(.caption) }
                }.foregroundStyle(.primary)
            } else {
                row(item)
            }
        }
    }

    private func row(_ item: Element) -> some View {
        HStack {
            VStack(alignment: .leading) {
                Text(item.children.first?.text ?? "")
                if let detail = item.part("detail") { Text(detail.text).font(.caption).foregroundStyle(.secondary) }
            }
            Spacer()
            VStack(alignment: .trailing) {
                if let status = item.part("status") { Text(status.text).font(.caption).foregroundStyle(.secondary) }
                Text(item.children.last?.text ?? "").monospacedDigit()
            }
        }
    }
}

struct ConnectionNotice: View {
    @EnvironmentObject var runtime: Runtime

    var body: some View {
        if let message = runtime.error {
            HStack {
                Text(message)
                Spacer()
                Button("Reconnect") { runtime.navigate() }
            }
            .font(.subheadline)
        }
    }
}
