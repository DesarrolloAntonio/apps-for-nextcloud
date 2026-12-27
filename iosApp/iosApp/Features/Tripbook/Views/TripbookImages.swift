import SwiftUI
import ComposeApp
import ImageIO
import PhotosUI
import UniformTypeIdentifiers

/// The sizes the images are asked in: few of them, so that the same one is used in several places.
enum TripbookImageSize: Int32 {
    case thumbnail = 512
    case large = 1280
}

/// An image of the server, or the one that is on this device: it is not uploaded yet, or its trip was downloaded.
/// While it arrives, and if it does not, nothing is drawn: what goes behind it is seen.
private struct TripbookImage: View {
    let localPath: String?
    let path: (Int32) -> String?
    let images: ImageAccess?
    var contentMode: ContentMode = .fill
    let size: TripbookImageSize
    /// What VoiceOver says of it, where it is not a drawing next to a name.
    var label: String?

    var body: some View {
        if let localPath {
            LocalImage(path: localPath, contentMode: contentMode, maxPixels: Int(size.rawValue))
                .accessibilityLabel(label ?? "")
        } else if let path = path(size.rawValue), let images {
            let url = images.url(path: path)
            AuthenticatedAsyncImage(
                url: url,
                authHeader: images.authHeader,
                contentMode: contentMode,
                showLoadingIndicator: false,
                showErrorIcon: false,
                // The address carries the version of the photo.
                keepsCopy: true,
                fallbackUrl: self.path(TripbookImageSize.thumbnail.rawValue).map { images.url(path: $0) },
                // On the whole screen there is nothing behind it.
                errorText: contentMode == .fit ? String(localized: "This photo cannot be loaded now.") : nil,
                label: label
            )
            // It loads once, when it appears: with another photo it has to be another view.
            .id(url)
        }
    }
}

/// A file of the device. The photos of a camera are large: it is decoded at the size it is seen in, and not in the main
/// thread.
private struct LocalImage: View {
    let path: String
    let contentMode: ContentMode
    let maxPixels: Int
    @State private var image: UIImage?

    var body: some View {
        GeometryReader { geometry in
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .aspectRatio(contentMode: contentMode)
                    .frame(width: geometry.size.width, height: geometry.size.height)
                    .clipped()
            }
        }
        .task(id: path) {
            image = await Task.detached { ImageFile.decode(URL(fileURLWithPath: path), maxPixels: maxPixels) }.value
        }
    }
}

/// A photo of a place. Behind it is the category of the place, which is what is seen while the photo arrives, when it
/// cannot be loaded, and when there is none.
struct PlaceImage: View {
    @Environment(\.colorScheme) private var colorScheme
    let photo: PlacePhoto?
    let images: ImageAccess?
    let style: CategoryStyle
    var size: TripbookImageSize = .thumbnail
    var glyphSize: CGFloat = 40
    var contentMode: ContentMode = .fill
    /// On the whole screen a photo that does not fill it would have the category around.
    var hasBackground = true
    var label: String?

    var body: some View {
        ZStack {
            if hasBackground {
                let pair = MistScheme.current(colorScheme).accent(style.accent)
                pair.bg
                CategoryGlyph(style: style, size: glyphSize, color: pair.fg)
            }
            if let photo {
                TripbookImage(
                    localPath: photo.localPath, path: { photo.previewPath(size: $0) }, images: images,
                    contentMode: contentMode, size: size, label: label
                )
            }
        }
        .keptInside(contentMode)
    }
}

/// A photo of a trip. The server makes its preview from the user's Files or from Immich.
struct TripPhotoImage: View {
    @Environment(\.colorScheme) private var colorScheme
    let photo: TripPhoto
    let images: ImageAccess?
    var size: TripbookImageSize = .thumbnail
    var contentMode: ContentMode = .fill
    var label: String?

    var body: some View {
        ZStack {
            if contentMode == .fill { MistScheme.current(colorScheme).separator }
            TripbookImage(
                localPath: photo.localPath, path: { photo.previewPath(size: $0) }, images: images,
                contentMode: contentMode, size: size, label: label
            )
        }
        .keptInside(contentMode)
    }
}

private extension View {
    /// A photo that fills its space is larger than it. Clipping hides what sticks out, but it would still take the
    /// touches of what is above and below.
    @ViewBuilder
    func keptInside(_ contentMode: ContentMode) -> some View {
        if contentMode == .fill {
            Color.clear.overlay { self }.clipped().contentShape(Rectangle())
        } else {
            self
        }
    }
}

// MARK: - Choosing photos

enum ImageFile {
    /// The kinds the server takes as they are. The two names of the photos of an iPhone are the same one.
    private static let taken: [(UTType, String)] = [
        (.jpeg, "image/jpeg"), (.png, "image/png"), (.webP, "image/webp"), (.heic, "image/heic"), (.heif, "image/heic")
    ]
    private static let maxBytes = 25 * 1024 * 1024
    private static let maxSide = 4096

    /// An image the user has chosen: as it is if the server takes it, or made into a JPEG. `nil` if it cannot be read.
    static func read(_ item: PhotosPickerItem) async -> (data: Data, mime: String)? {
        guard let data = try? await item.loadTransferable(type: Data.self) else { return nil }
        return await Task.detached { prepare(data) }.value
    }

    /// The kind is asked to the image itself and not to the picker, which can give another one than the one it
    /// announces.
    private static func prepare(_ data: Data) -> (data: Data, mime: String)? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let type = (CGImageSourceGetType(source) as String?).flatMap(UTType.init) else { return nil }
        if data.count <= maxBytes, let mime = taken.first(where: { $0.0 == type })?.1 { return (data, mime) }
        guard let image = thumbnail(of: source, maxPixels: maxSide),
              let jpeg = UIImage(cgImage: image).jpegData(compressionQuality: 0.9) else { return nil }
        return (jpeg, "image/jpeg")
    }

    static func decode(_ url: URL, maxPixels: Int) -> UIImage? {
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
        return thumbnail(of: source, maxPixels: maxPixels).map { UIImage(cgImage: $0) }
    }

    private static func thumbnail(of source: CGImageSource, maxPixels: Int) -> CGImage? {
        CGImageSourceCreateThumbnailAtIndex(source, 0, [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixels
        ] as CFDictionary)
    }
}
