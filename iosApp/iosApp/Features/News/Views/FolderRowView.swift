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
    var onRenameFolder: (() -> Void)?
    var onDeleteFolder: (() -> Void)?
    var onDeleteFeed: ((NewsFeed) -> Void)?
    var onRenameFeed: ((NewsFeed) -> Void)?
    var onMoveFeed: ((NewsFeed) -> Void)?

    /// From the environment: a static read would give the right colour but would not redraw when it changes.
    @Environment(\.appAccent) private var accentColor

    /// Separates it from the row above inside the glass group.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    /// Glyph, name with "N feeds" below, tonal figure and a chevron on the right that rotates when
    /// expanding. The feeds inside go below, indented, in the same card.
    ///
    /// It is not a `DisclosureGroup` because that draws its own chevron and its own indentation, which
    /// cannot be made to match the rest of the glass group.
    var body: some View {
        VStack(spacing: 0) {
            folderRow
            if isExpanded {
                ForEach(Array(feeds.enumerated()), id: \.element.id) { _, feed in
                    Button {
                        onFeedSelect(feed)
                    } label: {
                        nestedFeedRow(feed: feed, isSelected: selectedFeed?.id == feed.id)
                    }
                    .buttonStyle(.plain)
                    .id("feed-\(feed.id)")
                }
            }
        }
    }

    // MARK: - Folder row

    private var folderRow: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 13) {
            Image(systemName: "folder.fill")
                .font(.system(size: 21))
                .foregroundStyle(accentColor)
                .frame(width: 26)

            VStack(alignment: .leading, spacing: 1) {
                Text(folder.name)
                    .font(.system(size: 17))
                    .foregroundStyle(isSelected ? accentColor.mistInk(dark: s.isDark) : s.label)
                    .lineLimit(1)
                    .truncationMode(.tail)
                Text("\(feeds.count) feed\(feeds.count == 1 ? "" : "s")")
                    .font(.system(size: 13))
                    .foregroundStyle(s.secondary)
            }

            Spacer(minLength: 6)

            if unreadCount > 0 {
                MistCount(value: unreadCount, tint: accentColor)
            }

            expandChevron
        }
        .padding(.leading, 18)
        .padding(.trailing, 10)
        .padding(.vertical, 10)
        .frame(minHeight: 58)
        .background(isSelected ? accentColor.opacity(0.12) : .clear)
        .contentShape(Rectangle())
        .onTapGesture {
            // The two behaviours of the "Folder tap" setting:
            //  - whole row -> expands;
            //  - chevron only -> the row opens the folder's articles and the chevron expands it.
            switch folderTapBehavior {
            case .entireRow: withAnimation(.easeInOut(duration: 0.2)) { isExpanded.toggle() }
            case .chevronOnly: onFolderTap()
            }
        }
        // In "whole row" mode a tap only expands the folder, so this menu is the way to open its articles.
        .contextMenu {
            Button { onFolderTap() } label: {
                SwiftUI.Label("Open articles", systemImage: "list.bullet.rectangle")
            }
            if let onRenameFolder {
                Button { onRenameFolder() } label: {
                    SwiftUI.Label("Rename", systemImage: "pencil")
                }
            }
            if let onDeleteFolder {
                Divider()
                Button(role: .destructive) { onDeleteFolder() } label: {
                    SwiftUI.Label("Delete folder", systemImage: "trash")
                }
            }
        }
        .overlay(alignment: .top) {
            if showsTopSeparator {
                Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 57)
            }
        }
    }

    private var expandChevron: some View {
        Image(systemName: "chevron.right")
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(MistScheme.current(colorScheme).tertiary)
            .rotationEffect(.degrees(isExpanded ? 90 : 0))
            .animation(.easeInOut(duration: 0.2), value: isExpanded)
            // 36 pt target: the 14 pt glyph alone is impossible to hit with a finger.
            .frame(width: 36, height: 36)
            .contentShape(Rectangle())
            .onTapGesture {
                withAnimation(.easeInOut(duration: 0.2)) { isExpanded.toggle() }
            }
    }

    // MARK: - Feed inside the folder

    private func nestedFeedRow(feed: NewsFeed, isSelected: Bool) -> some View {
        let s = MistScheme.current(colorScheme)
        // Use the provided function to get display count, or fall back to unread count
        let displayCount = getDisplayCountForFeed?(feed) ?? Int(feed.unreadCount)

        return HStack(spacing: 12) {
            FaviconAsyncImage(url: feed.faviconLink, size: 26, cornerRadius: 13,
                              placeholderIcon: "globe", accentColor: accentColor)

            Text(feed.title)
                .font(.system(size: 15))
                .foregroundStyle(isSelected ? accentColor.mistInk(dark: s.isDark) : s.label)
                .lineLimit(2)
                .multilineTextAlignment(.leading)

            Spacer(minLength: 6)

            if displayCount > 0 {
                Text(displayCount.formatted())
                    .font(.system(size: 13, weight: isSearching ? .semibold : .regular))
                    .foregroundStyle(isSearching ? accentColor.mistInk(dark: s.isDark) : s.secondary)
                    .fixedSize()
            }

            // The ⋯ in the chevron's place, like in `FeedRowView`.
            if onDeleteFeed != nil || onRenameFeed != nil || onMoveFeed != nil {
                MistMoreMenu { nestedFeedActions(feed) }
            }
        }
        .padding(.leading, 36)
        .padding(.trailing, 10)
        .padding(.vertical, 10)
        .frame(minHeight: 48)
        .background(isSelected ? accentColor.opacity(0.12) : .clear)
        .contentShape(Rectangle())
        .overlay(alignment: .top) {
            Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 74)
        }
        .contextMenu { nestedFeedActions(feed) }
    }

    @ViewBuilder
    private func nestedFeedActions(_ feed: NewsFeed) -> some View {
        if let onRenameFeed {
            Button { onRenameFeed(feed) } label: { SwiftUI.Label("Rename", systemImage: "pencil") }
        }
        if let onMoveFeed {
            Button { onMoveFeed(feed) } label: { SwiftUI.Label("Move to folder", systemImage: "folder") }
        }
        if let onDeleteFeed {
            Button(role: .destructive) { onDeleteFeed(feed) } label: {
                SwiftUI.Label("Unsubscribe", systemImage: "trash")
            }
        }
    }
}

// MARK: - Previews

#Preview {
    List {
        Text("FolderRowView Preview - needs mock data")
            .foregroundStyle(.secondary)
    }
}
