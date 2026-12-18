import SwiftUI
import PhotosUI
import ImageIO
import UniformTypeIdentifiers
import UIKit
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
    @State private var cropImage: UIImage?
    @State private var cropName = ""
    @State private var cropType = ""
    @State private var cropPresented = false
    private var uploadError: String { node["error-label"].isEmpty ? "Couldn’t upload the file." : node["error-label"] }
    private var uploadingLabel: String { node["uploading-label"].isEmpty ? "Uploading…" : node["uploading-label"] }
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(uploading ? uploadingLabel : (node["label"].isEmpty ? "Choose file" : node["label"])) { showing = true }
                .disabled(uploading)
                .fileImporter(isPresented: $showing, allowedContentTypes: allowedTypes) { result in
                    if case .success(let url) = result {
                        if !node["upload"].isEmpty && ["square", "free"].contains(node["crop"]) {
                            Task { await prepareCrop(url) }
                            return
                        }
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
                                self.error = uploadError
                            }
                        }
                    }
                }
            .sheet(isPresented: $cropPresented, onDismiss: { cropImage = nil }) {
                if let image = cropImage {
                    CropSheet(image: image, square: node["crop"] == "square",
                              title: node["crop-label"], cancel: node["cancel-label"], use: node["use-label"]) { rect in
                        guard let cropped = image.cropped(to: rect, square: node["crop"] == "square"),
                              let encoded = (cropType == "image/png" ? cropped.pngData() : cropped.jpegData(compressionQuality: 0.9)),
                              encoded.count <= maxUploadSize else {
                            error = uploadError
                            return
                        }
                        Task { await uploadCropped(encoded) }
                    }
                }
            }
            if let preview { Label(value, systemImage: preview == "pdf" ? "doc.text" : "doc") }
            if !error.isEmpty { Text(error).foregroundStyle(.red) }
        }
    }
    @MainActor private func prepareCrop(_ url: URL) async {
        do {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let size = try url.resourceValues(forKeys: [.fileSizeKey]).fileSize
            guard let size, size > 0, size <= 20 * 1024 * 1024,
                  let source = CGImageSourceCreateWithURL(url as CFURL, nil),
                  let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
                  let width = properties[kCGImagePropertyPixelWidth] as? Int,
                  let height = properties[kCGImagePropertyPixelHeight] as? Int,
                  (1...12000).contains(width), (1...12000).contains(height), width * height <= 60_000_000,
                  let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                    kCGImageSourceCreateThumbnailFromImageAlways: true,
                    kCGImageSourceCreateThumbnailWithTransform: true,
                    kCGImageSourceThumbnailMaxPixelSize: 2048
                  ] as CFDictionary) else { throw URLError(.cannotDecodeContentData) }
            let image = UIImage(cgImage: cgImage)
            let hasAlpha = cgImage.alphaInfo != .none && cgImage.alphaInfo != .noneSkipFirst && cgImage.alphaInfo != .noneSkipLast
            let base = url.deletingPathExtension().lastPathComponent
            cropName = (base.isEmpty ? "image" : base) + (hasAlpha ? ".png" : ".jpg")
            cropType = hasAlpha ? "image/png" : "image/jpeg"
            cropImage = image
            cropPresented = true
            error = ""
        } catch { self.error = uploadError }
    }
    @MainActor private func uploadCropped(_ data: Data) async {
        uploading = true
        defer { uploading = false }
        value = cropName
        preview = cropType == "image/png" ? "png" : "jpg"
        await uploadFile(node["upload"], cropName, cropType, data, node["target"].isEmpty ? nil : node["target"])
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

private struct CropSheet: View {
    let image: UIImage
    let square: Bool
    let title: String
    let cancel: String
    let use: String
    let confirm: (CGRect) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var scale: CGFloat = 1
    @State private var offset: CGSize = .zero
    @State private var savedScale: CGFloat = 1
    @State private var savedOffset: CGSize = .zero
    @State private var cropSize: CGSize = .zero
    var body: some View {
        NavigationStack {
            GeometryReader { proxy in
                let ratio = square ? 1 : image.size.width / image.size.height
                let side = max(1, min(proxy.size.width - 40, (proxy.size.height - 40) * ratio))
                let frame = CGSize(width: side, height: side / ratio)
                Color.clear.onAppear { cropSize = frame }
                    .onChange(of: frame) { cropSize = $0 }
                let fit = max(frame.width / image.size.width, frame.height / image.size.height)
                ZStack {
                    Color.black.ignoresSafeArea()
                    Image(uiImage: image).resizable()
                        .frame(width: image.size.width * fit, height: image.size.height * fit)
                        .scaleEffect(scale).offset(boundedOffset(frame))
                        .frame(width: frame.width, height: frame.height).clipped()
                        .contentShape(Rectangle())
                        .gesture(DragGesture().onChanged { offset = CGSize(width: savedOffset.width + $0.translation.width, height: savedOffset.height + $0.translation.height) }.onEnded { _ in savedOffset = boundedOffset(frame); offset = savedOffset })
                        .simultaneousGesture(MagnificationGesture().onChanged { scale = max(1, min(8, savedScale * $0)) }.onEnded { _ in savedScale = scale; savedOffset = boundedOffset(frame); offset = savedOffset })
                        .overlay(Rectangle().stroke(.white.opacity(0.9), lineWidth: 1))
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .navigationTitle(title.isEmpty ? "Crop photo" : title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(cancel.isEmpty ? "Cancel" : cancel) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button(use.isEmpty ? "Use" : use) { confirm(cropRect); dismiss() } }
            }
        }
        .presentationDetents([.large])
    }
    private func boundedOffset(_ frame: CGSize) -> CGSize {
        let fit = max(frame.width / image.size.width, frame.height / image.size.height)
        let x = max(0, (image.size.width * fit * scale - frame.width) / 2)
        let y = max(0, (image.size.height * fit * scale - frame.height) / 2)
        return CGSize(width: max(-x, min(x, offset.width)), height: max(-y, min(y, offset.height)))
    }

    private var cropRect: CGRect {
        let fit = max(cropSize.width / image.size.width, cropSize.height / image.size.height)
        guard fit > 0 else { return .zero }
        let width = min(1, cropSize.width / (image.size.width * fit * scale))
        let height = min(1, cropSize.height / (image.size.height * fit * scale))
        let x = max(0, min(1 - width, 0.5 - offset.width / (image.size.width * fit * scale) - width / 2))
        let y = max(0, min(1 - height, 0.5 - offset.height / (image.size.height * fit * scale) - height / 2))
        return CGRect(x: x, y: y, width: width, height: height)
    }
}

private extension UIImage {
    func cropped(to rect: CGRect, square: Bool) -> UIImage? {
        guard let cgImage else { return nil }
        let width = CGFloat(cgImage.width), height = CGFloat(cgImage.height)
        var crop = CGRect(x: rect.minX * width, y: rect.minY * height, width: rect.width * width, height: rect.height * height)
        if square {
            let edge = min(crop.width, crop.height)
            crop = CGRect(x: crop.midX - edge / 2, y: crop.midY - edge / 2, width: edge, height: edge)
        }
        guard let cropped = cgImage.cropping(to: crop.integral) else { return nil }
        return UIImage(cgImage: cropped, scale: 1, orientation: .up)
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
