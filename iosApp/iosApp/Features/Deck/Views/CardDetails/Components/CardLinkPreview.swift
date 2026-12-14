import SwiftUI
import ComposeApp

/// The link preview that the card carries in its title, like the web one in the header of the detail
/// dialog: thumbnail, page title, description and domain. Tapping it opens the link.
///
/// Draws nothing if the card has no resolved link, which is the majority.
///
/// **The thumbnail is served by Nextcloud, not by the linked website**: `thumb` comes as
/// `…/index.php/core/references/preview/<hash>`, so it goes with the session and needs the
/// authentication header, like attachments. Hence `AuthenticatedAsyncImage`.
struct CardLinkPreview: View {
    let card: Card

    @Environment(\.openURL) private var openURL

    /// Height of the strip and width of the thumbnail, in parity with Android (`CardLinkPreview.kt`).
    /// It has to fit two title lines + two description lines + the domain: with 104 SwiftUI
    /// does not fit them and cuts the title mid-word instead of wrapping to the second line.
    private static let height: CGFloat = 124
    private static let thumbWidth: CGFloat = 124

    private var reference: CardReference? {
        CardReferenceKt.cardReferenceOf(referenceData: card.referenceData)
    }

    /// Only `http`/`https`: same guard as on the board card.
    private var url: URL? {
        guard let link = reference?.link,
              let url = URL(string: link),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return nil }
        return url
    }

    var body: some View {
        if let reference, let url {
            Button {
                openURL(url)
            } label: {
                preview(reference)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Open link: \(reference.title)")
            // Inside and not in the caller: if there is no link this draws nothing, and margins
            // set outside would leave the gap anyway.
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
        }
    }

    @ViewBuilder
    private func preview(_ reference: CardReference) -> some View {
        HStack(spacing: 0) {
            if let thumb = reference.imageUrl {
                AuthenticatedAsyncImage(
                    url: thumb,
                    authHeader: KoinIOSHelperKt.koinHelper.getSessionInfo().authHeader,
                    contentMode: .fill,
                    // No noise while loading: the strip already has its space, and an error cross where
                    // a thumbnail should be looks worse than blank space.
                    showLoadingIndicator: false,
                    showErrorIcon: false
                )
                .frame(width: Self.thumbWidth, height: Self.height)
                .clipped()
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(reference.title)
                    .font(.subheadline)
                    .fontWeight(.semibold)
                    .foregroundStyle(.primary)
                    .lineLimit(2)

                // CAREFUL: `description_`, with an underscore. Kotlin's `description` clashes with NSObject's,
                // so Kotlin/Native renames it. Writing `reference.description` COMPILES and returns the
                // object's `toString()`, a silently wrong value.
                if let summary = reference.description_ {
                    Text(summary)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }

                Text(url?.host?.replacingOccurrences(of: "www.", with: "") ?? reference.link)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(height: Self.height)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(Color(.separator), lineWidth: 1)
        )
    }
}
