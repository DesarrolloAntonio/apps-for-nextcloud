import SwiftUI
import ComposeApp

/// AsyncImage that loads images with authentication headers.
/// Used for loading Nextcloud images that require auth (attachments, avatars, previews).
struct AuthenticatedAsyncImage: View {
    let url: String
    let authHeader: String
    var contentMode: ContentMode = .fill
    var showLoadingIndicator: Bool = true
    var showErrorIcon: Bool = true
    var cornerRadius: CGFloat = 0
    /// The image is kept on the device and read from it from then on, also without a connection. Only for an address
    /// that changes when its image does.
    var keepsCopy = false
    /// Another address of the same image, for when this one cannot be loaded: the small one is often here already.
    var fallbackUrl: String?
    /// Where there is nothing else to look at, what is said when there is no image.
    var errorText: String?
    /// What VoiceOver says of the image.
    var label: String?

    @State private var image: UIImage?
    @State private var isLoading = true
    @State private var hasError = false

    /// Gets the current auth header, preferring fresh value from session if available
    private var currentAuthHeader: String {
        let sessionAuth = KoinIOSHelperKt.koinHelper.getSessionInfo().authHeader
        return sessionAuth.isEmpty ? authHeader : sessionAuth
    }

    var body: some View {
        GeometryReader { geometry in
            ZStack {
                if let image = image {
                    Image(uiImage: image)
                        .resizable()
                        .aspectRatio(contentMode: contentMode)
                        .frame(width: geometry.size.width, height: geometry.size.height)
                        .clipped()
                        .accessibilityLabel(label ?? "")
                } else if isLoading {
                    if showLoadingIndicator {
                        ProgressView()
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    } else {
                        Color.clear
                    }
                } else if hasError, let errorText {
                    ContentUnavailableView(errorText, systemImage: "photo.badge.exclamationmark")
                } else if hasError && showErrorIcon {
                    Image(systemName: "photo")
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius))
        }
        .task {
            await loadImage()
        }
    }

    // `@State` writes must happen on the main actor, so these async helpers are
    // annotated and every error and loading path is safe.
    @MainActor
    private func loadImage() async {
        guard let imageUrl = URL(string: url) else {
            isLoading = false
            hasError = true
            return
        }

        // Get fresh auth header at load time, not at view creation time
        let authToUse = currentAuthHeader
        guard !authToUse.isEmpty else {
            // Auth not ready yet, retry after a short delay
            try? await Task.sleep(nanoseconds: 500_000_000) // 0.5 seconds
            let retryAuth = currentAuthHeader
            if retryAuth.isEmpty {
                isLoading = false
                hasError = true
                return
            }
            // Retry with fresh auth
            await loadImageWithAuth(url: imageUrl, auth: retryAuth)
            return
        }

        await loadImageWithAuth(url: imageUrl, auth: authToUse)
    }

    @MainActor
    private func loadImageWithAuth(url imageUrl: URL, auth authToUse: String) async {
        var loaded = await loadedImage(imageUrl, auth: authToUse)
        if loaded == nil, let other = fallbackUrl.flatMap(URL.init), other != imageUrl {
            loaded = await loadedImage(other, auth: authToUse)
        }
        image = loaded
        hasError = loaded == nil
        isLoading = false
    }

    private func loadedImage(_ imageUrl: URL, auth: String) async -> UIImage? {
        var request = URLRequest(url: imageUrl)
        request.setValue(auth, forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if keepsCopy, let kept = ImageCache.image(for: request) { return kept }

        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode == 200,
              let image = UIImage(data: data) else { return nil }
        if keepsCopy { ImageCache.keep(data, response, for: request) }
        return image
    }
}
