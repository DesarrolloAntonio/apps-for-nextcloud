import SwiftUI

// MARK: - Favicon Async Image

/// Async image loader optimized for favicons with placeholder support.
/// Used for feed icons across News and other features.
///
/// Usage:
/// ```swift
/// FaviconAsyncImage(
///     url: feed.faviconLink,
///     size: 24,
///     cornerRadius: 4,
///     placeholderIcon: "globe",
///     accentColor: .blue
/// )
/// ```
struct FaviconAsyncImage: View {
    /// URL string for the favicon (can be nil or empty)
    let url: String?

    /// Size of the image (width and height)
    var size: CGFloat = AppDimensions.iconSizeMedium

    /// Corner radius for the image
    var cornerRadius: CGFloat = 4

    /// SF Symbol name for placeholder icon
    var placeholderIcon: String = "globe"

    /// Color for the placeholder icon. IOS-63: `nil` = el acento del tema.
    var accentColor: Color? = nil

    @Environment(\.appAccent) private var accent

    /// Font size for placeholder (defaults based on size)
    var placeholderFont: Font?

    var body: some View {
        Group {
            if let urlString = url, !urlString.isEmpty, let imageUrl = URL(string: urlString) {
                AsyncImage(url: imageUrl) { phase in
                    switch phase {
                    case .empty:
                        placeholderView
                    case .success(let image):
                        image
                            .resizable()
                            .aspectRatio(contentMode: .fit)
                            .frame(width: size, height: size)
                            .clipShape(RoundedRectangle(cornerRadius: cornerRadius))
                    case .failure:
                        placeholderView
                    @unknown default:
                        placeholderView
                    }
                }
            } else {
                placeholderView
            }
        }
        .frame(width: size + 8) // Extra width for consistent alignment
    }

    private var placeholderView: some View {
        Image(systemName: placeholderIcon)
            .font(placeholderFont ?? fontForSize)
            .foregroundStyle(accentColor ?? accent)
            .frame(width: size, height: size)
    }

    private var fontForSize: Font {
        switch size {
        case 0..<20:
            return .subheadline
        case 20..<28:
            return .title3
        default:
            return .title2
        }
    }
}

// MARK: - Feed Icon Placeholder

/// Simple placeholder icon for feeds (when FaviconAsyncImage is overkill)
struct FeedIconPlaceholder: View {
    var icon: String = "globe"
    var size: CGFloat = AppDimensions.iconSizeLarge
    /// IOS-63: `nil` = el acento del tema.
    var color: Color? = nil

    @Environment(\.appAccent) private var accent

    var body: some View {
        Image(systemName: icon)
            .font(.title2)
            .foregroundStyle(color ?? accent)
            .frame(width: size)
    }
}

// MARK: - Nested Feed Icon (smaller, for feeds inside folders)

/// Smaller favicon for nested feed rows
struct NestedFeedIcon: View {
    let url: String?
    var accentColor: Color = .secondary

    var body: some View {
        FaviconAsyncImage(
            url: url,
            size: 20,
            cornerRadius: 4,
            placeholderIcon: "doc.text",
            accentColor: accentColor,
            placeholderFont: .subheadline
        )
    }
}

// MARK: - Previews

#Preview("With URL") {
    FaviconAsyncImage(
        url: "https://www.apple.com/favicon.ico",
        size: 24
    )
}

#Preview("Without URL") {
    FaviconAsyncImage(
        url: nil,
        size: 24,
        placeholderIcon: "globe",
        accentColor: .blue
    )
}

#Preview("Large") {
    FaviconAsyncImage(
        url: nil,
        size: 40,
        placeholderIcon: "newspaper",
        accentColor: .orange
    )
}

#Preview("Nested") {
    NestedFeedIcon(url: nil)
}
