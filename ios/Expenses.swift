import SwiftUI
import Bracket
import BracketRuntime

private enum Panel: Identifiable {
    case details(String), summary, create(String)

    var id: String {
        switch self {
        case .details(let id), .create(let id): id
        case .summary: "summary"
        }
    }
}

struct Expenses: View {
    let home: Element
    @EnvironmentObject private var runtime: Runtime
    @State private var panel: Panel?

    private var presented: Binding<Panel?> {
        Binding(get: {
            if let screen = runtime.screen, screen.role == "sheet" { return .create(screen.id) }
            return panel
        }, set: { value in
            if value == nil && runtime.screen?.role == "sheet" { runtime.back() }
            panel = value
        })
    }

    var body: some View {
        let entries = home.children.first { $0.part("count") != nil }
        let facts = home.part("facts")?.facts ?? []
        List {
            RuntimeNotice(runtime)
            if let total = facts.first {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(total.children.first?.text ?? "").foregroundStyle(.secondary)
                        Text(total.children.last?.text ?? "").font(.largeTitle.bold()).monospacedDigit()
                    }
                    .padding(.vertical, 4)
                    Facts(items: Array(facts.dropFirst()))
                }
                .listRowBackground(BandcashTheme.surface)
            }
            Section {
                if let empty = entries?.part("muted") { Text(empty.text).foregroundStyle(.secondary) }
                ForEach(home.rows) { row in
                    Button { panel = .details(row.id) } label: { ExpenseRow(row: row) }
                        .buttonStyle(.plain)
                }
            } header: {
                HStack {
                    Text(home.child("header")?.value("title") ?? "")
                    Spacer()
                    if let count = entries?.part("count") {
                        Text(runtime.registry.properties(count).text)
                    }
                }
            }
            .listRowBackground(BandcashTheme.surface)
        }
        .bandcashPage()
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    ForEach(home.part("tools")?.children ?? [], id: \.role) { tool in
                        if tool.role == "summary" {
                            Button(tool.text, systemImage: tool.symbol) { panel = .summary }
                        } else {
                            Section(tool.children.first?.text ?? "") {
                                ForEach(tool.children.dropFirst()) { option in
                                    Button {
                                        if !option.selected { runtime.navigate(option) }
                                    } label: {
                                        if option.selected { Label(option.text, systemImage: "checkmark") }
                                        else { Text(option.text) }
                                    }
                                }
                            }
                        }
                    }
                } label: { Label("Filters and sort", systemImage: "line.3.horizontal.decrease.circle") }
            }
            ToolbarItem(placement: .topBarTrailing) {
                if let add = home.part("fab") {
                    Button(add.text, systemImage: "plus") {
                        runtime.follow(add)
                    }
                }
            }
        }
        .sheet(item: presented) { item in
            NavigationStack {
                switch item {
                case .summary:
                    Summary()
                case .details(let id):
                    Detail(id: id)
                case .create(let id):
                    ExpenseForm(id: id)
                }
            }
            .presentationDetents([.medium, .large])
            .interactiveDismissDisabled(runtime.saving)
        }
    }
}

private struct ExpenseRow: View {
    let row: Element
    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(alignment: .firstTextBaseline) {
                Text(row.value("headline")).font(.headline)
                Spacer()
                Text(row.value("amount")).monospacedDigit().layoutPriority(1)
            }
            HStack {
                Text("\(row.value("date")) · \(row.value("wallet"))").foregroundStyle(.secondary)
                Spacer()
                Status(row: row).layoutPriority(1)
            }
            .font(.caption)
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }
}

private struct Status: View {
    let row: Element
    var body: some View {
        let tone = row.part("status")?["urn:bandcash", "tone"] ?? ""
        let paid = tone == "paid"
        let partial = tone == "partial"
        HStack(spacing: 4) {
            Image(systemName: paid ? "checkmark.circle.fill" : partial ? "circle.lefthalf.filled" : "circle")
                .foregroundStyle(paid ? BandcashTheme.paid : partial ? BandcashTheme.partial : Color.secondary)
                .accessibilityHidden(true)
            Text(row.value("status")).foregroundStyle(.secondary)
        }
    }
}

private struct Summary: View {
    @EnvironmentObject var runtime: Runtime
    @Environment(\.dismiss) var dismiss

    var body: some View {
        let home = runtime.document?.children.first?.child("body")
        List { Facts(items: home?.part("facts")?.facts ?? []).listRowBackground(BandcashTheme.surface) }
            .bandcashPage()
            .navigationTitle(home?.part("tools")?.value("summary") ?? "")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("Done") { dismiss() } }
    }
}

private struct Detail: View {
    let id: String
    @EnvironmentObject var runtime: Runtime
    @Environment(\.dismiss) var dismiss

    var body: some View {
        let row = runtime.document?.children.first?.child("body")?.rows.first { $0.id == id }
        Group {
            if let row {
                List {
                    RuntimeNotice(runtime)
                    Section {
                        Text(row.value("amount")).font(.largeTitle.bold())
                        Status(row: row)
                    } header: { Text(row.value("reference")) }
                    .listRowBackground(BandcashTheme.surface)
                    Section {
                        LabeledContent("Date", value: row.value("date"))
                        LabeledContent("Wallet", value: row.value("wallet"))
                        if let paid = row.part("progress") { LabeledContent("Paid", value: paid.text) }
                        if let date = row.part("paid-at") { LabeledContent("Paid on", value: date.text) }
                    }
                    .listRowBackground(BandcashTheme.surface)
                    if let action = row.part("action") {
                        HXMLView(action, registry: runtime.registry, follow: runtime.follow)
                            .bandcashPrimaryButton()
                            .listRowBackground(BandcashTheme.surface)
                            .disabled(runtime.saving || runtime.loading)
                    }
                }
                .bandcashPage()
                .navigationTitle(row.value("headline"))
                .toolbar { Button("Done") { dismiss() } }
            } else {
                ProgressView().onAppear { dismiss() }
            }
        }
    }
}
