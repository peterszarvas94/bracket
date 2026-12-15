import SwiftUI

public extension View {
    /// Keep a custom host's requests and optional subscription scoped to its view.
    @MainActor func bracketTasks(_ runtime: Runtime) -> some View {
        task(id: runtime.revision) { await runtime.connect() }
            .task(id: runtime.liveDocument) { await runtime.listen() }
    }
}

private extension Runtime {
    func listen() async {
        guard let live = stream, let id = liveDocument else { return }
        while !Task.isCancelled && liveDocument == id {
            do {
                try await subscribe(live, id)
            } catch {
                guard !Task.isCancelled && liveDocument == id else { return }
                reconnecting = true
            }
            try? await Task.sleep(for: .seconds(2))
        }
    }

    func subscribe(_ live: URL, _ id: UUID) async throws {
        let (bytes, response) = try await session.bytes(for: request(live, accept: "text/event-stream, \(hxml)"))
        guard liveDocument == id else { return }
        try check(response, "text/event-stream")
        guard liveDocument == id else { return }
        reconnecting = false
        var event = ""
        var data: [String] = []
        var line = Data()
        // SSE needs empty lines to delimit events; AsyncBytes.lines drops them.
        for try await byte in bytes {
            if byte == 13 { continue }
            if byte != 10 { line.append(byte); continue }
            try Task.checkCancellation()
            guard liveDocument == id else { return }
            let text = String(decoding: line, as: UTF8.self)
            line.removeAll(keepingCapacity: true)
            if text.hasPrefix("event:") { event = text.dropFirst(6).trimmingCharacters(in: .whitespaces) }
            if text.hasPrefix("data:") { data.append(String(text.dropFirst(text.hasPrefix("data: ") ? 6 : 5))) }
            if !text.isEmpty { continue }
            if !data.isEmpty {
                do {
                    if let region = try plugin?.receive(event: event, data: data) { try apply(region) }
                } catch { NSLog("Bracket: Skipping invalid %@ patch", event) }
            }
            event = ""
            data.removeAll(keepingCapacity: true)
        }
        throw URLError(.networkConnectionLost)
    }
}
