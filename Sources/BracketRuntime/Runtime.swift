import SwiftUI
import Bracket
import UIKit

public enum RuntimeIssue {
    case navigation, updateRejected, updateUnconfirmed, reconnecting

    public var message: String {
        switch self {
        case .navigation: return "Couldn’t load the screen."
        case .updateRejected: return "Not saved. Check the form."
        case .updateUnconfirmed: return "Check if your changes were saved before trying again."
        case .reconnecting: return "Reconnecting…"
        }
    }
}

struct RuntimeSharedFile: Identifiable {
    let id = UUID()
    let url: URL
}

private struct RuntimeShareSheet: UIViewControllerRepresentable {
    let file: RuntimeSharedFile
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [file.url], applicationActivities: nil)
    }
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

@MainActor public protocol RuntimePlugin: AnyObject {
    func install(in registry: Registry)
    func begin(_ document: Element) throws -> String?
    func receive(event: String, data: [String]) throws -> Element?
    func body(for action: Element) throws -> Data?
    func submitted(_ fragment: Element) throws
    func submitted(_ fragment: Element, formID: String?) throws
    func clear()
}

public extension RuntimePlugin {
    func install(in registry: Registry) {}
    func begin(_ document: Element) throws -> String? { nil }
    func receive(event: String, data: [String]) throws -> Element? { nil }
    func body(for action: Element) throws -> Data? { nil }
    func submitted(_ fragment: Element) throws {}
    func submitted(_ fragment: Element, formID: String?) throws { try submitted(fragment) }
    func clear() {}
}

/// An entry in SwiftUI's path. Returning to a remote entry requires a fresh GET.
private struct Visit: Hashable {
    let url: URL
    let screenID: String?
    let documentID: UUID
    let id = UUID()

    init(_ url: URL, documentID: UUID = UUID(), screenID: String? = nil) {
        self.url = url
        self.documentID = documentID
        self.screenID = screenID
    }

}

@MainActor public final class Runtime: ObservableObject {
    @Published public private(set) var document: Element?
    @Published public private(set) var revision = UUID()
    @Published public private(set) var saving = false
    @Published public private(set) var loading = true
    @Published public internal(set) var reconnecting = false
    @Published private var navigationFailed = false
    @Published private var updateIssue: RuntimeIssue?
    public var issue: RuntimeIssue? {
        if let updateIssue { return updateIssue }
        if navigationFailed { return .navigation }
        return reconnecting ? .reconnecting : nil
    }
    public var error: String? { issue?.message }
    public let registry: Registry
    private var sheetRegistry: Registry
    public private(set) var drafts = Drafts()
    let origin: URL
    var page: URL { visit.url }
    @Published fileprivate var root: Visit
    @Published private var path: [Visit] = []
    private var visit: Visit { path.last ?? root }
    private var stacks: [String: [Visit]] = [:]
    private var selections: [String: SelectionSnapshot] = [:]
    @Published public private(set) var presented: Runtime?
    @Published public private(set) var discardConfirmation: Element?
    @Published var sharedFile: RuntimeSharedFile?
    private weak var presenter: Runtime?
    public var isPresented: Bool { presenter != nil }
    public private(set) var isSheet = false
    private enum Move { case replace, push, refresh, reset, tab([Visit]) }
    private var move = Move.replace
    private var destination: URL
    @Published var stream: URL?
    @Published private var liveID = UUID()
    let plugin: RuntimePlugin?
    let session: URLSession
    let headers: (URL, String) -> [String: String]
    let onResponse: (HTTPURLResponse, URL?) -> Void
    private(set) var closed = false

