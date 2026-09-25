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

/// Aviso grande de «descargando artículos» encima de la lista de feeds. Los feeds llegan en un
/// segundo y los artículos tardan bastante más; el «Syncing…» de 11 pt al lado de la etiqueta del
/// grupo no se veía, y la lista parecía cargada y vacía. Sólo se enseña en la sincronización
/// completa (`initialSyncProgress != nil`) o en la carga inicial; un refresco normal sigue con el
/// indicador pequeño.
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

// MARK: - Background Gradient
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

    /// «Quick access» del lienzo (`V4News`): **dos filas compactas** en un grupo de cristal.
    ///
    /// Eran dos `AppHeroFilterCard` —tarjetas de degradado a todo lo ancho, azul y naranja— que el
    /// lienzo usa en Bookmarks y Deck, pero NO en News: aquí se comían media barra lateral para
    /// decir dos cifras. El mismo error que se corrigió en el sidebar de Notes.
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
                MistCount(value: count > 999 ? 999 : count, tint: accentColor)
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
