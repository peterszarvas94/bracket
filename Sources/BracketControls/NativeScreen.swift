import SwiftUI
import Bracket
import BracketRuntime

/// Renders a screen's native header, navigation controls, and scrolling body.
public struct NativeScreen: View {
    @ObservedObject private var runtime: Runtime
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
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

    private func dispatch(_ item: Element, isTab: Bool = false) {
        guard !runtime.loading, !runtime.saving,
              !runtime.registry.properties(item).disabled else { return }
        if isTab && item["name"] == current && item["action"] != "tab" { return }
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
            managesTasks: false,
            titleMenu: { screen in
                guard let titleMenu = screen.child("header")?
                    .child(qualified(controlsNamespace, "menu")) else { return nil }
                return AnyView(
                    ForEach(Array(titleMenu.children.enumerated()), id: \.offset) { _, item in
                        Button {
                            if item["action"] == "root" { rootAction() }
                            else { runtime.follow(item) }
                        } label: {
                            let title = item.text.isEmpty ? item["label"] : item.text
                            if item["selected"] == "true" { Label(title, systemImage: "checkmark") }
                            else { Text(title) }
                        }
                        .disabled(runtime.loading || runtime.saving ||
                                  runtime.registry.properties(item).disabled)
                    }
                )
            },
            toolbarAction: { screen in
                let header = screen.child("header")
                let actions = header?.child(qualified(controlsNamespace, "actions"))
                let drawer = header?.child(qualified(controlsNamespace, "drawer"))
                guard actions != nil || drawer != nil else { return nil }
                return AnyView(toolbar(actions, drawer: drawer))
            }
        )
            .modifier(PopupHost())
            .sheet(isPresented: $drawerPresented) { drawerSheet }
    }

    @ViewBuilder private func menuOption(_ option: Element) -> some View {
        let label = option.text.isEmpty ? option["label"] : option.text
        if option.tag == "divider" {
            Divider()
        } else if option.tag == qualified(controlsNamespace, "copy") {
            Button(label, systemImage: "doc.on.doc") {
                UIPasteboard.general.string = option["value"]
            }
        } else if option.tag == qualified(controlsNamespace, "share") {
            if !option["href"].isEmpty {
                Button(label, systemImage: "square.and.arrow.up") {
                    runtime.shareFile(option["href"], label)
                }
            } else if !option["text"].isEmpty {
                ShareLink(item: option["text"]) {
                    Label(label, systemImage: "square.and.arrow.up")
                }
            }
        } else {
            Button(role: option["destructive"] == "true" ? .destructive : nil) {
                dispatch(option)
            } label: {
                if option["icon"].isEmpty { Text(label) }
                else { Label(label, systemImage: Self.symbol(option["icon"])) }
            }
        }
    }

    private func toolbar(_ actions: Element?, drawer: Element?) -> some View {
        HStack {
            ForEach(Array((actions?.children ?? []).enumerated()), id: \.offset) { _, item in
                if item.tag == "item" && item["icon"].isEmpty && !item["form"].isEmpty {
                    Button(item["label"]) { dispatch(item) }
                        .disabled(runtime.registry.properties(item).disabled)
                } else if item.tag == "item" {
                    Button(item["label"], systemImage: Self.symbol(item["icon"])) { dispatch(item) }
                        .labelStyle(.iconOnly)
                        .disabled(runtime.registry.properties(item).disabled)
                } else if item.tag == qualified(controlsNamespace, "menu") {
                    Menu(item["label"], systemImage: item["icon"].isEmpty ? "ellipsis" : Self.symbol(item["icon"])) {
                        ForEach(Array(item.children.enumerated()), id: \.offset) { _, option in
                            menuOption(option)
                                .disabled(runtime.registry.properties(option).disabled)
                        }
                    }
                    .labelStyle(.iconOnly)
                    .disabled(runtime.registry.properties(item).disabled)
                }
            }
            if let drawer {
                Button(drawer["label"], systemImage: "line.3.horizontal") { drawerPresented = true }
                    .labelStyle(.iconOnly)
            }
        }
        .disabled(runtime.loading || runtime.saving)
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
        ZStack {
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
        // A tab switch removes the old page before its replacement GET completes.
        .bracketTasks(runtime)
        .transaction { transaction in
            if reduceMotion || screen?["reduce-motion"] == "true" {
                transaction.animation = nil
                transaction.disablesAnimations = true
            }
        }
        .sheet(isPresented: Binding(get: { runtime.presented != nil }, set: { shown in
            if !shown { runtime.requestDismissPresented() }
        })) {
            if let child = runtime.presented {
                let content = PresentedNativeScreen(runtime: child, labels: labels, rootAction: rootAction)
                if child.isSheet {
                    content
                        .presentationDetents([.medium, .large])
                        .presentationDragIndicator(.visible)
                } else {
                    content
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

    nonisolated static func symbol(_ name: String) -> String {
        switch name {
        case "home": "house"
        case "grid": "square.grid.2x2"
        case "receipt": "receipt"
        case "avatar": "person.crop.circle"
        case "filter": "line.3.horizontal.decrease.circle"
        case "edit": "pencil"
        case "share": "square.and.arrow.up"
        case "delete": "trash"
        case "status": "checkmark.circle"
        case "unlink": "link.badge.minus"
        case "car": "car"
        case "history": "clock.arrow.circlepath"
        case "business": "building.2"
        case "settings": "gearshape"
        case "privacy": "lock"
        case "help": "questionmark.circle"
        case "music": "music.note"
        case "next": "chevron.right"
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

/// Owns sheet-only state so changes in the child runtime update its dismissal UI.
private struct PresentedNativeScreen: View {
    @ObservedObject private var runtime: Runtime
    private let labels: RuntimeLabels
    private let rootAction: () -> Void

    init(runtime: Runtime, labels: RuntimeLabels, rootAction: @escaping () -> Void) {
        self.runtime = runtime
        self.labels = labels
        self.rootAction = rootAction
    }

    private var hasUnsavedChanges: Bool {
        guard let form = runtime.discardForm else { return false }
        return runtime.drafts.hasChanges(in: form, registry: runtime.registry)
    }

    var body: some View {
        NativeScreen(runtime: runtime, labels: labels, rootAction: rootAction)
            // SwiftUI cannot reliably present a confirmation from an interactive
            // sheet gesture. Protect dirty drafts there; explicit Close still asks.
            .interactiveDismissDisabled(runtime.saving || hasUnsavedChanges ||
                                        (runtime.isSheet && runtime.discardConfirmation != nil))
            .confirmationDialog(runtime.discardConfirmation?["discard-title"] ?? "",
                                isPresented: Binding(
                                    get: { runtime.discardConfirmation != nil },
                                    set: { if !$0 { runtime.cancelDiscard() } }
                                ),
                                titleVisibility: .visible) {
                Button(runtime.discardConfirmation?["discard-label"] ?? "Discard", role: .destructive) {
                    runtime.confirmDiscard()
                }
                Button(runtime.discardConfirmation?["cancel-label"] ?? "Cancel", role: .cancel) {
                    runtime.cancelDiscard()
                }
            }
    }
}