    public init(origin: URL, registry: Registry = Registry(), plugin: RuntimePlugin? = nil,
                configuration: URLSessionConfiguration = .default,
                headers: @escaping (URL, String) -> [String: String] = { _, _ in [:] },
                onResponse: @escaping (HTTPURLResponse, URL?) -> Void = { _, _ in }) {
        precondition(validOrigin(origin))
        session = URLSession(configuration: configuration, delegate: NoRedirect(), delegateQueue: nil)
        self.headers = headers
        self.onResponse = onResponse
        self.origin = origin
        self.root = Visit(origin)
        self.destination = origin
        self.registry = registry
        self.sheetRegistry = plugin == nil ? registry : registry.snapshot()
        self.plugin = plugin
        plugin?.install(in: registry)
    }

    deinit { session.invalidateAndCancel() }

    /// Retire this runtime before changing accounts. Cookie ownership stays with the host.
    public func close() {
        guard !closed else { return }
        closed = true
        dismissPresented()
        stacks.removeAll()
        selections.removeAll()
        move = .replace
        revision = UUID()
        session.invalidateAndCancel()
        stream = nil
        document = nil
        path.removeAll()
        root = Visit(origin)
        destination = origin
        drafts = Drafts()
        plugin?.clear()
        saving = false
        loading = false
        navigationFailed = false
        updateIssue = nil
        reconnecting = false
    }

    public var screen: Element? {
        screen(for: visit)
    }

    fileprivate func screen(for entry: Visit) -> Element? {
        guard entry.documentID == visit.documentID else { return nil }
        guard let id = entry.screenID else { return document?.child("screen") }
        return document?.children.first { $0.tag == "screen" && $0["id"] == id }
    }

    public func navigate(_ link: Element? = nil) {
        guard !closed, !saving, !loading else { return }
        if let link {
            guard link["action"] == "navigate",
                  let target = try? resolve(link["href"]) else { return }
            destination = target
            move = .replace
        } else if !navigationFailed {
            destination = page
            move = .replace
        }
        startNavigation()
    }

    private func startNavigation() {
        navigationFailed = false
        loading = true
        revision = UUID()
    }

    public func retryNavigation() {
        if navigationFailed { navigate() }
    }

    public func dismissUpdateNotice() {
        updateIssue = nil
    }

    public var canGoBack: Bool { !path.isEmpty }

    fileprivate var navigationPath: Binding<[Visit]> {
        // A disappearing tab can still write its old path during the transition.
        let rootID = root.id
        return Binding(get: { self.root.id == rootID ? self.path : [] }, set: { entries in
            guard !self.isSheet || !self.saving else { return }
            guard self.root.id == rootID, self.path.starts(with: entries) else { return }
            // TabView also pops its stack on reselection. The tab GET owns that transition.
            if self.loading, case .tab = self.move { return }
            self.pop(to: entries.count)
        })
    }

    public func back() {
        guard !isSheet || !saving else { return }
        if canGoBack { pop(to: path.count - 1) }
        else { presenter?.requestDismissPresented() }
    }

    public func requestDismissPresented() {
        guard let child = presented, !child.isSheet || !child.saving else { return }
        if let form = child.discardForm, child.drafts.hasChanges(in: form, registry: child.registry) {
            child.discardConfirmation = form
        } else {
            dismissPresented()
        }
    }

    public var discardForm: Element? {
        func find(_ node: Element) -> Element? {
            if node.tag == "form", !node["discard-title"].isEmpty { return node }
            for child in node.children { if let result = find(child) { return result } }
            return nil
        }
        return screen.flatMap(find)
    }

    public func confirmDiscard() {
        guard !isSheet || !saving else { return }
        discardConfirmation = nil
        presenter?.dismissPresented()
    }

    public func cancelDiscard() { discardConfirmation = nil }

    public func dismissPresented() {
        guard let child = presented else { return }
        presented = nil
        child.close()
    }

    private func receivePresentedRedirect(_ target: URL, push: Bool) {
        guard presented != nil else { return }
        dismissPresented()
        if push {
            destination = target
            move = .push
            startNavigation()
            return
        }
        let previous = path.dropLast().last ?? root
        if canGoBack && previous.url == target {
            pop(to: path.count - 1)
            if !loading {
                destination = target
                move = .refresh
                startNavigation()
            }
        } else if page == target {
            destination = target
            move = .refresh
            startNavigation()
        } else {
            destination = target
            move = .replace
            startNavigation()
        }
    }

