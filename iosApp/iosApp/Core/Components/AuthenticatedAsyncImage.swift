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
                } else if isLoading {
                    if showLoadingIndicator {
                        ProgressView()
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    } else {
                        Color.clear
                    }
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

    // N12/B16: @State writes must happen on the main actor. Annotating these
    // async helpers with @MainActor makes every error/loading path safe (it was
    // previously mutating @State off-actor — undefined behavior under Swift 6).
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
        var request = URLRequest(url: imageUrl)
        request.setValue(authToUse, forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Accept")

        do {
            let (data, response) = try await URLSession.shared.data(for: request)

            guard let httpResponse = response as? HTTPURLResponse,
                  httpResponse.statusCode == 200 else {
                isLoading = false
                hasError = true
                return
            }

            if let loadedImage = UIImage(data: data) {
                await MainActor.run {
                    self.image = loadedImage
                    self.isLoading = false
                }
            } else {
                isLoading = false
                hasError = true
            }
        } catch {
            isLoading = false
            hasError = true
        }
    }
}

// MARK: - Convenience initializer with URL and auth token

extension AuthenticatedAsyncImage {
    init(
        url: String,
        authToken: String,
        contentMode: ContentMode = .fill,
        showLoadingIndicator: Bool = true,
        showErrorIcon: Bool = true,
        cornerRadius: CGFloat = 0
    ) {
        self.url = url
        self.authHeader = authToken
        self.contentMode = contentMode
        self.showLoadingIndicator = showLoadingIndicator
        self.showErrorIcon = showErrorIcon
        self.cornerRadius = cornerRadius
    }
}
