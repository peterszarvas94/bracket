import SwiftUI
import Bracket

public let controlsNamespace = "urn:bracket:controls"

public extension Registry {
    func installControls() {
        element(controlsNamespace, "menu") { node, context in
            AnyView(Menu(node["label"]) {
                ForEach(node.children.indices, id: \.self) { index in
                    let link = node.children[index]
                    Button(link.text) { context.send(link) }
                }
            })
        }
        element(controlsNamespace, "sheet") { node, context in
            AnyView(Sheet(node: node, context: context))
        }
    }
}

private struct Sheet: View {
    let node: Element
    let context: RenderContext
    @State private var open = false
    var body: some View {
        Button(node["label"]) { open = true }
            .sheet(isPresented: $open) {
                ScrollView { VStack { context.children(node) }.padding() }
                    .presentationDetents([.medium, .large])
            }
    }
}
