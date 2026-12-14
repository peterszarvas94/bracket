import SwiftUI
import ImageIO
import UniformTypeIdentifiers

// HXML can come from a server. Only read named bundle resources or inline bytes.
private func decodeImage(_ source: String) async -> CGImage? {
    let limit = 1_048_576
    let bytes: Data
    let type: UTType
    if source.hasPrefix("./") {
        let path = String(source.dropFirst(2))
        let parts = path.split(separator: "/", omittingEmptySubsequences: false)
        guard parts.allSatisfy({ !$0.isEmpty && $0 != "." && $0 != ".." }),
              !path.contains("\\"), let file = parts.last else { return nil }
        switch (path as NSString).pathExtension.lowercased() {
        case "png": type = .png
        case "jpeg", "jpg": type = .jpeg
        default: return nil
        }
        let directory = parts.dropLast().joined(separator: "/")
        guard let url = Bundle.main.url(forResource: String(file), withExtension: nil,
                                        subdirectory: directory.isEmpty ? nil : directory),
              let handle = try? FileHandle(forReadingFrom: url) else { return nil }
        defer { try? handle.close() }
        guard let data = try? handle.read(upToCount: limit + 1), data.count <= limit else { return nil }
        bytes = data
    } else {
        guard source.utf8.count <= 4 * ((limit + 2) / 3) + 32,
              let comma = source.firstIndex(of: ",") else { return nil }
        switch source[..<comma] {
        case "data:image/png;base64": type = .png
        case "data:image/jpeg;base64": type = .jpeg
        default: return nil
        }
        guard let data = Data(base64Encoded: String(source[source.index(after: comma)...])),
              data.count <= limit else { return nil }
        bytes = data
    }

    guard let image = CGImageSourceCreateWithData(bytes as CFData, nil),
          CGImageSourceGetType(image) as String? == type.identifier,
          let info = CGImageSourceCopyPropertiesAtIndex(image, 0, nil) as? [CFString: Any],
          let width = info[kCGImagePropertyPixelWidth] as? Int,
          let height = info[kCGImagePropertyPixelHeight] as? Int,
          (1...2048).contains(width), (1...2048).contains(height), !Task.isCancelled else { return nil }
    return CGImageSourceCreateImageAtIndex(image, 0, [kCGImageSourceShouldCacheImmediately: true] as CFDictionary)
}

struct HXMLImage: View {
    let source: String
    let style: [String: String]
    @State private var bitmap: CGImage?

    var body: some View {
        if let width = Double(style["width"] ?? ""), width > 0, width <= 2048,
           let height = Double(style["height"] ?? ""), height > 0, height <= 2048 {
            ZStack {
                if let bitmap {
                    let image = Image(decorative: bitmap, scale: 1).resizable()
                    switch style["resizeMode"] {
                    case "contain": image.scaledToFit()
                    case "stretch": image
                    default: image.scaledToFill()
                    }
                }
            }
            .frame(width: width, height: height)
            .clipped()
            .allowsHitTesting(bitmap != nil)
            .task {
                let result = await decodeImage(source)
                if !Task.isCancelled { bitmap = result }
            }
        }
    }
}
