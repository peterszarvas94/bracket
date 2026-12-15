import Foundation
import Bracket

let hxml = "application/vnd.hyperview+xml"
private let fragmentType = "application/vnd.hyperview_fragment+xml"
private let formAllowed = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~")

private func originComponents(_ url: URL) -> URLComponents? {
    guard let components = URLComponents(url: url, resolvingAgainstBaseURL: false),
          let scheme = components.scheme?.lowercased(), ["http", "https"].contains(scheme),
          let host = components.host, !host.isEmpty,
          components.user == nil, components.password == nil else { return nil }
    if let port = components.port, !(1...65535).contains(port) { return nil }
    return components
}

internal func validOrigin(_ url: URL) -> Bool {
    originComponents(url) != nil
}

private func sameOrigin(_ url: URL, _ origin: URL) -> Bool {
    guard let current = originComponents(url), let base = originComponents(origin),
          let scheme = current.scheme?.lowercased(), scheme == base.scheme?.lowercased(),
          let host = current.host?.lowercased(), host == base.host?.lowercased()
    else { return false }
    let defaultPort = scheme == "https" ? 443 : 80
    return (current.port ?? defaultPort) == (base.port ?? defaultPort)
}

private func formEncode(_ value: String) -> String {
    value.addingPercentEncoding(withAllowedCharacters: formAllowed) ?? ""
}

private func formBody(_ items: [URLQueryItem]) -> Data {
    Data(items.map { "\(formEncode($0.name))=\(formEncode($0.value ?? ""))" }.joined(separator: "&").utf8)
}

final class NoRedirect: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

enum HTTPFailure: Error {
    case rejected, seeOther(URL)
}

extension Runtime {
    func resolve(_ path: String, relativeTo base: URL? = nil) throws -> URL {
        guard let url = URL(string: path, relativeTo: base ?? page)?.absoluteURL,
              sameOrigin(url, origin) else { throw URLError(.badURL) }
        return url
    }

    func request(_ url: URL, method: String = "GET", accept: String) -> URLRequest {
        var result = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 35)
        result.httpMethod = method
        for (key, value) in headers(url, method) { result.setValue(value, forHTTPHeaderField: key) }
        result.setValue("ios", forHTTPHeaderField: "Bracket-Platform")
        result.setValue(accept, forHTTPHeaderField: "Accept")
        return result
    }

    func check(_ response: URLResponse, _ type: String) throws {
        try Task.checkCancellation()
        guard let http = response as? HTTPURLResponse, !closed else { throw URLError(.badServerResponse) }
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

    func fetch(_ url: URL, method: String = "GET", items: [URLQueryItem] = [], json: Data? = nil) async throws -> Element {
        let expected = method == "GET" ? hxml : fragmentType
        var request = request(url, method: method, accept: expected)
        if let json {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = json
        } else if method != "GET" {
            request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
            request.httpBody = formBody(items)
        }
        let (data, response) = try await session.data(for: request)
        try check(response, expected)
        let result = try Document.parse(data)
        if method == "GET" {
            let screens = result.children.filter { $0.tag == "screen" }
            guard result.tag == "doc", !screens.isEmpty, screens.allSatisfy({ $0.child("body") != nil }) else {
                throw URLError(.cannotParseResponse)
            }
        }
        return result
    }
}
