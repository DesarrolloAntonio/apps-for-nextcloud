import SwiftUI
import ComposeApp

// MARK: - Folder Row View (custom expandable with configurable tap behavior)

struct FolderRowView: View {
    let folder: NewsFolder
    let feeds: [NewsFeed]
    let unreadCount: Int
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

    /// Access theme via shared instance for reusable components
    private var accentColor: Color {
        ThemeManager.shared.accentColor
    }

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

    private func nestedFeedRow(feed: NewsFeed, isSelected: Bool) -> some View {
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
