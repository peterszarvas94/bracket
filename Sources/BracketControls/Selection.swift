import SwiftUI
import PhotosUI
import ImageIO
import UniformTypeIdentifiers
import Bracket

extension Registry {
    func installSelection() {
        field(controlsNamespace, "file-picker") { node, value, _ in
            FilePicker(node: node, value: value)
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
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(node["label"].isEmpty ? "Choose file" : node["label"]) { showing = true }
                .fileImporter(isPresented: $showing, allowedContentTypes: [.item]) { result in
                    if case .success(let url) = result {
                        value = url.lastPathComponent
                        preview = url.pathExtension.lowercased()
                    }
                }
            if let preview { Label(value, systemImage: preview == "pdf" ? "doc.text" : "doc") }
        }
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
