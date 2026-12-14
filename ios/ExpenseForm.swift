import SwiftUI
import Bracket
import BracketRuntime

struct ExpenseForm: View {
    let id: String
    @EnvironmentObject private var runtime: Runtime
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let screen = runtime.document?.body(id)
        let form = screen?.child("form")
        // A grouped Form makes the whole HXML subtree one tappable picker row.
        ScrollView {
            VStack(alignment: .leading) {
                RuntimeNotice(runtime)
                if let form {
                    HXMLView(form, registry: runtime.registry, drafts: runtime.drafts, follow: runtime.follow)
                        .disabled(runtime.loading)
                        .buttonStyle(.bordered)
                }
            }
            .padding()
        }
        .bandcashPage()
        .onChange(of: runtime.stack) { _, stack in if stack.isEmpty { dismiss() } }
        .onDisappear { if runtime.stack.last == id { runtime.back() } }
        .disabled(runtime.saving)
        .navigationTitle(screen?.child("header")?.value("title") ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Cancel") { dismiss() }.disabled(runtime.saving)
            }
        }
    }
}
