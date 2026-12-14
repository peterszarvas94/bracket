import Bracket
import PDFKit
import SwiftUI
import UniformTypeIdentifiers

extension Registry {
    func installFiles(headers: @escaping () -> [String: String]) {
        element("urn:bandcash:files", "attach") { node, context in
            let path = node["href"]
            guard path.wholeMatch(of: #/\/groups\/[\w-]+\/events\/[\w-]+\/files/#) != nil,
                  node["action"] == "navigate" else { return AnyView(EmptyView()) }
            return AnyView(Attachment(path: path, headers: headers, refresh: { context.send(node) }).id(path))
        }
        element("urn:bandcash:files", "statement") { node, _ in
            let path = node["href"]
            guard path.wholeMatch(of: #/\/groups\/[\w-]+\/me\/statement\/pdf/#) != nil else {
                return AnyView(EmptyView())
            }
            return AnyView(Statement(path: path).id(path))
        }
    }
}

private enum FileError: Error { case invalid, denied, uncertain }

// Keep the signed-in cookie jar, but never cache a private response or
// follow a redirect with the selected file.
private func transfer(_ request: URLRequest, redirect: String? = nil) async throws -> (Data, HTTPURLResponse) {
    let configuration = URLSessionConfiguration.default
    configuration.urlCache = nil
    configuration.timeoutIntervalForRequest = 20
    let session = URLSession(configuration: configuration, delegate: StopRedirects(), delegateQueue: nil)
    defer { session.invalidateAndCancel() }
    let (data, response) = try await session.data(for: request)
    guard let http = response as? HTTPURLResponse else { throw FileError.uncertain }
    if [401, 403, 404].contains(http.statusCode) ||
        (300..<400).contains(http.statusCode) && http.value(forHTTPHeaderField: "Location") != redirect {
        throw FileError.denied
    }
    if http.statusCode == 422 { throw FileError.invalid }
    return (data, http)
}

private func multipart(_ url: URL, boundary: String) async throws -> Data {
    let scoped = url.startAccessingSecurityScopedResource()
    defer { if scoped { url.stopAccessingSecurityScopedResource() } }
    let file = try FileHandle(forReadingFrom: url)
    defer { try? file.close() }
    let limit = 10 << 20
    guard let bytes = try file.read(upToCount: limit + 1), !bytes.isEmpty, bytes.count <= limit else {
        throw FileError.invalid
    }
    let name = url.lastPathComponent.replacing(#/[\x00-\x1f"\\]/#, with: "_")
    var body = Data("--\(boundary)\r\nContent-Disposition: form-data; name=\"file\"; filename=\"\(name)\"\r\nContent-Type: application/octet-stream\r\n\r\n".utf8)
    body.append(bytes)
    body.append(Data("\r\n--\(boundary)--\r\n".utf8))
    return body
}

private struct Attachment: View {
    let path: String
    let headers: () -> [String: String]
    let refresh: () -> Void
    @State private var picking = false
    @State private var selection: URL?
    @State private var message = ""
    @State private var uncertain = false

    var body: some View {
        VStack {
            if !message.isEmpty { Text(message) }
            if uncertain {
                Button("Check files", action: refresh)
            } else if selection != nil {
                ProgressView("Uploading…")
            } else {
                Button("Attach file") { picking = true }.bandcashPrimaryButton()
            }
        }
        .fileImporter(isPresented: $picking, allowedContentTypes: [.pdf, .png, .jpeg]) { result in
            do { selection = try result.get(); message = "" }
            catch { message = "Couldn’t open the file." }
        }
        .task(id: selection) {
            guard let selection else { return }
            defer { self.selection = nil }
            var request = URLRequest(url: origin.appending(path: path + "/upload"))
            request.httpMethod = "POST"
            request.allHTTPHeaderFields = headers()
            let boundary = UUID().uuidString
            request.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
            do {
                request.httpBody = try await multipart(selection, boundary: boundary)
            } catch {
                message = "Choose a readable PDF or image up to 10 MB."
                return
            }
            guard !Task.isCancelled else { return }
            do {
                let (_, response) = try await transfer(request, redirect: path)
                guard response.statusCode == 303, response.value(forHTTPHeaderField: "Location") == path else {
                    throw FileError.uncertain
                }
                if !Task.isCancelled { refresh() }
            } catch FileError.invalid {
                message = "File rejected. Choose a PDF or image up to 10 MB."
            } catch FileError.denied {
                message = "Access denied."
            } catch {
                message = "Upload unconfirmed."
                uncertain = true
            }
        }
    }
}

private struct StatementPDF: Identifiable, Transferable {
    let id = UUID()
    let data: Data
    let name: String

    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .pdf) { (file: StatementPDF) in file.data }
            .suggestedFileName { $0.name }
    }
}

private struct Statement: View {
    let path: String
    @State private var pdf: StatementPDF?
    @State private var loading = false
    @State private var message = ""

    var body: some View {
        VStack {
            if !message.isEmpty { Text(message) }
            if loading { ProgressView() }
            else { Button(message.isEmpty ? "My statement" : "Retry statement") { loading = true } }
        }
        .task(id: loading) {
            guard loading else { return }
            defer { loading = false }
            message = ""
            do {
                var request = URLRequest(url: origin.appending(path: path))
                request.setValue("application/pdf", forHTTPHeaderField: "Accept")
                let (data, response) = try await transfer(request)
                guard response.statusCode == 200, response.mimeType == "application/pdf",
                      data.starts(with: "%PDF-".utf8), let document = PDFDocument(data: data),
                      document.pageCount > 0 else { throw FileError.invalid }
                try Task.checkCancellation()
                pdf = StatementPDF(data: data, name: response.suggestedFilename ?? "Statement.pdf")
            } catch FileError.denied { message = "Access denied." }
            catch { message = "Couldn’t download the statement." }
        }
        .sheet(item: $pdf) { file in
            NavigationStack {
                PreviewPDF(data: file.data)
                    .navigationTitle("My statement")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) { Button("Done") { pdf = nil } }
                        ToolbarItem(placement: .primaryAction) {
                            ShareLink(item: file, preview: SharePreview(file.name)) {
                                Label("Share PDF", systemImage: "square.and.arrow.up")
                            }
                        }
                    }
            }
        }
    }
}

private struct PreviewPDF: UIViewRepresentable {
    let data: Data
    func makeUIView(context: Context) -> PDFView {
        let view = PDFView()
        view.document = PDFDocument(data: data)
        view.autoScales = true
        return view
    }
    func updateUIView(_ view: PDFView, context: Context) {}
}
