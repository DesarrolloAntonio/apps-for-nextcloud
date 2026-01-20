import SwiftUI
import ComposeApp

// Type aliases for cleaner code
typealias NewsViewModel = NewsNewsViewModel
typealias NewsUiState = NewsNewsUiState
typealias NewsFilter = NewsNewsFilter
typealias NewsSettings = NewsNewsSettings
typealias KotlinImagePosition = NewsImagePosition
typealias KotlinImageSize = NewsImageSize
typealias KotlinFolderTapBehavior = NewsFolderTapBehavior
typealias KotlinSortOption = NewsNewsSortOption
typealias KotlinSwipeAction = NewsNewsSwipeAction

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
    var settings: NewsSettings { uiState.settings }

    var filteredFeeds: [NewsFeed] {
        let query = uiState.searchQuery.lowercased()
        guard !query.isEmpty else { return feeds }
        return feeds.filter { $0.title.lowercased().contains(query) }
    }

    init() {
        // Initialize with empty state including default settings
        let defaultSettings = NewsSettings(
            showThumbnails: true,
            dimReadArticles: false,
            imagePosition: .right,
            imageSize: .compact,
            folderTapBehavior: .entireRow,
            markReadOnOpen: true,
            openInExternalBrowser: false,
            refreshOnOpen: true,
            refreshIntervalMinutes: 30,
            sortNewestFirst: true,
            sortOption: .newestFirst,
            swipeLeftAction: .star,
            swipeRightAction: .markRead
        )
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
            totalStarredCount: 0,
            settings: defaultSettings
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

    // MARK: - Settings Actions

    func updateSettings(_ newSettings: NewsSettings) {
        helper.newsUpdateSettings(settings: newSettings)
    }

    /// Helper to update a single setting property
    func updateShowThumbnails(_ value: Bool) {
        let newSettings = settings.doCopy(
            showThumbnails: value,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateDimReadArticles(_ value: Bool) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: value,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateImagePosition(_ value: KotlinImagePosition) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: value,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateImageSize(_ value: KotlinImageSize) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: value,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateFolderTapBehavior(_ value: KotlinFolderTapBehavior) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: value,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateMarkReadOnOpen(_ value: Bool) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: value,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateOpenInExternalBrowser(_ value: Bool) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: value,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateRefreshOnOpen(_ value: Bool) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: value,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateRefreshIntervalMinutes(_ value: Int32) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: value,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateSortNewestFirst(_ value: Bool) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: value,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateSwipeLeftAction(_ value: KotlinSwipeAction) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: value,
            swipeRightAction: settings.swipeRightAction
        )
        updateSettings(newSettings)
    }

    func updateSwipeRightAction(_ value: KotlinSwipeAction) {
        let newSettings = settings.doCopy(
            showThumbnails: settings.showThumbnails,
            dimReadArticles: settings.dimReadArticles,
            imagePosition: settings.imagePosition,
            imageSize: settings.imageSize,
            folderTapBehavior: settings.folderTapBehavior,
            markReadOnOpen: settings.markReadOnOpen,
            openInExternalBrowser: settings.openInExternalBrowser,
            refreshOnOpen: settings.refreshOnOpen,
            refreshIntervalMinutes: settings.refreshIntervalMinutes,
            sortNewestFirst: settings.sortNewestFirst,
            sortOption: settings.sortOption,
            swipeLeftAction: settings.swipeLeftAction,
            swipeRightAction: value
        )
        updateSettings(newSettings)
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