    private func pop(to depth: Int) {
        guard !closed, depth < path.count else { return }
        let current = visit.documentID
        path.removeSubrange(depth...)
        navigationFailed = false
        updateIssue = nil
        if visit.documentID == current && document != nil {
            if loading {
                loading = false
                revision = UUID()
            }
            return
        }
        // Back has already finished. Only the returned screen can need Retry.
        if visit.documentID != current {
            document = nil
            drafts = Drafts()
            stream = nil
            reconnecting = false
            plugin?.clear()
        }
        destination = page
        move = .refresh
        startNavigation()
    }

    public func follow(_ action: Element, form: Element? = nil) {
        guard !closed && !saving && !loading else { return }
        let postSheet = action["action"] == "present" && action["verb"] == "post" && action["presentation"] == "sheet"
        if form == nil, !action["form"].isEmpty, action["action"] == "replace" || postSheet {
            guard let target = screen?.first(id: action["form"]), target.tag == "form" else { return }
            return follow(action, form: target)
        }
        switch action["action"] {
        case "present":
            guard presented == nil, !action["href"].isEmpty,
                  let target = try? resolve(action["href"]) else { return }
            let child = Runtime(origin: target, registry: postSheet ? sheetRegistry : registry, configuration: session.configuration,
                                headers: headers, onResponse: onResponse)
            child.presenter = self
            child.sheetRegistry = sheetRegistry
            child.isSheet = postSheet
            if postSheet {
                guard let form else { return }
                let fields = drafts.fields(in: form, registry: registry)
                let sender = visit
                saving = true
                updateIssue = nil
                Task {
                    defer { saving = false }
                    do {
                        child.document = try await fetch(target, method: "POST", items: fields)
                        child.loading = false
                    } catch HTTPFailure.rejected {
                        if !closed, sender == visit { updateIssue = .updateRejected }
                        return
                    } catch {
                        if !closed, sender == visit { updateIssue = .updateUnconfirmed }
                        return
                    }
                    guard !closed, sender == visit, !loading, presented == nil else { return }
                    presented = child
                }
            } else {
                presented = child
            }
        case "reset", "tab":
            guard !action["href"].isEmpty, let target = try? resolve(action["href"]) else { return }
            if action["action"] == "reset" {
                var owner = self
                while let parent = owner.presenter { owner = parent }
                owner.dismissPresented()
                owner.destination = target
                owner.move = .reset
                owner.startNavigation()
                return
            }
            let key = action["href"]
            let current = screen?.child("header")?["stack"] ?? ""
            if !current.isEmpty {
                stacks[current] = [root] + path
                selections[current] = drafts.snapshot(screen, registry: registry)
            }
            let saved = key == current || action["root"] == "true" ? nil : stacks[key]
            if saved == nil { selections[key] = nil }
            destination = saved?.last?.url ?? target
            move = .tab(saved ?? [Visit(target)])
            startNavigation()
        case "navigate":
            if action["verb"] == "get", let form,
               let target = try? resolve(action["href"]),
               var parts = URLComponents(url: target, resolvingAgainstBaseURL: false) {
                let fields = drafts.fields(in: form, registry: registry)
                let names = Set(fields.map(\.name))
                parts.percentEncodedQueryItems = (parts.percentEncodedQueryItems ?? []).filter {
                    !names.contains($0.name.removingPercentEncoding ?? $0.name)
                } + fields.map { URLQueryItem(name: formEncode($0.name), value: formEncode($0.value ?? "")) }
                guard let url = parts.url else { return }
                destination = url
                move = .replace
                startNavigation()
            } else { navigate(action) }
        case "back": back()
        case "push":
            let href = action["href"]
            if href.hasPrefix("#") {
                if document?.body(action.destination) != nil {
                    path.append(Visit(page, documentID: visit.documentID, screenID: action.destination))
                }
            } else if !href.isEmpty, let target = try? resolve(href) {
                destination = target
                move = .push
                startNavigation()
            }
        case "replace":
            let fields = form.map { drafts.fields(in: $0, registry: registry) } ?? []
            let formID = form.flatMap { $0["id"].isEmpty ? nil : $0["id"] }
            guard ["post", "put"].contains(action["verb"]) else { return }
            saving = true
            Task { if await performSubmission(action, items: fields, formID: formID) { back() } }
        default: print("Unsupported HXML action: \(action["action"])")
        }
    }

