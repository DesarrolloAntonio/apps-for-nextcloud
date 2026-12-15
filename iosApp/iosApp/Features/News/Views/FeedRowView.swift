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

    /// From the environment and not from `ThemeManager.shared`: a static read gives the right colour but
    /// does not redraw when it changes.
    @Environment(\.appAccent) private var accentColor

    /// The count to show in the badge
    private var badgeCount: Int {
        displayCount ?? Int(feed.unreadCount)
    }

    /// Separates it from the row above inside the glass group.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    /// Round thumbnail, name, figure and ⋯. The URL is left out so the name has room in the narrow iPad
    /// column. Rename, move and unsubscribe are in the ⋯ and in the long press.
    var body: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 13) {
            FaviconAsyncImage(
                url: feed.faviconLink,
                size: 30,
                cornerRadius: 15,
                placeholderIcon: "globe",
                accentColor: accentColor
            )

            Text(feed.title)
                .font(.system(size: 17))
                .foregroundStyle(isSelected ? accentColor.mistInk(dark: s.isDark) : s.label)
                .lineLimit(2)
                .multilineTextAlignment(.leading)

            Spacer(minLength: 6)

            if badgeCount > 0 {
                // Plain figure. While searching, in the accent colour: it is the only thing that tells "search
                // results" from "unread".
                Text(badgeCount.formatted())
                    .font(.system(size: 13, weight: isSearching ? .semibold : .regular))
                    .foregroundStyle(isSearching ? accentColor.mistInk(dark: s.isDark) : s.secondary)
                    .fixedSize()
            }

            // The ⋯ goes in the chevron's place: that a feed opens when tapped is already known, and the
            // long-press menu is not discoverable. With the width of a chevron, the names are not truncated.
            if hasActions {
                MistMoreMenu { feedActions }
            }
        }
        .padding(.leading, 18)
        .padding(.trailing, 10)
        .padding(.vertical, 11)
        .frame(minHeight: 52)
        .background(isSelected ? accentColor.opacity(0.12) : .clear)
        .contentShape(Rectangle())
        .overlay(alignment: .top) {
            if showsTopSeparator {
                Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 61)
            }
        }
        .contextMenu { feedActions }
    }

    private var hasActions: Bool { onRename != nil || onMove != nil || onDelete != nil }

    @ViewBuilder
    private var feedActions: some View {
        if let onRename {
            Button { onRename() } label: { SwiftUI.Label("Rename", systemImage: "pencil") }
        }
        if let onMove {
            Button { onMove() } label: { SwiftUI.Label("Move to folder", systemImage: "folder") }
        }
        if let onDelete {
            Button(role: .destructive) { onDelete() } label: {
                // Same text as Android: "Delete feed" would sound like deleting only the row.
                SwiftUI.Label("Unsubscribe", systemImage: "trash")
            }
        }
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
