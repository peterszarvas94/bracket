import SwiftUI
import Bracket

@main struct Kyoto: App {
    let registry = Registry()
    let document: Element

    init() {
        let url = Bundle.main.url(forResource: "kyoto", withExtension: "hxml")!
        document = try! Document.parse(Data(contentsOf: url))
        registry.element("urn:example:travel", "guide") { node, context in
            AnyView(Guide(node: node, context: context))
        }
    }

    var body: some Scene {
        WindowGroup { HXMLView(document, registry: registry).tint(.red) }
    }
}

private struct Guide: View {
    let node: Element
    let context: RenderContext
    @State private var saved: Set<String>
    @State private var selected: Element?
    @State private var alphabetical = false
    @State private var showingPlaces = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private let photos: [String: UIImage]

    init(node: Element, context: RenderContext) {
        self.node = node
        self.context = context
        _saved = State(initialValue: Set(node.children.filter { $0["saved"] == "true" }.map(\.id)))
        var images = [String: UIImage]()
        for place in node.children {
            if let file = Bundle.main.url(forResource: place["photo"], withExtension: nil, subdirectory: "photos") {
                images[place.id] = UIImage(contentsOfFile: file.path)
            }
        }
        photos = images
    }

    var body: some View {
        TabView {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    HStack {
                        Button { togglePlaces() } label: {
                            Image(systemName: "sidebar.left").font(.title2)
                                .frame(width: 44, height: 44)
                                .guideControl()
                        }
                        .tint(.primary).accessibilityLabel("Browse places")
                        VStack(alignment: .leading, spacing: 3) {
                            HStack(spacing: 7) {
                                Circle().fill(.red).frame(width: 11, height: 11)
                                Text(node["country"].uppercased()).font(.caption.bold()).tracking(2)
                            }
                            Text(node["city"]).font(.system(.largeTitle, design: .serif).bold())
                        }
                        Spacer()
                        Menu {
                            Picker("Sort places", selection: $alphabetical) {
                                Text("Guide order").tag(false)
                                Text("Name").tag(true)
                            }
                        } label: {
                            Image(systemName: "ellipsis").font(.title3.bold())
                                .frame(width: 44, height: 44)
                                .guideControl()
                        }
                        .tint(.primary).accessibilityLabel("Sort places")
                    }
                    if let first = node.children.first {
                        Button { selected = first } label: { feature(first) }
                            .buttonStyle(.plain)
                            .overlay(alignment: .topTrailing) { badge(first) }
                    }
                    Text("More to explore").font(.title2.bold())
                    let rest = node.children.dropFirst()
                    ForEach(alphabetical ? rest.sorted { $0["title"] < $1["title"] } : Array(rest)) { row($0) }
                }
                .animation(reduceMotion ? nil : .snappy, value: alphabetical)
                .padding(20)
            }
            .tabItem { Label("Explore", systemImage: "safari") }
            NavigationStack {
                List(node.children.sorted { $0["at"] < $1["at"] }) { row($0, timed: true) }
                    .navigationTitle("Day plan")
            }
            .tabItem { Label("Day plan", systemImage: "calendar") }
            NavigationStack {
                List(node.children.filter { saved.contains($0.id) }) { row($0) }
                    .navigationTitle("Saved")
                    .animation(reduceMotion ? nil : .snappy, value: saved)
                    .overlay {
                        if saved.isEmpty { ContentUnavailableView("No saved places", systemImage: "heart") }
                    }
            }
            .tabItem { Label("Saved", systemImage: "heart") }
            .badge(saved.count)
        }
        .accessibilityHidden(showingPlaces)
        .overlay {
            ZStack(alignment: .leading) {
                Color.black.opacity(0.35).ignoresSafeArea()
                    .opacity(showingPlaces ? 1 : 0)
                    .onTapGesture { togglePlaces() }
                    .accessibilityHidden(true)
                if showingPlaces {
                    sidebar.transition(reduceMotion ? .opacity : .move(edge: .leading))
                }
            }
            .allowsHitTesting(showingPlaces)
        }
        .sheet(item: $selected) { place in
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    feature(place)
                        .overlay(alignment: .topTrailing) { badge(place) }
                    context.children(place)
                }
                .padding(24)
            }
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
        }
    }

    private func togglePlaces(opening place: Element? = nil) {
        withAnimation(reduceMotion ? nil : .snappy) {
            showingPlaces.toggle()
        } completion: {
            if let place { selected = place }
        }
    }

    private var sidebar: some View {
        VStack(spacing: 20) {
            HStack {
                Text("Places").font(.largeTitle.bold())
                Spacer()
                Button("Close", systemImage: "xmark.circle.fill") { togglePlaces() }
                    .labelStyle(.iconOnly).font(.title).tint(.secondary)
            }
            ScrollView {
                VStack(spacing: 20) {
                    ForEach(node.children) { place in
                        Button { togglePlaces(opening: place) } label: {
                            HStack(spacing: 14) {
                                photo(place).frame(width: 56, height: 56).clipShape(RoundedRectangle(cornerRadius: 14))
                                Text(place["title"]).font(.headline)
                                Spacer()
                                Image(systemName: "chevron.right").foregroundStyle(.secondary)
                            }.contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(20)
        .containerRelativeFrame(.horizontal) { width, _ in min(width * 0.84, 360) }
        .background(.regularMaterial)
        .accessibilityAction(.escape) { togglePlaces() }
    }

    private func heart(_ place: Element) -> some View {
        let active = saved.contains(place.id)
        return Button {
            if active { saved.remove(place.id) } else { saved.insert(place.id) }
        } label: {
            Image(systemName: active ? "heart.fill" : "heart")
                .symbolEffect(.bounce, value: active)
                .font(.title3).foregroundStyle(active ? Color.red : Color.primary)
                .frame(width: 44, height: 44)
        }
        .buttonStyle(.borderless)
        .accessibilityLabel(active ? "Unsave \(place["title"])" : "Save \(place["title"])")
    }

    @ViewBuilder private func photo(_ place: Element) -> some View {
        if let image = photos[place.id] {
            Image(uiImage: image).resizable().scaledToFill()
        }
    }

    private func feature(_ place: Element) -> some View {
        ZStack(alignment: .bottomLeading) {
            Color.clear.aspectRatio(1.42, contentMode: .fit)
                .overlay { photo(place) }
            LinearGradient(colors: [.clear, .black.opacity(0.82)], startPoint: .center, endPoint: .bottom)
            VStack(alignment: .leading, spacing: 5) {
                Text(place["title"]).font(.title.bold())
                Text("\(place["kind"]) · \(place["duration"])").font(.subheadline)
            }
            .foregroundStyle(.white).padding(20)
        }
        .clipShape(RoundedRectangle(cornerRadius: 26))
        .contentShape(Rectangle())
    }

    private func badge(_ place: Element) -> some View {
        heart(place).guideControl().padding(14)
    }

    private func row(_ place: Element, timed: Bool = false) -> some View {
        HStack(spacing: 0) {
            Button { selected = place } label: {
                HStack(spacing: 14) {
                    photo(place)
                        .frame(width: 76, height: 76).clipShape(RoundedRectangle(cornerRadius: 17))
                    VStack(alignment: .leading, spacing: 5) {
                        Text(place["title"]).font(.headline)
                        Text("\(timed ? place["at"] : place["kind"]) · \(place["duration"])")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                }.contentShape(Rectangle())
            }.buttonStyle(.plain)
            heart(place)
        }
    }
}

private extension View {
    @ViewBuilder func guideControl() -> some View {
        #if compiler(>=6.2)
        if #available(iOS 26, *) {
            glassEffect(.regular.interactive(), in: Circle())
        } else {
            background(.regularMaterial, in: Circle())
        }
        #else
        background(.regularMaterial, in: Circle())
        #endif
    }
}
