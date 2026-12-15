import SwiftUI
import Bracket

private let reader = "urn:example:reader"
private let seafoam = Color(red: 0.53, green: 0.94, blue: 0.86)

@main struct Reading: App {
    let document = try? Document.parse(Data(contentsOf: Bundle.main.url(forResource: "reading", withExtension: "hxml")!))
    let registry = Registry()

    init() {
        registry.element(reader, "title") { node, _ in
            AnyView(Text(node.text).font(.system(.largeTitle, design: .serif).bold())
                .accessibilityAddTraits(.isHeader))
        }
        registry.element(reader, "book") { node, context in
            AnyView(Book(node: node, context: context))
        }
        registry.field(reader, "progress") { node, page, _ in
            let total = max(1, Int(node["pages"]) ?? 1)
            let position = Binding<Double>(get: { min(Double(total), max(0, Double(page.wrappedValue) ?? 0)) },
                                           set: { page.wrappedValue = String(Int($0)) })
            VStack(alignment: .leading, spacing: 0) {
                Slider(value: position, in: 0...Double(total), step: 1) { Text("Page") }
                    .accessibilityValue("Page \(Int(position.wrappedValue)) of \(total)")
                Text("Page \(Int(position.wrappedValue)) of \(total)").font(.caption.monospacedDigit())
            }
            .tint(seafoam)
        }
        registry.field(reader, "favorite") { node, value, _ in
            let saved = value.wrappedValue == "on"
            Button { value.wrappedValue = saved ? "off" : "on" } label: {
                Image(systemName: saved ? "heart.fill" : "heart")
                    .font(.title3).foregroundStyle(saved ? Color.pink : .secondary)
                    .frame(width: 44, height: 44)
            }
            .accessibilityLabel("Favorite \(node["label"])")
            .accessibilityValue(saved ? "On" : "Off")
        }
        registry.element(reader, "journal") { node, context in
            AnyView(VStack(alignment: .leading, spacing: 12) {
                Label(node["label"], systemImage: "pencil.line").font(.title3.bold())
                context.children(node)
            }
            .padding(16).background(Color.teal.opacity(0.09), in: RoundedRectangle(cornerRadius: 22)))
        }
    }

    var body: some Scene {
        WindowGroup {
            if let document {
                ScrollView { HXMLView(document, registry: registry).padding(20) }
                    .tint(Color(uiColor: UIColor { traits in
                        traits.userInterfaceStyle == .dark ? .systemMint : UIColor(red: 0.02, green: 0.41, blue: 0.39, alpha: 1)
                    }))
            }
        }
    }
}

private struct Book: View {
    let node: Element
    let context: RenderContext

    var body: some View {
        let current = !node["label"].isEmpty
        let ocean = LinearGradient(colors: [Color(red: 0.08, green: 0.32, blue: 0.36),
                                             Color(red: 0.04, green: 0.12, blue: 0.23)],
                                   startPoint: .topLeading, endPoint: .bottomTrailing)
        HStack(spacing: 16) {
            if let image = node.child("image") {
                context.render(image).buttonStyle(.plain)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                    .shadow(color: .black.opacity(0.25), radius: 5, y: 4)
                    .accessibilityHint("Toggle publication year")
            }
            VStack(alignment: .leading, spacing: 5) {
                if current {
                    Text(node["label"].uppercased()).font(.caption2.bold()).tracking(1.6).foregroundStyle(seafoam)
                }
                Text(node["title"]).font(.system(current ? .title2 : .title3, design: .serif).bold())
                Text(node["author"]).font(.subheadline).opacity(0.8)
                if let year = node.child("text") { context.render(year) }
                if let progress = node.child(qualified(reader, "progress")) { context.render(progress) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let favorite = node.child(qualified(reader, "favorite")) { context.render(favorite) }
        }
        .foregroundStyle(current ? Color.white : .primary)
        .padding(current ? 18 : 0)
        .background { if current { RoundedRectangle(cornerRadius: 24).fill(ocean) } }
        .padding(.vertical, 5)
    }
}
