import SwiftUI
import ComposeApp

// MARK: - Folder Row View (custom expandable with configurable tap behavior)

struct FolderRowView: View {
    let folder: NewsFolder
    let feeds: [NewsFeed]
    let unreadCount: Int
    /// Whether a search is currently active (changes badge color)
    var isSearching: Bool = false
    /// Function to get display count for a feed (avoids Kotlin Map conversion issues)
    var getDisplayCountForFeed: ((NewsFeed) -> Int)?
    @Binding var isExpanded: Bool
    var isSelected: Bool = false
    /// Currently selected feed (to highlight feeds inside folder)
    var selectedFeed: NewsFeed? = nil
    /// Folder tap behavior from shared ViewModel settings
    var folderTapBehavior: FolderTapBehavior = .entireRow
    var onFolderTap: () -> Void
    var onFeedSelect: (NewsFeed) -> Void
    var onDeleteFolder: (() -> Void)?
    var onDeleteFeed: ((NewsFeed) -> Void)?
    var onRenameFeed: ((NewsFeed) -> Void)?
    var onMoveFeed: ((NewsFeed) -> Void)?

    /// IOS-63: antes leía `ThemeManager.shared`, que además de no ser la instancia `@StateObject`
    /// de la App es una lectura estática: daba el color bueno pero no repintaba al cambiarlo.
    @Environment(\.appAccent) private var accentColor

    var body: some View {
        switch folderTapBehavior {
        case .entireRow:
            entireRowTapView
        case .chevronOnly:
            chevronOnlyTapView
        }
    }

    // MARK: - Entire Row Tap View (tap row to expand, long press to view articles)

    private var entireRowTapView: some View {
        DisclosureGroup(isExpanded: $isExpanded) {
            // Nested feeds content
            ForEach(feeds, id: \.id) { feed in
                Button {
                    onFeedSelect(feed)
                } label: {
                    nestedFeedRow(feed: feed, isSelected: selectedFeed?.id == feed.id)
                }
                .buttonStyle(.plain)
                .id("feed-\(feed.id)")
            }
        } label: {
            folderLabel
                .contentShape(Rectangle())
                .onTapGesture {
                    withAnimation {
                        isExpanded.toggle()
                    }
                }
                .onLongPressGesture(minimumDuration: 0.5) {
                    onFolderTap()
                }
        }
        .tint(accentColor)
    }

    // MARK: - Chevron Only Tap View (tap chevron to expand, tap row to view articles)

    private var chevronOnlyTapView: some View {
        DisclosureGroup(isExpanded: $isExpanded) {
            // Nested feeds content
            ForEach(feeds, id: \.id) { feed in
                Button {
                    onFeedSelect(feed)
                } label: {
                    nestedFeedRow(feed: feed, isSelected: selectedFeed?.id == feed.id)
                }
                .buttonStyle(.plain)
                .id("feed-\(feed.id)")
            }
        } label: {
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

            // Unread/search count badge
            if unreadCount > 0 {
                Text(unreadCount > 999 ? "999+" : "\(unreadCount)")
                    .font(.caption)
                    .fontWeight(.semibold)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(isSearching ? Color.teal : accentColor)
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

    private func nestedFeedRow(feed: NewsFeed, isSelected: Bool) -> some View {
        // Use the provided function to get display count, or fall back to unread count
        let displayCount = getDisplayCountForFeed?(feed) ?? Int(feed.unreadCount)

        return HStack(spacing: 10) {
            // Feed icon
            NestedFeedIcon(url: feed.faviconLink)

            // Feed title
            Text(feed.title)
                .font(.subheadline)
                .foregroundStyle(.primary)
                .lineLimit(1)

            Spacer()

            // Unread/search count badge
            if displayCount > 0 {
                Text(displayCount > 999 ? "999+" : "\(displayCount)")
                    .font(.caption2)
                    .fontWeight(.semibold)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(isSearching ? Color.teal : accentColor)
                    .clipShape(Capsule())
            }

            // Menú del feed (renombrar / mover / darse de baja)
            if onDeleteFeed != nil || onRenameFeed != nil || onMoveFeed != nil {
                Menu {
                    if let onRenameFeed = onRenameFeed {
                        Button {
                            onRenameFeed(feed)
                        } label: {
                            SwiftUI.Label("Rename", systemImage: "pencil")
                        }
                    }
                    if let onMoveFeed = onMoveFeed {
                        Button {
                            onMoveFeed(feed)
                        } label: {
                            SwiftUI.Label("Move to folder", systemImage: "folder")
                        }
                    }
                    if let onDeleteFeed = onDeleteFeed {
                        Button(role: .destructive) {
                            onDeleteFeed(feed)
                        } label: {
                            SwiftUI.Label("Unsubscribe", systemImage: "trash")
                        }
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
        .padding(.horizontal, 8)
        .background(
            RoundedRectangle(cornerRadius: 8)
                .fill(isSelected ? accentColor.opacity(0.15) : Color.clear)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 8)
                .stroke(isSelected ? accentColor : Color.clear, lineWidth: 2)
        )
    }

}

// MARK: - Previews

#Preview {
    List {
        Text("FolderRowView Preview - needs mock data")
            .foregroundStyle(.secondary)
    }
}
