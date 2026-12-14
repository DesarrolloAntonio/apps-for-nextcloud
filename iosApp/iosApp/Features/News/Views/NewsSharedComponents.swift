import SwiftUI
import ComposeApp

// NewsFilterRow has been replaced by AppHeroFilterCard in Core/Components.
// NewsQuickFiltersSection (below) now wraps AppHeroFilterCard so all modules share
// the same hero-card visual.

// MARK: - Loading View

/// Loading indicator for feeds
struct NewsLoadingView: View {
    var initialSyncProgress: Int? = nil

    var body: some View {
        VStack(spacing: 16) {
            ProgressView()
                .controlSize(.large)
            if let progress = initialSyncProgress {
                Text("Syncing articles…")
                    .font(.headline)
                Text("\(progress) articles downloaded")
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(.secondary)
            } else {
                Text("Loading feeds…")
                    .font(.headline)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

// MARK: - Sync Banner

/// Large "downloading articles" notice above the feed list. Feeds arrive in a second and articles
/// take much longer; the 11 pt "Syncing…" next to the group label went unnoticed, and the list looked
/// loaded and empty. It is only shown during the full sync (`initialSyncProgress != nil`) or the
/// initial load; a normal refresh keeps the small indicator.
struct NewsSyncBanner: View {
    let progress: Int?

    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 14) {
            ProgressView()
                .controlSize(.large)
                .tint(accent)
            VStack(alignment: .leading, spacing: 3) {
                Text("Syncing articles…")
                    .font(.headline)
                    .foregroundStyle(s.label)
                Text(progress.map { "\($0) articles downloaded" } ?? "Downloading feeds and articles")
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(s.secondary)
                    .contentTransition(.numericText())
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 18)
        .padding(.horizontal, 20)
        .mistCard()
        .padding(.horizontal, MistScheme.pad)
        .accessibilityElement(children: .combine)
        .animation(.default, value: progress)
    }
}

// MARK: - Empty State View

/// Empty state when no feeds exist
struct NewsEmptyStateView: View {
    let accentColor: Color
    let onAddFeed: () -> Void

    var body: some View {
        ContentUnavailableView {
            Label("No Feeds", systemImage: "newspaper")
        } description: {
            Text("Add your first RSS feed to get started")
        } actions: {
            Button {
                onAddFeed()
            } label: {
                Text("Add Feed")
            }
            .buttonStyle(.borderedProminent)
            .tint(accentColor)
        }
    }
}

// MARK: - Quick Filters Section

/// Section containing Unread and Starred filters
struct NewsQuickFiltersSection<Content: View>: View {
    let showChevron: Bool
    let accentColor: Color
    let totalUnreadCount: Int
    let totalStarredCount: Int
    let currentFilter: NewsFilter
    let showAllArticles: Bool
    let onUnread: () -> Void
    let onStarred: () -> Void
    @ViewBuilder let additionalContent: () -> Content

    init(
        showChevron: Bool,
        accentColor: Color,
        totalUnreadCount: Int,
        totalStarredCount: Int,
        currentFilter: NewsFilter,
        showAllArticles: Bool,
        onUnread: @escaping () -> Void,
        onStarred: @escaping () -> Void,
        @ViewBuilder additionalContent: @escaping () -> Content = { EmptyView() }
    ) {
        self.showChevron = showChevron
        self.accentColor = accentColor
        self.totalUnreadCount = totalUnreadCount
        self.totalStarredCount = totalStarredCount
        self.currentFilter = currentFilter
        self.showAllArticles = showAllArticles
        self.onUnread = onUnread
        self.onStarred = onStarred
        self.additionalContent = additionalContent
    }

    /// "Quick access" of the design (`V4News`): **two compact rows** in a glass group.
    ///
    /// Not two `AppHeroFilterCard`s (full-width gradient cards, blue and orange) like the design uses in
    /// Bookmarks and Deck: in News they would take half the sidebar to show two numbers. The same applies
    /// to the Notes sidebar.
    var body: some View {
        VStack(spacing: 0) {
            MistGroupLabel("Quick access")
            MistGroup {
                quickRow(title: "Unread", systemImage: "envelope.open.fill",
                         count: totalUnreadCount,
                         isSelected: showAllArticles && currentFilter == .unread,
                         showsTopSeparator: false, action: onUnread)
                quickRow(title: "Starred", systemImage: "star.fill",
                         count: totalStarredCount,
                         isSelected: showAllArticles && currentFilter == .starred,
                         showsTopSeparator: true, action: onStarred)
            }
            additionalContent()
        }
    }

    private func quickRow(title: String, systemImage: String, count: Int, isSelected: Bool,
                          showsTopSeparator: Bool, action: @escaping () -> Void) -> some View {
        MistGlyphRow(title: title,
                     systemImage: systemImage,
                     glyphColor: accentColor,
                     isSelected: isSelected,
                     selectionColor: accentColor,
                     showsTopSeparator: showsTopSeparator,
                     action: action) {
            if count > 0 {
                MistCount(value: count, tint: accentColor)
            }
            MistDisclosure()
        }
    }
}

// MARK: - Add Menu

/// Toolbar menu for adding feeds and folders
struct NewsAddMenu: View {
    let onAddFeed: () -> Void
    let onAddFolder: () -> Void

    var body: some View {
        Menu {
            Button {
                onAddFeed()
            } label: {
                SwiftUI.Label("Add Feed", systemImage: "plus.circle")
            }

            Button {
                onAddFolder()
            } label: {
                SwiftUI.Label("New Folder", systemImage: "folder.badge.plus")
            }
        } label: {
            Image(systemName: "plus")
        }
    }
}
