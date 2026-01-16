import SwiftUI
import ComposeApp

// Type aliases for cleaner code
typealias NewsViewModel = NewsNewsViewModel
typealias NewsUiState = NewsNewsUiState
typealias NewsFilter = NewsNewsFilter

// MARK: - ViewModel Wrapper

/// Thin wrapper that observes Kotlin ViewModel state and exposes it to SwiftUI.
/// Avoids duplicating state - just forwards the NewsUiState directly.
@MainActor
class NewsViewModelWrapper: ObservableObject {
    /// The UI state from Kotlin ViewModel - single source of truth
    @Published private(set) var uiState: NewsUiState

    /// Error exposed for alert binding
    @Published var error: String?

    private let helper = KoinIOSHelperKt.koinHelper
    private var uiStateCancellable: Cancellable?

    // MARK: - Computed Properties (derived from uiState)

    var feeds: [NewsFeed] { Array(uiState.feeds) }
    var folders: [NewsFolder] { Array(uiState.folders) }
    var items: [NewsItem] { Array(uiState.items) }
    var isLoading: Bool { uiState.isLoading }
    var isRefreshing: Bool { uiState.isRefreshing }
    var searchQuery: String { uiState.searchQuery }
    var totalUnreadCount: Int { Int(uiState.totalUnreadCount) }
    var totalStarredCount: Int { Int(uiState.totalStarredCount) }
    var selectedFeed: NewsFeed? { uiState.selectedFeed }
    var selectedFolder: NewsFolder? { uiState.selectedFolder }
    var selectedItem: NewsItem? { uiState.selectedItem }

    var filteredFeeds: [NewsFeed] {
        let query = uiState.searchQuery.lowercased()
        guard !query.isEmpty else { return feeds }
        return feeds.filter { $0.title.lowercased().contains(query) }
    }

    init() {
        // Initialize with empty state
        self.uiState = NewsUiState(
            folders: [],
            feeds: [],
            items: [],
            selectedFeed: nil,
            selectedFolder: nil,
            selectedItem: nil,
            isLoading: true,
            isRefreshing: false,
            error: nil,
            searchQuery: "",
            currentFilter: .all,
            totalUnreadCount: 0,
            totalStarredCount: 0
        )
        observeState()
    }

    private func observeState() {
        // Observe UI State
        let uiStateWrapper = helper.observeNewsUiState()
        uiStateCancellable = uiStateWrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                if let errorMessage = state.error {
                    self?.error = errorMessage
                }
            }
        }
    }

    // MARK: - Actions (delegate to Kotlin helper methods)

    func refresh() {
        helper.newsRefresh()
    }

    func updateSearchQuery(_ query: String) {
        helper.newsUpdateSearchQuery(query: query)
    }

    func selectFeed(_ feed: NewsFeed) {
        helper.newsSelectFeed(feed: feed)
    }

    func selectFolder(_ folder: NewsFolder) {
        helper.newsSelectFolder(folder: folder)
    }

    func selectItem(_ item: NewsItem) {
        helper.newsSelectItem(item: item)
    }

    func toggleItemRead(itemId: Int64, isCurrentlyRead: Bool) {
        helper.newsToggleItemRead(itemId: itemId, isCurrentlyRead: isCurrentlyRead)
    }

    func toggleItemStarred(itemId: Int64, isCurrentlyStarred: Bool) {
        helper.newsToggleItemStarred(itemId: itemId, isCurrentlyStarred: isCurrentlyStarred)
    }

    func updateFilter(_ filter: NewsFilter) {
        helper.newsUpdateFilter(filter: filter)
    }

    func clearSelection() {
        helper.newsClearSelection()
    }

    func clearError() {
        helper.newsClearError()
    }

    func createFeed(url: String, folderId: Int64?) {
        helper.newsCreateFeed(url: url, folderId: folderId.map { KotlinLong(value: $0) })
    }

    func deleteFeed(feedId: Int64) {
        helper.newsDeleteFeed(feedId: feedId)
    }

    func renameFeed(feedId: Int64, newTitle: String) {
        helper.newsRenameFeed(feedId: feedId, newTitle: newTitle)
    }

    // MARK: - Folder Actions

    func createFolder(name: String) {
        helper.newsCreateFolder(name: name)
    }

    func deleteFolder(folderId: Int64) {
        helper.newsDeleteFolder(folderId: folderId)
    }

    func renameFolder(folderId: Int64, newName: String) {
        helper.newsRenameFolder(folderId: folderId, newName: newName)
    }

    func markAllRead() {
        guard let newestId = items.map({ $0.id }).max() else { return }
        helper.newsMarkAllRead(newestItemId: newestId)
    }

    func markFeedRead(feedId: Int64) {
        guard let newestId = items.map({ $0.id }).max() else { return }
        helper.newsMarkFeedRead(feedId: feedId, newestItemId: newestId)
    }

    // MARK: - Computed helpers for folder/feed grouping

    /// Feeds that don't belong to any folder
    var feedsWithoutFolder: [NewsFeed] {
        feeds.filter { $0.folderId == nil || $0.folderId?.int64Value == 0 }
    }

    /// Feeds belonging to a specific folder
    func feeds(inFolder folderId: Int64) -> [NewsFeed] {
        feeds.filter { $0.folderId?.int64Value == folderId }
    }

    /// Unread count for a specific folder (sum of all feeds in folder)
    func unreadCount(forFolder folderId: Int64) -> Int {
        feeds(inFolder: folderId).reduce(0) { $0 + Int($1.unreadCount) }
    }

    deinit {
        uiStateCancellable?.cancel()
    }
}
