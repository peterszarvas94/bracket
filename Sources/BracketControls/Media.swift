import SwiftUI
import AVKit
import MapKit
import ImageIO
import PDFKit
import Bracket

extension Registry {
    func installPreviewControls() {
        element(controlsNamespace, "zoom-image") { node, context in
            AnyView(ZoomableRemoteImage(url: node["href"], errorLabel: node["error-label"], download: context.downloadPreview).id(node["href"]))
        }
        element(controlsNamespace, "pdf-preview") { node, context in
            AnyView(RemotePDFPreview(url: node["href"], errorLabel: node["error-label"], download: context.downloadPreview).id(node["href"]))
        }
    }

    func installMedia(allowedImageHosts: Set<String>) {
        element(controlsNamespace, "video") { node, _ in
            AnyView(BundledMedia(source: node["source"].isEmpty ? "sample.mp4" : node["source"], video: true).id(node["source"]))
        }
        element(controlsNamespace, "audio") { node, _ in
            AnyView(BundledMedia(source: node["source"].isEmpty ? "sample.wav" : node["source"], video: false).id(node["source"]))
        }
        element(controlsNamespace, "map") { node, _ in
            guard let latitude = Double(node["latitude"]), latitude.isFinite, (-90...90).contains(latitude),
                  let longitude = Double(node["longitude"]), longitude.isFinite, (-180...180).contains(longitude) else {
                return AnyView(Label("Map unavailable", systemImage: "map"))
            }
            return AnyView(Map(initialPosition: .region(MKCoordinateRegion(
                center: CLLocationCoordinate2D(latitude: latitude, longitude: longitude),
                span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08))))
                .frame(height: 220).id("\(latitude),\(longitude)"))
        }
        element(controlsNamespace, "remote-image") { node, _ in
            AnyView(AllowedRemoteImage(url: node["source"], hosts: allowedImageHosts))
        }
    }
}

private struct ZoomableRemoteImage: View {
    let url: String
    let errorLabel: String
    let download: (String, String, Int) async throws -> Data
    @State private var image: UIImage?
    @State private var loading = true
    @State private var scale: CGFloat = 1
    @State private var baseScale: CGFloat = 1
    var body: some View {
        Group {
            if let image {
                GeometryReader { geometry in
                    ScrollView([.horizontal, .vertical]) {
                        Image(uiImage: image).resizable().scaledToFit()
                            .frame(width: max(geometry.size.width, geometry.size.width * scale),
                                   height: max(geometry.size.height, geometry.size.height * scale))
                            .gesture(MagnificationGesture()
                                .onChanged { scale = min(max(baseScale * $0, 1), 5) }
                                .onEnded { _ in baseScale = scale })
                    }
                }
                .frame(height: 520)
                .simultaneousGesture(TapGesture(count: 2).onEnded {
                    withAnimation { scale = scale > 1 ? 1 : 2; baseScale = scale }
                })
            } else if loading { ProgressView() }
            else { Label(errorLabel.isEmpty ? "Image unavailable" : errorLabel, systemImage: "photo") }
        }
        .task(id: url) {
            image = nil
            loading = true
            defer { if !Task.isCancelled { loading = false } }
            do {
                let data = try await download(url, "image/*", 20_000_000)
                guard
                      let source = CGImageSourceCreateWithData(data as CFData, nil),
                      let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
                      let width = props[kCGImagePropertyPixelWidth] as? Int,
                      let height = props[kCGImagePropertyPixelHeight] as? Int,
                      (1...12000).contains(width), (1...12000).contains(height),
                      width * height <= 60_000_000,
                      let decoded = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                        kCGImageSourceCreateThumbnailFromImageAlways: true,
                        kCGImageSourceCreateThumbnailWithTransform: true,
                        kCGImageSourceThumbnailMaxPixelSize: 4096,
                        kCGImageSourceShouldCacheImmediately: true
                      ] as CFDictionary) else { return }
                image = UIImage(cgImage: decoded)
            } catch { }
        }
    }
}

private struct RemotePDFPreview: View {
    let url: String
    let errorLabel: String
    let download: (String, String, Int) async throws -> Data
    @State private var document: PDFDocument?
    @State private var loading = true
    var body: some View {
        Group {
            if let document {
                PDFKitView(document: document).frame(height: 620)
            } else if loading { ProgressView() }
            else { Label(errorLabel.isEmpty ? "PDF unavailable" : errorLabel, systemImage: "doc") }
        }
        .task(id: url) {
            document = nil
            loading = true
            defer { if !Task.isCancelled { loading = false } }
            do {
                let data = try await download(url, "application/pdf", 30_000_000)
                guard let loaded = PDFDocument(data: data), !loaded.isLocked, loaded.pageCount > 0 else { return }
                document = loaded
            } catch { }
        }
    }
}