    func uploadFile(_ path: String, _ filename: String, _ contentType: String, _ bytes: Data, _ target: String?) async {
        guard !closed, !saving, !loading, bytes.count <= 10 * 1024 * 1024,
              !filename.isEmpty else {
            updateIssue = .updateRejected
            return
        }
        saving = true
        updateIssue = nil
        defer { saving = false }
        do {
            let url = try resolve(path)
            let boundary = UUID().uuidString
            let safeName = filename.replacing(#/[\x00-\x1f"\\]/#, with: "_")
            var body = Data("--\(boundary)\r\nContent-Disposition: form-data; name=\"file\"; filename=\"\(safeName)\"\r\nContent-Type: \(contentType)\r\n\r\n".utf8)
            body.append(bytes)
            body.append(Data("\r\n--\(boundary)--\r\n".utf8))
            var uploadRequest = request(url, method: "POST", accept: hxml + ", application/vnd.hyperview_fragment+xml")
            uploadRequest.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
            uploadRequest.httpBody = body
            let (data, response) = try await session.data(for: uploadRequest)
            guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
            var redirect: URL?
            if (300..<400).contains(http.statusCode), let location = http.value(forHTTPHeaderField: "Location") {
                redirect = try? resolve(location, relativeTo: http.url)
            }
            onResponse(http, redirect)
            try Task.checkCancellation()
            if http.statusCode == 303, let redirect {
                destination = redirect
                move = .replace
                startNavigation()
                return
            }
            if (400..<500).contains(http.statusCode) { throw HTTPFailure.rejected }
            guard http.statusCode == 200, response.mimeType?.lowercased() == fragmentType,
                  let target, !target.isEmpty else { throw URLError(.badServerResponse) }
            let fragment = try Document.parse(data)
            guard fragment.id == target else { throw HTTPFailure.rejected }
            _ = try apply(fragment)
        } catch HTTPFailure.rejected {
            updateIssue = .updateRejected
        } catch {
            if !(error is CancellationError) { updateIssue = .updateUnconfirmed }
        }
    }

    func downloadPreview(_ path: String, _ contentType: String, _ maximumSize: Int) async throws -> Data {
        guard !closed, !path.isEmpty, (1...30_000_000).contains(maximumSize) else { throw URLError(.cancelled) }
        let url = try resolve(path)
        var previewRequest = request(url, accept: contentType)
        previewRequest.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        let (stream, response) = try await session.bytes(for: previewRequest)
        let mimeType = response.mimeType?.lowercased()
        let matchesContentType = mimeType.map {
            contentType.hasSuffix("/*") ? $0.hasPrefix(String(contentType.dropLast())) : $0 == contentType
        } ?? false
        guard let http = response as? HTTPURLResponse,
              http.statusCode == 200,
              matchesContentType,
              http.expectedContentLength < 0 || UInt64(http.expectedContentLength) <= UInt64(maximumSize) else {
            throw URLError(.badServerResponse)
        }
        onResponse(http, nil)
        var data = Data()
        if http.expectedContentLength > 0 { data.reserveCapacity(Int(http.expectedContentLength)) }
        for try await byte in stream {
            guard data.count < maximumSize else { throw URLError(.dataLengthExceedsMaximum) }
            data.append(byte)
        }
        try Task.checkCancellation()
        return data
    }

    public func shareFile(_ path: String, _ label: String) {
        Task {
            do {
                let url = try resolve(path)
                var request = request(url, accept: "*/*")
                request.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
                let (stream, response) = try await session.bytes(for: request)
                try Task.checkCancellation()
                guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
                onResponse(http, nil)
                guard http.statusCode == 200, http.expectedContentLength <= 10 * 1024 * 1024 else {
                    throw URLError(.badServerResponse)
                }
                var data = Data()
                data.reserveCapacity(http.expectedContentLength > 0 ? Int(http.expectedContentLength) : 0)
                for try await byte in stream {
                    guard data.count < 10 * 1024 * 1024 else { throw URLError(.dataLengthExceedsMaximum) }
                    data.append(byte)
                }
                let rawName = http.suggestedFilename ?? label
                let filename = URL(fileURLWithPath: rawName).lastPathComponent
                    .replacing(#/[\x00-\x1f\/\\]/#, with: "_")
                let directory = FileManager.default.temporaryDirectory
                    .appendingPathComponent("bracket-shared", isDirectory: true)
                try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
                if let files = try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil) {
                    let cutoff = Date().addingTimeInterval(-24 * 60 * 60)
                    for oldFile in files {
                        let modified = (try? oldFile.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? nil
                        if let modified, modified < cutoff { try? FileManager.default.removeItem(at: oldFile) }
                    }
                }
                let transfer = directory.appendingPathComponent(UUID().uuidString, isDirectory: true)
                try FileManager.default.createDirectory(at: transfer, withIntermediateDirectories: true)
                let file = transfer.appendingPathComponent(filename.isEmpty ? "download" : filename)
                try data.write(to: file, options: .atomic)
                sharedFile = RuntimeSharedFile(url: file)
            } catch {
                updateIssue = .navigation
            }
        }
    }

    // One finite request. A subscription belongs to the displayed document.
    public func connect() async {
        guard !closed else { return }
        let current = revision
        if loading {
            let target = destination
            do {
                let doc = try await fetch(resolve(target.absoluteString))
                guard !Task.isCancelled, current == revision else { return }
                let localID: String?
                switch move {
                case .refresh: localID = visit.screenID
                case .tab(let visits): localID = visits.last?.screenID
                default: localID = nil
                }
                if let id = localID, doc.body(id) == nil {
                    throw URLError(.cannotParseResponse)
                }
                let live = try plugin?.begin(doc)
                switch move {
                case .reset:
                    stacks.removeAll()
                    selections.removeAll()
                    root = Visit(target)
                    path = []
                case .tab(let visits):
                    root = visits[0]
                    path = Array(visits.dropFirst())
                case .push: path.append(Visit(target))
                case .refresh: break
                case .replace:
                    if path.isEmpty { root = Visit(target) }
                    else { path[path.count - 1] = Visit(target) }
                }
                updateIssue = nil
                drafts = Drafts()
                document = doc
                if case .tab = move, let key = screen?.child("header")?["stack"],
                   let saved = selections.removeValue(forKey: key) {
                    drafts.restore(saved, screen: screen, registry: registry)
                }
                reconnecting = false
                stream = nil
                if let path = live, !path.isEmpty {
                    stream = try? resolve(path, relativeTo: target)
                    if stream == nil { print("Ignoring invalid stream URL") }
                }
                liveID = UUID()
            } catch {
                guard !Task.isCancelled, current == revision else { return }
                navigationFailed = true
            }
            loading = false
        }
    }

    // A successful GET replaces the subscription identity, even within one visit.
    var liveDocument: UUID? { stream == nil ? nil : liveID }

    // Both paths validate first. Only the form's response owns its edits.
    @discardableResult func apply(_ fragment: Element, submitted: Bool = false, formID: String? = nil) throws -> Bool {
        guard var next = document, next.replace(fragment) else {
            NSLog("Bracket: Missing patch target %@", fragment.id)
            return false
        }
        if submitted {
            try plugin?.submitted(fragment, formID: formID)
            drafts.clear(fragment["id"])
            if let formID, !formID.isEmpty, formID != fragment["id"],
               document?.first(id: fragment["id"])?.first(id: formID)?.tag == "form" {
                drafts.clear(formID)
            }
        }
        drafts.resetVisibility(in: fragment)
        document = next
        return submitted && fragment.children.contains {
            $0.tag == "behavior" && $0["trigger"] == "load" && $0["action"] == "back"
        }
    }

    @discardableResult
    public func submit(_ action: Element, values: [String: String] = [:]) async -> Bool {
        guard !closed, action["action"] == "replace", ["post", "put"].contains(action["verb"]),
              !saving, !loading else { return false }
        saving = true
        return await performSubmission(action, items: values.map { URLQueryItem(name: $0.key, value: $0.value) })
    }

    private func performSubmission(_ action: Element, items: [URLQueryItem], formID: String? = nil) async -> Bool {
        defer { saving = false }
        guard !closed, !loading else { return false }
        updateIssue = nil
        let sender = visit
        do {
            let fragment = try await fetch(resolve(action["href"]), method: action["verb"].uppercased(),
                                           items: items, json: plugin?.body(for: action), accept: fragmentType)
            guard !closed, sender == visit else { return false }
            guard fragment["id"] == action["target"], !fragment["id"].isEmpty else {
                throw URLError(.cannotParseResponse)
            }
            return try apply(fragment, submitted: true, formID: formID)
        } catch HTTPFailure.rejected {
            guard !closed, sender == visit else { return false }
            updateIssue = .updateRejected
            return false
        } catch HTTPFailure.seeOther(let target) {
            guard !closed, sender == visit else { return false }
            if action["verb"] == "post", action["dismiss"] == "true", let presenter {
                presenter.receivePresentedRedirect(target, push: action["redirect"] == "push")
                return false
            }
            // Only the GET can be retried if the next document fails.
            destination = target
            let previous = path.dropLast().last ?? root
            if canGoBack && previous.url == target {
                pop(to: path.count - 1)
                if !loading {
                    move = .refresh
                    startNavigation()
                }
            } else {
                move = .replace
                startNavigation()
            }
            return false
        } catch {
            if !closed && sender == visit { updateIssue = .updateUnconfirmed }
            return false
        }
    }
}

private extension Element {
    func first(id: String) -> Element? {
        if self["id"] == id { return self }
        for child in children {
            if let match = child.first(id: id) { return match }
        }
        return nil
    }
}

/// Host-provided copy is available even when the first document can't load.
public struct RuntimeLabels {
    let retry: String
    let dismiss: String
    let message: (RuntimeIssue) -> String

    public init(retry: String = "Retry", dismiss: String = "Dismiss",
                message: @escaping (RuntimeIssue) -> String = { $0.message }) {
        self.retry = retry
        self.dismiss = dismiss
        self.message = message
    }
}

public struct RuntimeNotice: View {
    @ObservedObject private var runtime: Runtime
    private let labels: RuntimeLabels
    public init(_ runtime: Runtime, labels: RuntimeLabels = RuntimeLabels()) {
        self.runtime = runtime
        self.labels = labels
    }
    public var body: some View {
        if let issue = runtime.issue {
            if case .navigation = issue, runtime.document == nil {
                ContentUnavailableView {
                    Label(labels.message(issue), systemImage: "exclamationmark.triangle")
                } description: {
                    EmptyView()
                } actions: {
                    Button(labels.retry) { runtime.retryNavigation() }
                        .disabled(runtime.saving)
                }
            } else {
                HStack {
                    Text(labels.message(issue))
                    switch issue {
                    case .navigation: Button(labels.retry) { runtime.retryNavigation() }.disabled(runtime.saving)
                    case .updateRejected, .updateUnconfirmed: Button(labels.dismiss) { runtime.dismissUpdateNotice() }
                    case .reconnecting: ProgressView()
                    }
                }
                .font(.subheadline)
            }
        }
    }
}

public struct RemoteScreen: View {
    @ObservedObject private var runtime: Runtime
    private let labels: RuntimeLabels
    private let excludedTopLevel: Set<String>
    private let nativeHeader: Bool
    private let titleMenu: ((Element) -> AnyView?)?
    private let toolbarAction: ((Element) -> AnyView?)?
    private let managesTasks: Bool
    public init(_ runtime: Runtime, labels: RuntimeLabels = RuntimeLabels(),
                excludingTopLevel tags: Set<String> = [],
                nativeHeader: Bool = false,
                managesTasks: Bool = true,
                titleMenu: ((Element) -> AnyView?)? = nil,
                toolbarAction: ((Element) -> AnyView?)? = nil) {
        self.runtime = runtime
        self.labels = labels
        excludedTopLevel = tags
        self.nativeHeader = nativeHeader
        self.managesTasks = managesTasks
        self.titleMenu = titleMenu
        self.toolbarAction = toolbarAction
    }
    public var body: some View {
        if managesTasks {
            stack.bracketTasks(runtime)
        } else {
            stack
        }
    }

    private var stack: some View {
        NavigationStack(path: runtime.navigationPath) {
            page(runtime.root)
                .navigationDestination(for: Visit.self) { page($0) }
        }
        .id(runtime.root.id)
        .sheet(item: $runtime.sharedFile, onDismiss: {
            if let file = runtime.sharedFile { try? FileManager.default.removeItem(at: file.url.deletingLastPathComponent()) }
            runtime.sharedFile = nil
        }) { RuntimeShareSheet(file: $0) }
    }

    private func page(_ visit: Visit) -> some View {
        let screen = runtime.screen(for: visit)
        return VStack {
            if screen?["show-progress"] == "true", runtime.loading || runtime.saving {
                ProgressView()
            }
            RuntimeNotice(runtime, labels: labels)
            if let screen {
                HXMLView(screen, registry: runtime.registry, drafts: runtime.drafts,
                         scrollable: true, excludingTopLevel: excludedTopLevel,
                         uploadFile: runtime.uploadFile, shareFile: runtime.shareFile,
                         downloadPreview: runtime.downloadPreview,
                         follow: runtime.follow)
                    .disabled(runtime.saving || runtime.loading)
                    .id(visit.id)
            }
        }
        .modifier(NativeHeaderTitle(
            header: nativeHeader ? screen?.child("header") : nil,
            menu: screen.flatMap { titleMenu?($0) }
        ))
        .navigationBarBackButtonHidden(runtime.isSheet && runtime.saving)
        // Keep the bar mounted while Back waits for a new remote header.
        .toolbar(nativeHeader && (screen == nil || screen?.child("header") != nil || runtime.isPresented)
                 ? .visible : .automatic, for: .navigationBar)
        .toolbar {
            if runtime.isPresented && !runtime.canGoBack {
                ToolbarItem(placement: .cancellationAction) {
                    Button { runtime.back() } label: { Image(systemName: "xmark") }
                        .accessibilityLabel(screen?.child("header")?["close-label"].nonEmpty ?? labels.dismiss)
                        .disabled(runtime.saving)
                }
            }
            if let screen {
                if let toolbarAction, let action = toolbarAction(screen) {
                    ToolbarItem(placement: .topBarTrailing) { action }
                }
            }
        }
    }
}

private extension String {
    var nonEmpty: String? { isEmpty ? nil : self }
}

private struct NativeHeaderTitle: ViewModifier {
    let header: Element?
    let menu: AnyView?

    @ViewBuilder
    func body(content: Content) -> some View {
        if let header {
            let titled = content.navigationTitle(header["title"])
                .navigationBarTitleDisplayMode(.inline)
            if let menu {
                titled.toolbarTitleMenu { menu }
            } else {
                titled
            }
        } else {
            content
        }
    }
}
