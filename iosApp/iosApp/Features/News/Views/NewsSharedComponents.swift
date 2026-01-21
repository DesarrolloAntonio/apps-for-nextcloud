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

// MARK: - All Articles Row

/// Prominent row for "All Articles" filter
struct NewsAllArticlesRow: View {
    let isSelected: Bool
    let showChevron: Bool
    let accentColor: Color

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: "newspaper.fill")
                .font(.title3)
                .foregroundStyle(.white)

            VStack(alignment: .leading, spacing: 2) {
                Text("All Articles")
                    .font(.headline)
                    .foregroundStyle(.white)

                Text("View all your feeds")
                    .font(.caption)
                    .foregroundStyle(.white.opacity(0.8))
            }

            Spacer()

            if showChevron {
                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundStyle(.white.opacity(0.6))
            }
        }
        .padding(showChevron ? 16 : 12)
        .background(
            RoundedRectangle(cornerRadius: showChevron ? 16 : 12)
                .fill(accentColor)
                .overlay(
                    RoundedRectangle(cornerRadius: showChevron ? 16 : 12)
                        .stroke(isSelected ? Color.white : Color.clear, lineWidth: 3)
                )
        )
    }
}

// MARK: - Filter Row

/// Row for quick filter options (Unread, Starred)
struct NewsFilterRow: View {
    let title: String
    let icon: String
    let iconColor: Color
    let count: Int
    let isSelected: Bool
    let showChevron: Bool

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.title2)
                .foregroundStyle(iconColor)
                .frame(width: 32)

            Text(title)
                .font(.body)
                .foregroundStyle(.primary)

            Spacer()

            if count > 0 {
                Text("\(count)")
                    .font(.body)
                    .foregroundStyle(.secondary)
            }

            if showChevron {
                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundStyle(.tertiary)
            }
        }
        .padding(.vertical, showChevron ? 12 : 8)
        .padding(.horizontal, showChevron ? 12 : 8)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(isSelected ? iconColor.opacity(0.15) : Color(.systemBackground))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(isSelected ? iconColor : Color.clear, lineWidth: 2)
        )
    }
}

// MARK: - Loading View

/// Loading indicator for feeds
struct NewsLoadingView: View {
    var body: some View {
        VStack(spacing: 16) {
            ProgressView()
                .scaleEffect(1.2)
            Text("Loading feeds...")
                .foregroundStyle(.secondary)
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

/// Section containing All Articles, Unread, and Starred filters
struct NewsQuickFiltersSection<Content: View>: View {
    let showChevron: Bool
    let accentColor: Color
    let totalUnreadCount: Int
    let totalStarredCount: Int
    let currentFilter: NewsFilter
    let showAllArticles: Bool
    let onAllArticles: () -> Void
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
        onAllArticles: @escaping () -> Void,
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
        self.onAllArticles = onAllArticles
        self.onUnread = onUnread
        self.onStarred = onStarred
        self.additionalContent = additionalContent
    }

    var body: some View {
        Section {
            // All Articles
            Button(action: onAllArticles) {
                NewsAllArticlesRow(
                    isSelected: showAllArticles && currentFilter == .all,
                    showChevron: showChevron,
                    accentColor: accentColor
                )
            }
            .buttonStyle(.plain)

            // Unread
            Button(action: onUnread) {
                NewsFilterRow(
                    title: "Unread",
                    icon: "circle.fill",
                    iconColor: .accentColor,
                    count: totalUnreadCount,
                    isSelected: showAllArticles && currentFilter == .unread,
                    showChevron: showChevron
                )
            }
            .buttonStyle(.plain)

            // Starred
            Button(action: onStarred) {
                NewsFilterRow(
                    title: "Starred",
                    icon: "star.fill",
                    iconColor: .yellow,
                    count: totalStarredCount,
                    isSelected: showAllArticles && currentFilter == .starred,
                    showChevron: showChevron
                )
            }
            .buttonStyle(.plain)

            additionalContent()
        }
        .listRowInsets(EdgeInsets(top: showChevron ? 8 : 4, leading: showChevron ? 16 : 8, bottom: showChevron ? 8 : 4, trailing: showChevron ? 16 : 8))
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
