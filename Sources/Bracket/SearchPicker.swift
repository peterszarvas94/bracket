import SwiftUI

struct SearchPicker<Label: View>: View {
    let node: Element
    let options: [Element]
    let registry: Registry
    @Binding var value: String
    @ViewBuilder let label: () -> Label
    @State private var open = false
    @State private var query = ""
    @Environment(\.isEnabled) private var enabled

    var body: some View {
        Button {
            query = ""
            open = true
        } label: { label() }
        .buttonStyle(.plain)
        .onChange(of: enabled) { if !enabled { open = false } }
        .sheet(isPresented: $open) {
            NavigationStack {
                let filter = query.trimmingCharacters(in: .whitespacesAndNewlines)
                let results = filter.isEmpty ? options : options.filter {
                    $0["label"].range(of: filter, options: [.caseInsensitive, .diacriticInsensitive], locale: .current) != nil
                }
                List(results) { option in
                    let selected = option["value"] == value
                    Button {
                        value = option["value"]
                        open = false
                    } label: {
                        HStack {
                            Text(option["label"]).foregroundStyle(.primary).multilineTextAlignment(.leading)
                            Spacer()
                            if selected { Image(systemName: "checkmark").accessibilityHidden(true) }
                        }
                        .frame(minHeight: 44)
                        .contentShape(Rectangle())
                    }
                    .accessibilityAddTraits(selected ? .isSelected : [])
                    .disabled(registry.properties(option).disabled)
                }
                .overlay {
                    if results.isEmpty {
                        ContentUnavailableView(node["empty-label"].isEmpty ? "No results" : node["empty-label"],
                                               systemImage: "magnifyingglass")
                    }
                }
                .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always),
                            prompt: Text(node["search-label"].isEmpty ? "Search" : node["search-label"]))
                .autocorrectionDisabled()
                .navigationTitle(node["placeholder"])
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(node["cancel-label"].isEmpty ? "Cancel" : node["cancel-label"]) { open = false }
                    }
                }
            }
        }
    }
}
