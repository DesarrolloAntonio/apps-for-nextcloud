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
            if let faviconLink = feed.faviconLink, !faviconLink.isEmpty,
               let url = URL(string: faviconLink) {
                AsyncImage(url: url) { phase in
                    switch phase {
                    case .empty:
                        feedIconPlaceholder
                    case .success(let image):
                        image
                            .resizable()
                            .aspectRatio(contentMode: .fit)
                            .frame(width: 24, height: 24)
                            .clipShape(RoundedRectangle(cornerRadius: 4))
                    case .failure:
                        feedIconPlaceholder
                    @unknown default:
                        feedIconPlaceholder
                    }
                }
                .frame(width: 32)
            } else {
                feedIconPlaceholder
            }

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

    private var feedIconPlaceholder: some View {
        Image(systemName: "globe")
            .font(.title2)
            .foregroundStyle(accentColor)
            .frame(width: 32)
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
