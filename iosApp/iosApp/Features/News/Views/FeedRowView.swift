import SwiftUI
import ComposeApp

// MARK: - Feed Row View (similar to BoardRowView in Deck)

struct FeedRowView: View {
    let feed: NewsFeed
    var isSelected: Bool = false
    var onDelete: (() -> Void)?

    /// Access theme via shared instance for reusable components
    private var accentColor: Color {
        ThemeManager.shared.accentColor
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

            // Unread count badge
            if feed.unreadCount > 0 {
                Text("\(feed.unreadCount)")
                    .font(.caption)
                    .fontWeight(.semibold)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(accentColor)
                    .clipShape(Capsule())
            }

            // Menu button (like BoardRowView)
            if let onDelete = onDelete {
                Menu {
                    Button(role: .destructive) {
                        onDelete()
                    } label: {
                        SwiftUI.Label("Delete feed", systemImage: "trash")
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
        .padding(.horizontal, 8)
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
