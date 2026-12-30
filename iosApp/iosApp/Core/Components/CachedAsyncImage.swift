import SwiftUI

/// The images that have been downloaded, kept on this device. Signing out empties it.
enum ImageCache {
    /// The shared one, with more room: 50 MB in memory and 200 MB on disk.
    static let store: URLCache = {
        URLCache.shared.memoryCapacity = 50 * 1024 * 1024
        URLCache.shared.diskCapacity = 200 * 1024 * 1024
        return .shared
    }()

    static func image(for request: URLRequest) -> UIImage? {
        store.cachedResponse(for: request).flatMap { UIImage(data: $0.data) }
    }

    /// Whatever the server says about keeping it: Nextcloud says no by default.
    static func keep(_ data: Data, _ response: URLResponse, for request: URLRequest) {
        store.storeCachedResponse(CachedURLResponse(response: response, data: data), for: request)
    }
}

private let cachedImageSession: URLSession = {
    let config = URLSessionConfiguration.default
    config.urlCache = ImageCache.store
    config.requestCachePolicy = .returnCacheDataElseLoad
    return URLSession(configuration: config)
}()

/// A drop-in replacement for `AsyncImage` that caches images in memory and disk.
/// SwiftUI's native `AsyncImage` does NOT cache — every time the view recreates,
/// it re-downloads the image. This component fixes that by using a shared `URLSession`
/// with a configured `URLCache`.
struct CachedAsyncImage<Content: View>: View {
    let url: URL?
    let content: (AsyncImagePhase) -> Content

    @State private var phase: AsyncImagePhase = .empty

    init(url: URL?, @ViewBuilder content: @escaping (AsyncImagePhase) -> Content) {
        self.url = url
        self.content = content
    }

    var body: some View {
        content(phase)
            .task(id: url) {
                await loadImage()
            }
    }

    private func loadImage() async {
        guard let url else {
            phase = .empty
            return
        }

        let request = URLRequest(url: url)

        // Check cache first
        if let uiImage = ImageCache.image(for: request) {
            phase = .success(Image(uiImage: uiImage))
            return
        }

        // Download
        do {
            let (data, response) = try await cachedImageSession.data(for: request)
            guard let uiImage = UIImage(data: data) else {
                phase = .failure(URLError(.cannotDecodeContentData))
                return
            }
            ImageCache.keep(data, response, for: request)

            phase = .success(Image(uiImage: uiImage))
        } catch {
            if !Task.isCancelled {
                phase = .failure(error)
            }
        }
    }
}
