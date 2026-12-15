import Foundation

public let hxmlNamespace = "https://hyperview.org/hyperview"
public let alertNamespace = "https://hyperview.org/hyperview-alert"

public func qualified(_ namespace: String, _ local: String) -> String {
    namespace.isEmpty ? local : "{\(namespace)}\(local)"
}

public struct Element: Identifiable {
    public let tag: String
    public let attributes: [String: String]
    public private(set) var children: [Element] = []
    public fileprivate(set) var text = ""

    public subscript(_ name: String) -> String { attributes[name] ?? "" }
    public subscript(_ namespace: String, _ name: String) -> String { self[qualified(namespace, name)] }
    public var id: String { attributes["id"] ?? attributes["href"] ?? attributes["name"] ?? attributes["value"] ?? tag }
    public var destination: String { String(self["href"].dropFirst()) }
    public func child(_ tag: String) -> Element? { children.first { $0.tag == tag } }
    // Keep the parsed tree intact for ID-based replacements. An items wrapper
    // contributes rows, not another layout container or a new key scope.
    var listRows: [Element] {
        var rows: [Element] = []
        func appendRow(_ child: Element) {
            if child.tag == "item" || (tag == "section-list" && child.tag == "section-title") {
                rows.append(child)
            }
        }
        for child in children {
            if child.tag == "items" { child.children.forEach(appendRow) }
            else { appendRow(child) }
        }
        return rows
    }

    public func body(_ id: String) -> Element? { children.first { $0["id"] == id }?.child("body") }
    public var press: Element? {
        if !self["action"].isEmpty && ["", "press"].contains(self["trigger"]) { return self }
        return children.first { $0.tag == "behavior" && ["", "press"].contains($0["trigger"]) }
    }

    fileprivate mutating func append(_ child: Element) { children.append(child) }

    @discardableResult
    public mutating func replace(_ fragment: Element) -> Bool {
        guard !fragment["id"].isEmpty else { return false }
        if self["id"] == fragment["id"] {
            self = fragment
            return true
        }
        for i in children.indices where children[i].replace(fragment) { return true }
        return false
    }
}

public final class Document: NSObject, XMLParserDelegate {
    private var stack: [Element] = []
    private var prefixes: [String: [String]] = [:]

    private static func includes(_ element: Element) -> Bool {
        element.attributes["platform"].map { $0 == "ios" } ?? true
    }

    public static func parse(_ data: Data) throws -> Element {
        guard let xml = String(data: data, encoding: .utf8), !xml.contains("<!DOCTYPE") else {
            throw URLError(.cannotParseResponse)
        }
        let reader = Document()
        let parser = XMLParser(data: data)
        parser.shouldProcessNamespaces = true
        parser.shouldReportNamespacePrefixes = true
        parser.shouldResolveExternalEntities = false
        parser.delegate = reader
        guard parser.parse(), reader.stack.count == 1, let root = reader.stack.first, includes(root) else {
            throw URLError(.cannotParseResponse)
        }
        return root
    }

    public func parser(_ parser: XMLParser, didStartMappingPrefix prefix: String, toURI uri: String) {
        prefixes[prefix, default: []].append(uri)
    }

    public func parser(_ parser: XMLParser, didEndMappingPrefix prefix: String) {
        prefixes[prefix]?.removeLast()
    }

    public func parser(_ parser: XMLParser, didStartElement name: String, namespaceURI: String?,
                qualifiedName: String?, attributes: [String: String]) {
        guard stack.count < 128 else { parser.abortParsing(); return }
        var attrs: [String: String] = [:]
        for (key, value) in attributes {
            let pair = key.split(separator: ":", maxSplits: 1)
            if pair.count == 2, let ns = prefixes[String(pair[0])]?.last {
                attrs[qualified(ns, String(pair[1]))] = value
            } else { attrs[key] = value }
        }
        let tag = namespaceURI == hxmlNamespace ? name : qualified(namespaceURI ?? "", name)
        stack.append(Element(tag: tag, attributes: attrs))
    }

    public func parser(_ parser: XMLParser, foundCharacters string: String) {
        if !stack.isEmpty { stack[stack.count - 1].text += string }
    }

    public func parser(_ parser: XMLParser, didEndElement name: String, namespaceURI: String?, qualifiedName: String?) {
        if stack.count > 1 {
            let child = stack.removeLast()
            if Self.includes(child) { stack[stack.count - 1].append(child) }
        }
    }
}
