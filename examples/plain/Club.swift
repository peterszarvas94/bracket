import SwiftUI
import Bracket
import BracketControls
import BracketRuntime

private let books = "urn:example:shelf"

private extension Registry {
    func installClub(omitFeatured: Bool) {
        element(books, "bar") { node, context in
            AnyView(HStack {
                if let title = node.child("text") { context.render(title).accessibilityAddTraits(.isHeader) }
                Spacer()
                if let menu = node.child(qualified(controlsNamespace, "menu")) {
                    context.render(menu).buttonStyle(.bordered).buttonBorderShape(.capsule)
                }
            })
        }
        if !omitFeatured {
            element(books, "featured") { node, context in
                AnyView(Spotlight(node: node, context: context))
            }
        }
        element(books, "meeting") { node, context in
            AnyView(HStack(spacing: 12) {
                VStack(spacing: 0) {
                    Text(node["month"].uppercased()).font(.caption2.bold())
                    Text(node["day"]).font(.title2.bold())
                }
                .frame(width: 52, height: 56).foregroundStyle(.white)
                .background(.indigo, in: RoundedRectangle(cornerRadius: 14))
                VStack(alignment: .leading, spacing: 4) {
                    Text(node["time"]).font(.subheadline.bold())
                    Text(node["place"]).font(.subheadline).foregroundStyle(.secondary)
                }
                Spacer(minLength: 0)
                context.children(node)
            }
            .font(.subheadline.bold()).padding(.vertical, 8))
        }
        element(books, "prompt") { node, context in
            AnyView(VStack(alignment: .leading, spacing: 8) {
                Label(node["label"], systemImage: "bubble.left.and.bubble.right.fill")
                    .font(.subheadline.bold()).foregroundStyle(.tint)
                context.children(node)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(20).background(.indigo.opacity(0.1), in: RoundedRectangle(cornerRadius: 22)))
        }
        element(books, "invite") { node, context in
            AnyView(Button { context.send(node) } label: {
                Label(node.text, systemImage: "plus").font(.headline).frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent).controlSize(.large).buttonBorderShape(.capsule))
        }
        for name in ["panel", "summary"] {
            element(books, name) { node, context in
                AnyView(VStack(alignment: .leading, spacing: 8) { context.children(node) }
                    .frame(maxWidth: .infinity, alignment: .leading).padding(16)
                    .background(name == "summary" ? Color.indigo.opacity(0.15) : Color(uiColor: .secondarySystemBackground),
                                in: RoundedRectangle(cornerRadius: 20)))
            }
        }
    }
}

private struct Spotlight: View {
    let node: Element
    let context: RenderContext

    var body: some View {
        let violet = node["palette"] == "violet"
        let glow = violet ? Color(red: 0.6, green: 0.4, blue: 0.87) : Color(red: 0.92, green: 0.43, blue: 0.24)
        let edge = violet ? Color(red: 0.16, green: 0.10, blue: 0.37) : Color(red: 0.29, green: 0.07, blue: 0.16)
        VStack(spacing: 4) {
            Text(node["label"].uppercased()).font(.caption.bold()).tracking(2.5)
            if let cover = node.child("image") {
                context.render(cover)
                    .clipShape(RoundedRectangle(cornerRadius: 7))
                    .shadow(color: .black.opacity(0.45), radius: 12, y: 10)
                    .rotationEffect(.degrees(violet ? 6 : -6)).padding(.vertical, 16)
                    .background {
                        ZStack {
                            ForEach([210, 268, 326], id: \.self) { size in
                                Circle().stroke(.white.opacity(0.18)).frame(width: CGFloat(size), height: CGFloat(size))
                            }
                            ForEach([-1, 1], id: \.self) { sign in
                                Image(systemName: "sparkle").font(.title2)
                                    .accessibilityHidden(true)
                                    .offset(x: CGFloat(sign * 120), y: CGFloat(sign * -47))
                            }
                        }
                    }
            }
            ForEach(node.children.indices, id: \.self) { i in
                if node.children[i].tag != "image" { context.render(node.children[i]) }
            }
        }
        .foregroundStyle(.white).multilineTextAlignment(.center)
        .padding(.vertical, 22).frame(maxWidth: .infinity)
        .background(RadialGradient(colors: [glow, edge], center: UnitPoint(x: 0.5, y: 0.38),
                                   startRadius: 30, endRadius: 235))
        .clipShape(RoundedRectangle(cornerRadius: 28))
    }
}

@main struct Club: App {
    @StateObject private var runtime: Runtime

    init() {
        let registry = Registry()
        registry.installDateField()
        let omit = ProcessInfo.processInfo.environment["OMIT_PLUGIN"]
        if omit != "controls" { registry.installControls() }
        registry.installClub(omitFeatured: omit == "featured")
        _runtime = StateObject(wrappedValue: Runtime(origin: URL(string: "http://localhost:8790/")!,
                                                     registry: registry))
    }

    var body: some Scene {
        WindowGroup { RemoteScreen(runtime).tint(.indigo).contentMargins(20, for: .scrollContent) }
    }
}
