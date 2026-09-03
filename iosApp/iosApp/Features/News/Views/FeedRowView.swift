import SwiftUI
import ComposeApp

// MARK: - Feed Row View (similar to BoardRowView in Deck)

struct FeedRowView: View {
    let feed: NewsFeed
    /// Count to display (search result count or unread count)
    var displayCount: Int? = nil
    /// Whether a search is currently active (changes badge color)
    var isSearching: Bool = false
    var isSelected: Bool = false
    var onDelete: (() -> Void)?
    var onRename: (() -> Void)?
    var onMove: (() -> Void)?

    /// IOS-63: antes leía `ThemeManager.shared`, que además de no ser la instancia `@StateObject`
    /// de la App es una lectura estática: daba el color bueno pero no repintaba al cambiarlo.
    @Environment(\.appAccent) private var accentColor

    /// The count to show in the badge
    private var badgeCount: Int {
        displayCount ?? Int(feed.unreadCount)
    }

    var body: some View {
        HStack(spacing: 12) {
            // Feed icon
            FaviconAsyncImage(
                url: feed.faviconLink,
                size: 24,
                cornerRadius: 4,
                placeholderIcon: "globe",
                accentColor: accentColor
            )

            // Feed info
            VStack(alignment: .leading, spacing: 2) {
                Text(feed.title)
                    .font(.body)
                    .foregroundStyle(.primary)
                    .lineLimit(1)

                if let link = feed.link, !link.isEmpty {
                    Text(link)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }

            Spacer()

            // Unread/search count badge
            if badgeCount > 0 {
                Text(badgeCount > 999 ? "999+" : "\(badgeCount)")
                    .font(.caption)
                    .fontWeight(.semibold)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(isSearching ? Color.teal : accentColor)
                    .clipShape(Capsule())
            }

            // Menu button (like BoardRowView)
            if onDelete != nil || onRename != nil || onMove != nil {
                Menu {
                    if let onRename = onRename {
                        Button {
                            onRename()
                        } label: {
                            SwiftUI.Label("Rename", systemImage: "pencil")
                        }
                    }
                    if let onMove = onMove {
                        Button {
                            onMove()
                        } label: {
                            SwiftUI.Label("Move to folder", systemImage: "folder")
                        }
                    }
                    if let onDelete = onDelete {
                        Button(role: .destructive) {
                            onDelete()
                        } label: {
                            // Mismo texto que Android: «Delete feed» sonaba a borrar sólo la fila.
                            SwiftUI.Label("Unsubscribe", systemImage: "trash")
                        }
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
            }
        }
        .padding(.vertical, 8)
        .padding(.horizontal, 12)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(isSelected ? accentColor.opacity(0.15) : Color(.systemBackground))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(isSelected ? accentColor : Color.clear, lineWidth: 2)
        )
    }

}

// MARK: - Previews

#Preview {
    VStack(spacing: 8) {
        // Would need mock data for preview
        Text("FeedRowView Preview")
            .foregroundStyle(.secondary)
    }
    .padding()
}
