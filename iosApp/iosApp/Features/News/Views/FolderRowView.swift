import SwiftUI
import ComposeApp

// MARK: - Folder Row View (uses native DisclosureGroup for proper iOS animations)

struct FolderRowView: View {
    let folder: NewsFolder
    let feeds: [NewsFeed]
    let unreadCount: Int
    @Binding var isExpanded: Bool
    var isSelected: Bool = false
    var onFolderTap: () -> Void
    var onFeedSelect: (NewsFeed) -> Void
    var onDeleteFolder: (() -> Void)?
    var onDeleteFeed: ((NewsFeed) -> Void)?

    /// Access theme via shared instance for reusable components
    private var accentColor: Color {
        ThemeManager.shared.accentColor
    }

    var body: some View {
        DisclosureGroup(isExpanded: $isExpanded) {
            // Nested feeds content
            ForEach(feeds, id: \.id) { feed in
                Button {
                    onFeedSelect(feed)
                } label: {
                    nestedFeedRow(feed: feed)
                }
                .buttonStyle(.plain)
            }
        } label: {
            // Folder header (tappable to view folder articles)
            Button {
                onFolderTap()
            } label: {
                folderLabel
            }
            .buttonStyle(.plain)
        }
        .tint(accentColor)
    }

    // MARK: - Folder Label

    private var folderLabel: some View {
        HStack(spacing: 12) {
            // Folder icon
            Image(systemName: "folder.fill")
                .font(.title3)
                .foregroundStyle(accentColor)
                .frame(width: 24)

            // Folder name
            Text(folder.name)
                .font(.body)
                .fontWeight(.medium)
                .foregroundStyle(.primary)
                .lineLimit(1)

            Spacer()

            // Unread count badge
            if unreadCount > 0 {
                Text("\(unreadCount)")
                    .font(.caption)
                    .fontWeight(.semibold)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(accentColor)
                    .clipShape(Capsule())
            }

            // Menu button
            if let onDeleteFolder = onDeleteFolder {
                Menu {
                    Button(role: .destructive) {
                        onDeleteFolder()
                    } label: {
                        SwiftUI.Label("Delete folder", systemImage: "trash")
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
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }

    // MARK: - Nested Feed Row

    private func nestedFeedRow(feed: NewsFeed) -> some View {
        HStack(spacing: 10) {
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
                            .frame(width: 20, height: 20)
                            .clipShape(RoundedRectangle(cornerRadius: 4))
                    case .failure:
                        feedIconPlaceholder
                    @unknown default:
                        feedIconPlaceholder
                    }
                }
                .frame(width: 24)
            } else {
                feedIconPlaceholder
            }

            // Feed title
            Text(feed.title)
                .font(.subheadline)
                .foregroundStyle(.primary)
                .lineLimit(1)

            Spacer()

            // Unread count
            if feed.unreadCount > 0 {
                Text("\(feed.unreadCount)")
                    .font(.caption2)
                    .fontWeight(.medium)
                    .foregroundStyle(.secondary)
            }

            // Delete button for feed
            if let onDeleteFeed = onDeleteFeed {
                Menu {
                    Button(role: .destructive) {
                        onDeleteFeed(feed)
                    } label: {
                        SwiftUI.Label("Delete feed", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                        .frame(width: 24, height: 24)
                        .contentShape(Rectangle())
                }
            }
        }
        .padding(.vertical, 6)
        .padding(.leading, 8)
    }

    private var feedIconPlaceholder: some View {
        Image(systemName: "doc.text")
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .frame(width: 24)
    }
}

// MARK: - Previews

#Preview {
    List {
        Text("FolderRowView Preview - needs mock data")
            .foregroundStyle(.secondary)
    }
}
