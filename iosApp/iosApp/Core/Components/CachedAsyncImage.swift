import SwiftUI

// Session with 50 MB memory / 200 MB disk cache. It is the shared one, with more room: signing out empties it.
private let cachedImageSession: URLSession = {
    URLCache.shared.memoryCapacity = 50 * 1024 * 1024
    URLCache.shared.diskCapacity = 200 * 1024 * 1024
    let config = URLSessionConfiguration.default
    config.urlCache = .shared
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
        if let cached = cachedImageSession.configuration.urlCache?.cachedResponse(for: request),
           let uiImage = UIImage(data: cached.data) {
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
            // Store in cache
            let cachedResponse = CachedURLResponse(response: response, data: data)
            cachedImageSession.configuration.urlCache?.storeCachedResponse(cachedResponse, for: request)

            phase = .success(Image(uiImage: uiImage))
        } catch {
            if !Task.isCancelled {
                phase = .failure(error)
            }
        }
    }
}
