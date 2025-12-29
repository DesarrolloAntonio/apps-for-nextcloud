import SwiftUI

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

    private func loadImage() async {
        guard let imageUrl = URL(string: url) else {
            isLoading = false
            hasError = true
            return
        }

        var request = URLRequest(url: imageUrl)
        request.setValue(authHeader, forHTTPHeaderField: "Authorization")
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
