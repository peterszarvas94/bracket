import SwiftUI
import Bracket
import BracketRuntime

public let datastarNamespace = "urn:bracket:datastar"
private typealias Object = [String: Any]

private func path(_ reference: String) -> [String]? {
    guard reference.range(of: #"^\$[A-Za-z_]\w*(\.[A-Za-z_]\w*)*$"#, options: .regularExpression) != nil
        else { return nil }
    return reference.dropFirst().split(separator: ".").map(String.init)
}

private func merge(_ delta: Object, into old: Object, missing: Bool) -> Object {
    var result = old
    for (key, value) in delta {
        if let nested = value as? Object {
            if missing && old[key] != nil && !(old[key] is Object) { continue }
            result[key] = merge(nested, into: old[key] as? Object ?? [:], missing: missing)
        } else if !missing || old[key] == nil {
            result[key] = value is NSNull ? nil : value
        }
    }
    return result
}

@Observable public final class Signals {
    private var values: Object = [:]
    public init() {}

    public func patch(_ delta: [String: Any], onlyIfMissing: Bool = false) {
        values = merge(delta, into: values, missing: onlyIfMissing)
    }

    public subscript(_ reference: String) -> Any? {
        get {
            guard let keys = path(reference) else { return nil }
            var value: Any? = values
            for key in keys { value = (value as? Object)?[key] }
            return value
        }
        set {
            guard let keys = path(reference) else { return }
            patch(nested(keys, newValue ?? NSNull()))
        }
    }

    private func nested(_ keys: [String], _ value: Any) -> Object {
        var result: Object = [keys.last!: value]
        for key in keys.dropLast().reversed() { result = [key: result] }
        return result
    }

    fileprivate func select(_ names: String) throws -> Data {
        var result: Object = [:]
        for name in names.split(separator: " ").map(String.init) {
            guard let keys = path(name) else { throw URLError(.badURL) }
            if let value = self[name] { result = merge(nested(keys, value), into: result, missing: false) }
        }
        return try JSONSerialization.data(withJSONObject: result)
    }

    fileprivate func clear() { values = [:] }
}

public final class Datastar: RuntimePlugin {
    public let signals = Signals()
    public init() {}

    public func install(in registry: Registry) {
        let state = signals
        registry.attribute(datastarNamespace, "text") { ref, props in
            if let value = state[ref] { props.text = String(describing: value) }
        }
        registry.attribute(datastarNamespace, "show") { ref, props in props.visible = state[ref] as? Bool ?? false }
        registry.attribute(datastarNamespace, "disabled") { ref, props in props.disabled = state[ref] as? Bool ?? false }
        registry.attribute(datastarNamespace, "bind") { ref, props in
            props.input = Binding(get: { state[ref] as? String ?? "" }, set: { state[ref] = $0 })
        }
    }

    public func clear() { signals.clear() }

    private func apply(_ root: Element, reset: Bool) throws {
        let seed = root[datastarNamespace, "signals"]
        var delta: Object = [:]
        if !seed.isEmpty {
            guard let object = try JSONSerialization.jsonObject(with: Data(seed.utf8)) as? Object
            else { throw URLError(.cannotParseResponse) }
            delta = object
        }
        if reset { signals.clear() }
        signals.patch(delta)
        bind(root)
    }

    public func begin(_ document: Element) throws -> String? {
        try apply(document, reset: true)
        return document[datastarNamespace, "stream"]
    }

    // Explicit form responses own their fields. Background patches never reset drafts.
    public func submitted(_ fragment: Element) throws {
        try apply(fragment, reset: false)
    }

    private func bind(_ fragment: Element) {
        let ref = fragment[datastarNamespace, "bind"]
        if !ref.isEmpty { signals[ref] = fragment["value"] }
        for child in fragment.children { bind(child) }
    }

    public func body(for action: Element) throws -> Data? {
        let names = action[datastarNamespace, "send"]
        return names.isEmpty ? nil : try signals.select(names)
    }

    public func receive(event: String, data: [String]) throws -> Element? {
        var lines: [String] = []
        var missing = false
        for row in data {
            let pair = row.split(separator: " ", maxSplits: 1, omittingEmptySubsequences: false)
            guard !pair[0].isEmpty else { throw URLError(.cannotParseResponse) }
            let value = pair.count == 2 ? String(pair[1]) : ""
            switch (event, pair[0]) {
            case ("datastar-patch-elements", "elements"), ("datastar-patch-signals", "signals"):
                lines.append(value)
            case ("datastar-patch-elements", "mode") where value == "outer": break
            case ("datastar-patch-signals", "onlyIfMissing"): missing = value == "true"
            default: throw URLError(.cannotParseResponse)
            }
        }
        let payload = Data(lines.joined(separator: "\n").utf8)
        if event == "datastar-patch-signals" {
            guard let delta = try JSONSerialization.jsonObject(with: payload) as? Object else {
                throw URLError(.cannotParseResponse)
            }
            signals.patch(delta, onlyIfMissing: missing)
            return nil
        }
        let node = try Document.parse(payload)
        guard !node["id"].isEmpty, node.tag != "script" else { throw URLError(.cannotParseResponse) }
        return node
    }
}
