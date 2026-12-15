import SwiftUI
import Bracket

public let controlsNamespace = "urn:bracket:controls"

public extension Registry {
    func installControls() {
        element(controlsNamespace, "menu") { node, context in
            let options = node.children.indices.filter { context.visible(node.children[$0]) }
            return AnyView(Menu(node["label"]) {
                ForEach(options, id: \.self) { index in
                    let link = node.children[index]
                    let props = context.registry.properties(link)
                    Button(props.text) { context.send(link) }
                        .disabled(props.disabled)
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
