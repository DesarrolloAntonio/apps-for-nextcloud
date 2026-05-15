import SwiftUI
import ComposeApp

// MARK: - Search Scope

/// Search scope options for News
enum NewsSearchScope: String, CaseIterable {
    case articles = "Articles"
    case feeds = "Feeds"

    var icon: String {
        switch self {
        case .articles: return "doc.text"
        case .feeds: return "list.bullet"
        }
    }

    var prompt: String {
        switch self {
        case .articles: return "Search articles"
        case .feeds: return "Search feeds"
        }
    }
}

// MARK: - Search Filtering Helper

/// Helper struct for filtering feeds and folders based on search
/// Data is passed in to avoid @MainActor isolation issues
struct NewsSearchFilter {
    let searchText: String
    let searchScope: NewsSearchScope
    let folders: [NewsFolder]
    let feeds: [NewsFeed]
    let feedsWithoutFolder: [NewsFeed]
    let feedsInFolder: (Int64) -> [NewsFeed]

    var isFilteringFeeds: Bool {
        !searchText.isEmpty && searchScope == .feeds
    }

    private var query: String {
        searchText.lowercased()
    }

    var filteredFolders: [NewsFolder] {
        guard isFilteringFeeds else { return folders }
        return folders.filter { folder in
            folder.name.lowercased().contains(query) ||
            feedsInFolder(folder.id).contains { $0.title.lowercased().contains(query) }
        }
    }

    var filteredFeedsWithoutFolder: [NewsFeed] {
        guard isFilteringFeeds else { return feedsWithoutFolder }
        return feedsWithoutFolder.filter { $0.title.lowercased().contains(query) }
    }

    func filteredFeeds(inFolder folderId: Int64) -> [NewsFeed] {
        let folderFeeds = feedsInFolder(folderId)
        guard isFilteringFeeds else { return folderFeeds }
        return folderFeeds.filter { $0.title.lowercased().contains(query) }
    }
}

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
                .scaleEffect(1.2)
            if let progress = initialSyncProgress {
                Text("Syncing articles… \(progress)")
                    .foregroundStyle(.secondary)
            } else {
                Text("Loading feeds...")
                    .foregroundStyle(.secondary)
            }
        }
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

// MARK: - Background Gradient

/// Standard background gradient for News views - adapts to dark mode
struct NewsBackgroundGradient: View {
    @Environment(\.colorScheme) private var colorScheme
    let colors: [Color]

    var body: some View {
        LinearGradient(
            colors: colorScheme == .dark ? [
                Color(hex: "000000"),
                Color(hex: "1C1C1E")
            ] : colors,
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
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

    var body: some View {
        Section {
            AppHeroFilterCard(
                title: "Unread",
                subtitle: "Articles not yet read",
                icon: "circle.fill",
                tint: accentColor,
                count: totalUnreadCount,
                isSelected: showAllArticles && currentFilter == .unread,
                showChevron: showChevron,
                action: onUnread
            )

            AppHeroFilterCard(
                title: "Starred",
                subtitle: "Your saved articles",
                icon: "star.fill",
                tint: .orange,
                count: totalStarredCount,
                isSelected: showAllArticles && currentFilter == .starred,
                showChevron: showChevron,
                action: onStarred
            )

            additionalContent()
        }
        .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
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
