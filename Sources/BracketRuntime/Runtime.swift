import SwiftUI
import Bracket

private let hxml = "application/vnd.hyperview+xml"
private let fragmentType = "application/vnd.hyperview_fragment+xml"

public enum RuntimeIssue {
    case navigation, updateRejected, updateUnconfirmed, reconnecting

    public var message: String {
        switch self {
        case .navigation: return "Couldn’t load the screen."
        case .updateRejected: return "Not saved. Check the form and try again."
        case .updateUnconfirmed: return "Check whether your changes were saved before submitting again."
        case .reconnecting: return "Reconnecting…"
        }
    }
}

@MainActor public protocol RuntimePlugin: AnyObject {
    func install(in registry: Registry)
    func begin(_ document: Element) throws -> String?
    func receive(event: String, data: [String]) throws -> Element?
    func body(for action: Element) throws -> Data?
    func submitted(_ fragment: Element) throws
    func clear()
}

public extension RuntimePlugin {
    func install(in registry: Registry) {}
    func begin(_ document: Element) throws -> String? { nil }
    func receive(event: String, data: [String]) throws -> Element? { nil }
    func body(for action: Element) throws -> Data? { nil }
    func submitted(_ fragment: Element) throws {}
    func clear() {}
}

private final class NoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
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
    @Published public private(set) var reconnecting = false
    @Published private var navigationFailed = false
    @Published private var updateIssue: RuntimeIssue?
    public var issue: RuntimeIssue? {
        if let updateIssue { return updateIssue }
        if navigationFailed { return .navigation }
        return reconnecting ? .reconnecting : nil
    }
    public var error: String? { issue?.message }
    // Compatibility for hosts that present same-document screens in sheets.
    public var stack: [String] { path.filter { $0.documentID == visit.documentID }.compactMap(\.screenID) }
    public let registry: Registry
    public private(set) var drafts = Drafts()
    private let origin: URL
    private var page: URL { visit.url }
    @Published fileprivate var root: Visit
    @Published private var path: [Visit] = []
    fileprivate var visit: Visit { path.last ?? root }
    private enum Move { case replace, push, refresh }
    private var move = Move.replace
    private var destination: URL
    private var stream: URL?
    private let plugin: RuntimePlugin?
    private let session: URLSession
    private let headers: (URL, String) -> [String: String]
    private let onResponse: (HTTPURLResponse, URL?) -> Void
    private var closed = false

    public init(origin: URL, registry: Registry = Registry(), plugin: RuntimePlugin? = nil,
                configuration: URLSessionConfiguration = .default,
                headers: @escaping (URL, String) -> [String: String] = { _, _ in [:] },
                onResponse: @escaping (HTTPURLResponse, URL?) -> Void = { _, _ in }) {
        session = URLSession(configuration: configuration, delegate: NoRedirect(), delegateQueue: nil)
        self.headers = headers
        self.onResponse = onResponse
        self.origin = origin
        self.root = Visit(origin)
        self.destination = origin
        self.registry = registry
        self.plugin = plugin
        plugin?.install(in: registry)
    }

    deinit { session.invalidateAndCancel() }

    /// Retire this runtime before changing accounts. Cookie ownership stays with the host.
    public func close() {
        guard !closed else { return }
        closed = true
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

    private func resolve(_ path: String, relativeTo base: URL? = nil) throws -> URL {
        guard let url = URL(string: path, relativeTo: base ?? page)?.absoluteURL,
              ["http", "https"].contains(url.scheme ?? ""), url.scheme == origin.scheme,
              url.host == origin.host, url.port == origin.port, url.user == nil, url.password == nil
        else { throw URLError(.badURL) }
        return url
    }

    private func request(_ url: URL, method: String = "GET", accept: String = hxml) -> URLRequest {
        var result = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 35)
        result.httpMethod = method
        for (key, value) in headers(url, method) { result.setValue(value, forHTTPHeaderField: key) }
        result.setValue(accept, forHTTPHeaderField: "Accept")
        return result
    }

    private enum HTTPFailure: Error {
        case rejected, seeOther(URL)
    }

    private func check(_ response: URLResponse, _ type: String) throws {
        guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        var redirect: URL?
        if (300..<400).contains(http.statusCode), let location = http.value(forHTTPHeaderField: "Location"),
           !location.isEmpty { redirect = try? resolve(location, relativeTo: http.url) }
        onResponse(http, redirect)
        guard !closed else { throw CancellationError() }
        if http.statusCode == 422 { throw HTTPFailure.rejected }
        if http.statusCode == 303, let redirect { throw HTTPFailure.seeOther(redirect) }
        guard http.statusCode == 200, response.mimeType?.lowercased() == type
        else { throw URLError(.badServerResponse) }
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
        Binding(get: { self.path }, set: { entries in
            guard self.path.starts(with: entries) else { return }
            self.pop(to: entries.count)
        })
    }

    public func back() {
        if canGoBack { pop(to: path.count - 1) }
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
        switch action["action"] {
        case "navigate": navigate(action)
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
            Task { if await submit(action, items: fields) { back() } }
        default: print("Unsupported HXML action: \(action["action"])")
        }
    }

    // Scope the connection to .task(id: runtime.revision) on the host view.
    public func connect() async {
        guard !closed else { return }
        let current = revision
        if loading {
            let target = destination
            do {
                let (data, response) = try await session.data(for: request(resolve(target.absoluteString)))
                guard !Task.isCancelled, current == revision else { return }
                try check(response, hxml)
                let doc = try Document.parse(data)
                let screens = doc.children.filter { $0.tag == "screen" }
                guard doc.tag == "doc", !screens.isEmpty, screens.allSatisfy({ $0.child("body") != nil }) else {
                    throw URLError(.cannotParseResponse)
                }
                if case .refresh = move, let id = visit.screenID, doc.body(id) == nil {
                    throw URLError(.cannotParseResponse)
                }
                let live = try plugin?.begin(doc)
                switch move {
                case .push: path.append(Visit(target))
                case .refresh: break
                case .replace:
                    if path.isEmpty { root = Visit(target) }
                    else { path[path.count - 1] = Visit(target) }
                }
                updateIssue = nil
                drafts = Drafts()
                document = doc
                reconnecting = false
                stream = nil
                if let path = live, !path.isEmpty {
                    stream = try? resolve(path, relativeTo: target)
                    if stream == nil { print("Ignoring invalid stream URL") }
                }
            } catch {
                guard !Task.isCancelled, current == revision else { return }
                navigationFailed = true
            }
            loading = false
        }
        // A failed navigation or a reappearing host resumes the displayed
        // document's stream without reinitializing its signals or drafts.
        guard let live = stream else { return }
        while !Task.isCancelled && current == revision {
            do {
                try await subscribe(live, current)
            } catch {
                guard !Task.isCancelled && current == revision else { return }
                reconnecting = true
            }
            try? await Task.sleep(for: .seconds(2))
        }
    }

    private func subscribe(_ live: URL, _ current: UUID) async throws {
        let (bytes, response) = try await session.bytes(for: request(live, accept: "text/event-stream, \(hxml)"))
        guard !Task.isCancelled, current == revision else { return }
        try check(response, "text/event-stream")
        var event = ""
        var data: [String] = []
        var line = Data()
        for try await byte in bytes {
            if byte == 13 { continue }
            if byte != 10 { line.append(byte); continue }
            try Task.checkCancellation()
            guard current == revision else { return }
            let text = String(decoding: line, as: UTF8.self)
            line.removeAll(keepingCapacity: true)
            if text.hasPrefix("event:") { event = text.dropFirst(6).trimmingCharacters(in: .whitespaces) }
            if text.hasPrefix("data:") { data.append(String(text.dropFirst(text.hasPrefix("data: ") ? 6 : 5))) }
            if !text.isEmpty { continue }
            if reconnecting { reconnecting = false }
            if !data.isEmpty {
                do {
                    if let region = try plugin?.receive(event: event, data: data) {
                        if document?.replace(region) == true { drafts.resetVisibility(in: region) }
                        else { NSLog("Bracket: Missing patch target %@", region.id) }
                    }
                } catch { NSLog("Bracket: Skipping invalid %@ patch", event) }
            }
            event = ""
            data.removeAll(keepingCapacity: true)
        }
        throw URLError(.networkConnectionLost)
    }

    @discardableResult
    public func submit(_ action: Element, values: [String: String] = [:]) async -> Bool {
        await submit(action, items: values.map { URLQueryItem(name: $0.key, value: $0.value) })
    }

    private func submit(_ action: Element, items: [URLQueryItem]) async -> Bool {
        guard !closed, action["action"] == "replace", ["post", "put"].contains(action["verb"]),
              !saving, !loading else { return false }
        updateIssue = nil
        saving = true
        let sender = visit
        defer { saving = false }
        do {
            var write = try request(resolve(action["href"]), method: action["verb"].uppercased(), accept: fragmentType)
            if let body = try plugin?.body(for: action) {
                write.setValue("application/json", forHTTPHeaderField: "Content-Type")
                write.httpBody = body
            } else {
                write.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
                var fields = URLComponents()
                fields.queryItems = items
                write.httpBody = fields.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B").data(using: .utf8)
            }
            let (data, response) = try await session.data(for: write)
            guard !closed, sender == visit else { return false }
            try check(response, fragmentType)
            let fragment = try Document.parse(data)
            guard fragment["id"] == action["target"], !fragment["id"].isEmpty else {
                throw URLError(.cannotParseResponse)
            }
            // A filtered stream can remove the target before its write returns.
            guard var next = document, next.replace(fragment) else { return false }
            try plugin?.submitted(fragment)
            document = next
            drafts.clear(fragment["id"])
            drafts.resetVisibility(in: fragment)
            return fragment.children.contains {
                $0.tag == "behavior" && $0["trigger"] == "load" && $0["action"] == "back"
            }
        } catch HTTPFailure.rejected {
            updateIssue = .updateRejected
            return false
        } catch HTTPFailure.seeOther(let target) {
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

public struct RuntimeNotice: View {
    @ObservedObject private var runtime: Runtime
    public init(_ runtime: Runtime) { self.runtime = runtime }
    public var body: some View {
        if let issue = runtime.issue {
            HStack {
                Text(issue.message)
                switch issue {
                case .navigation: Button("Retry") { runtime.retryNavigation() }.disabled(runtime.saving)
                case .updateRejected, .updateUnconfirmed: Button("Dismiss") { runtime.dismissUpdateNotice() }
                case .reconnecting: ProgressView()
                }
            }
            .font(.subheadline)
        }
    }
}

public struct RemoteScreen: View {
    @ObservedObject private var runtime: Runtime
    public init(_ runtime: Runtime) { self.runtime = runtime }
    public var body: some View {
        NavigationStack(path: runtime.navigationPath) {
            page(runtime.root)
                .navigationDestination(for: Visit.self) { page($0) }
        }
        .task(id: runtime.revision) { await runtime.connect() }
    }

    private func page(_ visit: Visit) -> some View {
        VStack {
            if runtime.loading || runtime.saving { ProgressView() }
            RuntimeNotice(runtime)
            if let screen = runtime.screen(for: visit) {
                HXMLView(screen, registry: runtime.registry, drafts: runtime.drafts,
                         scrollable: true, follow: runtime.follow)
                    .disabled(runtime.saving || runtime.loading)
                    .id(visit.id)
            }
        }
    }
}
