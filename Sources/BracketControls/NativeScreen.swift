import SwiftUI
import Bracket
import BracketRuntime

/// Renders a screen's native header, navigation controls, and scrolling body.
public struct NativeScreen: View {
    @ObservedObject private var runtime: Runtime
    private let labels: RuntimeLabels
    private let rootAction: () -> Void
    @State private var drawerPresented = false
    @State private var savedTabs: [Element] = []
    @State private var savedSelectedTab = ""
    @State private var awaitingReturnedScreen = false

    public init(runtime: Runtime, labels: RuntimeLabels = RuntimeLabels(),
                rootAction: @escaping () -> Void = {}) {
        self.runtime = runtime
        self.labels = labels
        self.rootAction = rootAction
    }

    private var screen: Element? { runtime.screen }
    private var header: Element? { screen?.child("header") }
    private var tabs: [Element] {
        header?.child(qualified(controlsNamespace, "bottom-bar"))?.children.filter { $0.tag == "item" } ?? []
    }
    private var displayedTabs: [Element] { screen == nil ? savedTabs : tabs }
    private var tabNames: [String] { tabs.map { $0["name"] } }
    private var selectedFromDocument: String {
        header?.child(qualified(controlsNamespace, "bottom-bar"))?["selected"] ?? ""
    }
    private var current: String {
        let selection = screen == nil ? savedSelectedTab : selectedFromDocument
        return displayedTabs.first(where: { $0["name"] == selection })?["name"]
            ?? displayedTabs.first?["name"]
            ?? ""
    }
    private var drawer: Element? { header?.child(qualified(controlsNamespace, "drawer")) }
    private var menu: Element? { header?.child(qualified(controlsNamespace, "menu")) }

    private func dispatch(_ item: Element, isTab: Bool = false) {
        guard !runtime.loading, !runtime.saving,
              !runtime.registry.properties(item).disabled else { return }
        if isTab && item["name"] == current { return }
        if item["action"] == "root" { rootAction() }
        else { runtime.follow(item) }
    }

    private func rememberTabs() {
        savedTabs = tabs
        savedSelectedTab = tabs.first(where: { $0["name"] == selectedFromDocument })?["name"]
            ?? tabs.first?["name"]
            ?? ""
    }

    private func updateSavedTabsForScreen() {
        guard screen != nil else {
            // Keep the tab host alive while a remote Back waits for its GET.
            awaitingReturnedScreen = !savedTabs.isEmpty
            return
        }
        if tabs.isEmpty {
            if awaitingReturnedScreen {
                // A tabless Back destination must not inherit the previous screen's tabs.
                savedTabs = []
                savedSelectedTab = ""
            }
        } else {
            rememberTabs()
        }
        awaitingReturnedScreen = false
    }

    @ViewBuilder private func remotePage() -> some View {
        RemoteScreen(
            runtime,
            labels: labels,
            excludingTopLevel: ["header"],
            nativeHeader: true,
            titleMenu: { screen in
                guard let titleMenu = screen.child("header")?
                    .child(qualified(controlsNamespace, "menu")) else { return nil }
                return AnyView(
                    ForEach(Array(titleMenu.children.enumerated()), id: \.offset) { _, item in
                        Button(item.text.isEmpty ? item["label"] : item.text) {
                            if item["action"] == "root" { rootAction() }
                            else { runtime.follow(item) }
                        }
                        .disabled(runtime.loading || runtime.saving ||
                                  runtime.registry.properties(item).disabled)
                    }
                )
            },
            toolbarAction: { screen in
                guard let screenDrawer = screen.child("header")?
                    .child(qualified(controlsNamespace, "drawer")) else { return nil }
                return AnyView(
                    Button(screenDrawer["label"], systemImage: "line.3.horizontal") {
                        drawerPresented = true
                    }
                    .disabled(runtime.loading || runtime.saving)
                )
            }
        )
            .sheet(isPresented: $drawerPresented) { drawerSheet }
    }

    private var drawerSheet: some View {
        NavigationStack {
            List {
                Section {
                    EmptyView()
                } header: {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(header?["title"] ?? "")
                            .font(.headline)
                        if let subtitle = header?["subtitle"], !subtitle.isEmpty {
                            Text(subtitle)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .textCase(nil)
                }
                if !displayedTabs.isEmpty {
                    Section {
                        Picker(drawer?["label"] ?? "", selection: Binding(
                            get: { current },
                            set: { name in
                                if let item = displayedTabs.first(where: { $0["name"] == name }) {
                                    drawerPresented = false
                                    dispatch(item, isTab: true)
                                }
                            }
                        )) {
                            ForEach(displayedTabs) { item in
                                Label(item["label"], systemImage: Self.symbol(item["icon"]))
                                    .tag(item["name"])
                                    .disabled(runtime.registry.properties(item).disabled)
                            }
                        }
                        .pickerStyle(.inline)
                        .labelsHidden()
                    }
                }
                Section {
                    ForEach(drawer?.children.filter { $0.tag == "item" } ?? []) { item in
                        Button {
                            drawerPresented = false
                            dispatch(item)
                        } label: {
                            Label(item["label"], systemImage: Self.symbol(item["icon"]))
                        }
                        .disabled(runtime.registry.properties(item).disabled || runtime.loading || runtime.saving)
                    }
                }
            }
            .navigationTitle("")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { drawerPresented = false } label: {
                        Image(systemName: "xmark")
                    }
                    .accessibilityLabel(drawer?["close-label"] ?? "")
                }
            }
            .presentationDetents([.medium, .large])
        }
    }

    public var body: some View {
        Group {
            if displayedTabs.isEmpty {
                remotePage()
            } else {
                TabView(selection: Binding(
                    get: { current },
                    set: { name in
                        guard let item = displayedTabs.first(where: { $0["name"] == name }) else { return }
                        dispatch(item, isTab: true)
                    }
                )) {
                    ForEach(displayedTabs) { item in
                        Group {
                            if current == item["name"] { remotePage() }
                            else { ProgressView() }
                        }
                        .tabItem { Label(item["label"], systemImage: Self.symbol(item["icon"])) }
                        .tag(item["name"])
                        .disabled(runtime.registry.properties(item).disabled)
                    }
                }
            }
        }
        .onChange(of: screen?.id, initial: true) { _, _ in
            updateSavedTabsForScreen()
        }
        .onChange(of: tabNames) { _, _ in
            updateSavedTabsForScreen()
        }
        .onChange(of: current) { _, _ in
            guard screen != nil, !tabs.isEmpty else { return }
            rememberTabs()
        }
    }

    private static func symbol(_ name: String) -> String {
        switch name {
        case "wallet": "wallet.pass"
        case "book": "book"
        case "heart": "heart"
        case "person": "person"
        case "arrow-down-left": "arrow.down.left"
        case "arrow-up-right": "arrow.up.right"
        case "people": "person.2"
        case "list": "list.bullet"
        case "logout": "rectangle.portrait.and.arrow.right"
        default: name.isEmpty ? "circle" : name
        }
    }
}
