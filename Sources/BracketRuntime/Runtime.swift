import SwiftUI
import Bracket

private let hxml = "application/vnd.hyperview+xml"
private let fragmentType = "application/vnd.hyperview_fragment+xml"

@MainActor public protocol RuntimePlugin: AnyObject {
    func install(in registry: Registry)
    func begin(_ document: Element) -> String?
    func receive(event: String, data: [String]) throws -> Element?
    func body(for action: Element) throws -> Data?
    func submitted(_ fragment: Element)
}

private final class NoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

@MainActor public final class Runtime: ObservableObject {
    @Published public private(set) var document: Element?
    @Published public private(set) var revision = UUID()
    @Published public private(set) var saving = false
    @Published public private(set) var loading = true
    @Published public private(set) var error: String?
    @Published public private(set) var stack: [String] = []
    public let registry: Registry
    public private(set) var drafts = Drafts()
    private let origin: URL
    private var page: URL
    private let plugin: RuntimePlugin?
    private let session = URLSession(configuration: .default, delegate: NoRedirect(), delegateQueue: nil)

    public init(origin: URL, registry: Registry = Registry(), plugin: RuntimePlugin? = nil) {
        self.origin = origin
        self.page = origin
        self.registry = registry
        self.plugin = plugin
        plugin?.install(in: registry)
    }

    deinit { session.invalidateAndCancel() }

    public var screen: Element? {
        document?.children.first { $0.tag == "screen" && $0["id"] == stack.last } ?? document?.child("screen")
    }

    private func request(_ path: String, accept: String = hxml) throws -> URLRequest {
        guard let url = URL(string: path, relativeTo: page)?.absoluteURL,
              ["http", "https"].contains(url.scheme ?? ""), url.scheme == origin.scheme,
              url.host == origin.host, url.port == origin.port else { throw URLError(.badURL) }
        var result = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 35)
        result.setValue(accept, forHTTPHeaderField: "Accept")
        return result
    }

    private func check(_ response: URLResponse) throws {
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
    }

    public func navigate(_ link: Element? = nil) {
        guard !saving else { return }
        if let link {
            guard link["action"] == "navigate", !loading,
                  let target = try? request(link["href"]).url else { return }
            page = target
        }
        error = nil
        loading = true
        revision = UUID()
    }

    public func back() {
        if !saving && !stack.isEmpty { stack.removeLast() }
    }

    public func follow(_ action: Element, form: Element? = nil) {
        guard !saving && !loading else { return }
        switch action["action"] {
        case "navigate": navigate(action)
        case "back": back()
        case "push":
            if action["href"].hasPrefix("#"), document?.body(action.destination) != nil {
                stack.append(action.destination)
            }
        case "replace":
            var values: [String: String] = [:]
            for field in form?.children ?? [] where !field["name"].isEmpty {
                let input = registry.properties(field).input ?? drafts.binding(form, field)
                values[field["name"]] = input.wrappedValue
            }
            Task { if await submit(action, values: values) { back() } }
        default: print("Unsupported HXML action: \(action["action"])")
        }
    }

    // Scope the connection to .task(id: runtime.revision) on the host view.
    public func connect() async {
        let current = revision
        do {
            let (data, response) = try await session.data(for: request(page.absoluteString))
            try Task.checkCancellation()
            guard current == revision else { return }
            try check(response)
            let doc = try Document.parse(data)
            guard doc.tag == "doc", doc.child("screen")?.child("body") != nil else {
                throw URLError(.cannotParseResponse)
            }
            let stream = plugin?.begin(doc)
            drafts = Drafts()
            stack = []
            document = doc
            loading = false
            guard let stream, !stream.isEmpty else { return }
            let live = try request(stream, accept: "text/event-stream, \(hxml)")
            while !Task.isCancelled && current == revision {
                do {
                    try await subscribe(live, current)
                } catch {
                    guard !Task.isCancelled && current == revision else { return }
                    self.error = "Reconnecting…"
                }
                try await Task.sleep(for: .seconds(2))
            }
        } catch {
            guard !Task.isCancelled && current == revision else { return }
            self.error = "Couldn’t load the screen."
            loading = false
        }
    }

    private func subscribe(_ live: URLRequest, _ current: UUID) async throws {
        let (bytes, response) = try await session.bytes(for: live)
        try check(response)
        guard response.mimeType == "text/event-stream" else { throw URLError(.badServerResponse) }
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
            if error == "Reconnecting…" { error = nil }
            if !data.isEmpty {
                do {
                    if let region = try plugin?.receive(event: event, data: data),
                       document?.replace(region) != true { print("Missing patch target: \(region.id)") }
                } catch { print("Skipping invalid \(event) patch") }
            }
            event = ""
            data.removeAll(keepingCapacity: true)
        }
        throw URLError(.networkConnectionLost)
    }

    @discardableResult
    public func submit(_ action: Element, values: [String: String] = [:]) async -> Bool {
        guard action["action"] == "replace", action["verb"] == "post", !saving, !loading else { return false }
        saving = true
        defer { saving = false }
        do {
            var post = try request(action["href"], accept: fragmentType)
            post.httpMethod = "POST"
            if let body = try plugin?.body(for: action) {
                post.setValue("application/json", forHTTPHeaderField: "Content-Type")
                post.httpBody = body
            } else {
                post.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
                var fields = URLComponents()
                fields.queryItems = values.map { URLQueryItem(name: $0.key, value: $0.value) }
                post.httpBody = fields.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B").data(using: .utf8)
            }
            let (data, response) = try await session.data(for: post)
            try check(response)
            let fragment = try Document.parse(data)
            guard fragment["id"] == action["target"], !fragment["id"].isEmpty else {
                throw URLError(.cannotParseResponse)
            }
            // A filtered stream can remove the target before its POST returns.
            guard document?.replace(fragment) == true else { return false }
            drafts.clear(fragment["id"])
            plugin?.submitted(fragment)
            return fragment.children.contains {
                $0.tag == "behavior" && $0["trigger"] == "load" && $0["action"] == "back"
            }
        } catch {
            self.error = "Couldn’t confirm the update."
            return false
        }
    }
}

public struct RemoteScreen: View {
    @ObservedObject private var runtime: Runtime
    public init(_ runtime: Runtime) { self.runtime = runtime }
    public var body: some View {
        VStack {
            if runtime.loading || runtime.saving { ProgressView() }
            if let error = runtime.error { Button("\(error) Retry") { runtime.navigate() } }
            if let screen = runtime.screen {
                ScrollView {
                    HXMLView(screen, registry: runtime.registry, drafts: runtime.drafts, follow: runtime.follow)
                        .disabled(runtime.saving || runtime.loading)
                }
            }
        }
        .task(id: runtime.revision) { await runtime.connect() }
    }
}
