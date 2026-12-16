import SwiftUI
import PhotosUI
import ImageIO
import UniformTypeIdentifiers
import Bracket

extension Registry {
    func installSelection() {
        field(controlsNamespace, "file-picker") { node, value, context in
            FilePicker(node: node, value: value, uploadFile: context.uploadFile)
        }
        field(controlsNamespace, "photo-picker") { node, value, _ in
            PhotoPicker(node: node, value: value)
        }
    }
}

private struct FilePicker: View {
    let node: Element
    @Binding var value: String
    @State private var showing = false
    @State private var preview: String?
    let uploadFile: (String, String, String, Data, String?) async -> Void
    @State private var uploading = false
    @State private var error = ""
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(uploading ? "Uploading…" : (node["label"].isEmpty ? "Choose file" : node["label"])) { showing = true }
                .disabled(uploading)
                .fileImporter(isPresented: $showing, allowedContentTypes: allowedTypes) { result in
                    if case .success(let url) = result {
                        value = url.lastPathComponent
                        preview = url.pathExtension.lowercased()
                        guard !node["upload"].isEmpty else { return }
                        uploading = true
                        error = ""
                        Task {
                            defer { uploading = false }
                            do {
                                let scoped = url.startAccessingSecurityScopedResource()
                                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                                let handle = try FileHandle(forReadingFrom: url)
                                defer { try? handle.close() }
                                guard let bytes = try handle.read(upToCount: maxUploadSize + 1) else {
                                    throw URLError(.cannotOpenFile)
                                }
                                guard !bytes.isEmpty, bytes.count <= maxUploadSize else { throw URLError(.dataLengthExceedsMaximum) }
                                let type = UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "application/octet-stream"
                                await uploadFile(node["upload"], url.lastPathComponent, type, bytes, node["target"].isEmpty ? nil : node["target"])
                            } catch {
                                self.error = "Couldn’t upload the file."
                            }
                        }
                    }
                }
            if let preview { Label(value, systemImage: preview == "pdf" ? "doc.text" : "doc") }
            if !error.isEmpty { Text(error).foregroundStyle(.red) }
        }
    }
    init(node: Element, value: Binding<String>, uploadFile: @escaping (String, String, String, Data, String?) async -> Void) {
        self.node = node
        _value = value
        self.uploadFile = uploadFile
    }
    private var allowedTypes: [UTType] {
        let accepted = node["accept"].split(separator: ",").compactMap { item -> UTType? in
            let type = String(item).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            if type == "image/*" { return .image }
            if type == "application/pdf" || type == ".pdf" { return .pdf }
            return UTType(filenameExtension: type.trimmingCharacters(in: CharacterSet(charactersIn: ".")))
        }
        if !accepted.isEmpty { return accepted }
        return node["upload"].isEmpty ? [.item] : [.image, .pdf]
    }
    private var maxUploadSize: Int {
        guard let requested = Int(node["max-size"]), requested > 0 else { return 10 * 1024 * 1024 }
        return min(requested, 10 * 1024 * 1024)
    }
}

private struct PhotoPicker: View {
    let node: Element
    @Binding var value: String
    @State private var selection: PhotosPickerItem?
    @State private var image: Image?
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            PhotosPicker(node["label"].isEmpty ? "Choose photo" : node["label"], selection: $selection, matching: .images)
            if let image { image.resizable().scaledToFit().frame(maxHeight: 180).clipShape(RoundedRectangle(cornerRadius: 12)) }
        }
        .task(id: selection) {
            guard let item = selection else { return }
            value = "Photo selected"
            image = nil
            let options: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: 512
            ]
            guard let data = try? await item.loadTransferable(type: Data.self), !Task.isCancelled,
                  let source = CGImageSourceCreateWithData(data as CFData, nil),
                  let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return }
            image = Image(uiImage: UIImage(cgImage: thumbnail))
        }
    }
}