private struct PDFKitView: UIViewRepresentable {
    let document: PDFDocument
    func makeUIView(context: Context) -> PDFView {
        let view = PDFView()
        view.autoScales = true
        view.displayMode = .singlePageContinuous
        view.displayDirection = .vertical
        view.document = document
        return view
    }
    func updateUIView(_ view: PDFView, context: Context) {
        if view.document !== document { view.document = document }
    }
}

private func safeAsset(_ source: String, extension expected: String) -> String? {
    guard source == URL(fileURLWithPath: source).lastPathComponent,
          !source.isEmpty, !source.hasPrefix("."), source.hasSuffix(".\(expected)"),
          source.dropLast(expected.count + 1).allSatisfy({ $0.isASCII && ($0.isLetter || $0.isNumber || $0 == "-" || $0 == "_") }) else { return nil }
    return String(source.dropLast(expected.count + 1))
}

private struct BundledMedia: View {
    let source: String
    let video: Bool
    @State private var player: AVPlayer?
    @State private var isPlaying = false
    var body: some View {
        Group {
            if video, let player {
                VideoPlayer(player: player).frame(height: 220)
            } else if let player {
                Button(isPlaying ? "Pause audio" : "Play audio", systemImage: isPlaying ? "pause.fill" : "play.fill") {
                    if isPlaying { player.pause() } else { player.play() }
                }
                .onReceive(player.publisher(for: \.timeControlStatus)) { isPlaying = $0 != .paused }
                .onReceive(NotificationCenter.default.publisher(for: AVPlayerItem.didPlayToEndTimeNotification,
                                                                object: player.currentItem)) { _ in player.seek(to: .zero) }
            } else {
                Label("Media unavailable", systemImage: "play.slash")
            }
        }
        .onAppear {
            let ext = video ? "mp4" : "wav"
            guard let name = safeAsset(source, extension: ext),
                  let url = Bundle.main.url(forResource: name, withExtension: ext) else { return }
            player = AVPlayer(url: url)
        }
        .onDisappear {
            player?.pause(); player = nil
            isPlaying = false
        }
    }
}

private final class NoRedirectDelegate: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

private struct AllowedRemoteImage: View {
    let url: String
    let hosts: Set<String>
    @State private var image: UIImage?
    var body: some View {
        Group {
            if let image { Image(uiImage: image).resizable().scaledToFit() }
            else { Label("Image unavailable", systemImage: "photo") }
        }
        .task(id: url) {
            image = nil
            guard let parsed = URL(string: url), parsed.scheme == "https", parsed.port == nil,
                  parsed.user == nil, parsed.password == nil, let host = parsed.host,
                  host == host.lowercased(), hosts.contains(host) else { return }
            var request = URLRequest(url: parsed)
            request.httpShouldHandleCookies = false
            request.cachePolicy = .reloadIgnoringLocalCacheData
            let config = URLSessionConfiguration.ephemeral
            config.httpCookieStorage = nil
            config.urlCredentialStorage = nil
            config.httpShouldSetCookies = false
            let session = URLSession(configuration: config, delegate: NoRedirectDelegate(), delegateQueue: nil)
            defer { session.invalidateAndCancel() }
            do {
                let (data, response) = try await session.bytes(for: request)
                guard (response as? HTTPURLResponse)?.statusCode == 200,
                      response.expectedContentLength < 0 || response.expectedContentLength <= 5_000_000 else { return }
                var bytes = Data()
                for try await byte in data {
                    guard bytes.count < 5_000_000 else { return }
                    bytes.append(byte)
                }
                guard let source = CGImageSourceCreateWithData(bytes as CFData, nil),
                      let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
                      let width = properties[kCGImagePropertyPixelWidth] as? Int,
                      let height = properties[kCGImagePropertyPixelHeight] as? Int,
                      (1...4096).contains(width), (1...4096).contains(height),
                      let decoded = CGImageSourceCreateImageAtIndex(source, 0, nil) else { return }
                try Task.checkCancellation()
                image = UIImage(cgImage: decoded)
            } catch { }
        }
    }
}
