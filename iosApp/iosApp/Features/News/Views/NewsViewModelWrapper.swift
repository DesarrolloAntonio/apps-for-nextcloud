import SwiftUI
import ComposeApp

// Type aliases for cleaner code
typealias NewsViewModel = NewsNewsViewModel
typealias NewsUiState = NewsNewsUiState
typealias NewsFilter = NewsNewsFilter
typealias NewsSettings = NewsNewsSettings
typealias NewsUiAction = NewsNewsUiAction
typealias KotlinImagePosition = NewsImagePosition
typealias KotlinImageSize = NewsImageSize
typealias KotlinFolderTapBehavior = NewsFolderTapBehavior
typealias KotlinSortOption = NewsNewsSortOption
typealias KotlinSwipeAction = NewsNewsSwipeAction

// MARK: - ViewModel Wrapper

/// The state of the shared `NewsViewModel`, and what can be done with it.
@MainActor
class NewsViewModelWrapper: KotlinState<NewsUiState> {
    /// The text of the search field. It goes up at once, so it only differs from the ViewModel's when that one has
    /// changed it: see `take`.
    @Published var searchQuery: String {
        didSet {
            if searchQuery != oldValue { helper.newsUpdateSearchQuery(query: searchQuery) }
        }
    }
    @Published private var failure = FailureNotice()

    private let helper = KoinIOSHelperKt.koinHelper

    // MARK: - Computed Properties (derived from uiState)

    var feeds: [NewsFeed] { Array(uiState.feeds) }
    var folders: [NewsFolder] { Array(uiState.folders) }
    /// Folders filtered by hideEmptyFolders setting — use this instead of `folders` for display.
    var visibleFolders: [NewsFolder] { Array(uiState.visibleFolders) }
    var items: [NewsItem] { Array(uiState.items) }
    var isLoading: Bool { uiState.isLoading }
    var isRefreshing: Bool { uiState.isRefreshing }
    var error: String? { failure.alert }

    /// Why there are no feeds to show, when it is because they could not be loaded, and not because a change failed.
    var loadFailure: UiText? {
        uiState.error.flatMap { helper.isNewsSyncFailure(error: $0) ? $0 : nil }
    }

    /// The one of the feeds. A retry is a refresh, so with nothing to show that is a load too.
    var phase: ListPhase {
        listPhase(
            hasContent: !uiState.feeds.isEmpty,
            isLoading: isLoading || isRefreshing,
            hasFailed: loadFailure != nil
        )
    }

    var totalUnreadCount: Int { Int(uiState.totalUnreadCount) }
    var totalStarredCount: Int { Int(uiState.totalStarredCount) }
    var selectedFeed: NewsFeed? { uiState.selectedFeed }
    var selectedFolder: NewsFolder? { uiState.selectedFolder }
    var selectedItem: NewsItem? { uiState.selectedItem }
    var settings: NewsSettings { uiState.settings }

    var pendingSyncCount: Int { Int(uiState.pendingSyncCount) }
    var isSyncing: Bool { uiState.isSyncing }
    var initialSyncProgress: Int? { uiState.initialSyncProgress?.intValue }
    /// Large sync notice over the feed list (see `NewsSyncBanner`): during the full article
    /// download, or during the initial load when the feeds are already drawn.
    var showsSyncBanner: Bool {
        initialSyncProgress != nil || (isLoading && !uiState.feeds.isEmpty)
    }

    // MARK: - Search Result Counts (for global article search)

    /// Whether a search is currently active
    var isSearching: Bool { !uiState.searchQuery.isEmpty }

    // While searching, these replace the unread and starred counts.

    /// Search results count for unread articles
    var searchResultUnreadCount: Int { Int(uiState.searchResultUnreadCount) }

    /// Search results count for starred articles
    var searchResultStarredCount: Int { Int(uiState.searchResultStarredCount) }

    /// Get the display count for a feed (search results if searching, otherwise unread)
    func displayCount(for feed: NewsFeed) -> Int {
        if isSearching {
            // Access Kotlin map directly to avoid conversion issues
            let kotlinMap = uiState.searchResultCountByFeed
            let key = KotlinLong(value: feed.id)
            if let count = kotlinMap[key] {
                return count.intValue
            }
            return 0
        } else {
            return Int(feed.unreadCount)
        }
    }

    /// Get the display count for a folder (sum of feed counts)
    func displayCount(forFolder folderId: Int64) -> Int {
        if isSearching {
            var total = 0
            for feed in feeds(inFolder: folderId) {
                total += displayCount(for: feed)
            }
            return total
        } else {
            return unreadCount(forFolder: folderId)
        }
    }

    init() {
        // This object lives as long as the screen, and the ViewModel may have been left with the list open.
        helper.newsSetArticlesPaneVisible(visible: false)
        let flow = helper.observeNewsUiState()
        searchQuery = flow.currentValue()?.searchQuery ?? ""
        super.init(flow)
    }

    override func take(_ new: NewsUiState) {
        super.take(new)
        failure.take(new.error, isLoad: loadFailure != nil, phase: phase)
        // Compared with what the ViewModel has NOW and not with this state, which is already late: taking back the
        // echo of what was typed would eat letters.
        if now.searchQuery != searchQuery { searchQuery = now.searchQuery }
    }

    // MARK: - Actions (delegate to Kotlin helper methods)

    func refresh() async {
        helper.newsRefresh()
        // Wait for it to really finish. News has its own refresh flag, so both are checked.
        await awaitLoadingFinished { [weak self] in
            (self?.isRefreshing ?? false) || (self?.isLoading ?? false)
        }
    }

    // Going somewhere is drawn at once. The state would arrive a moment later, and the new list would open with the
    // title, the articles and the "Mark all as read" of the previous one.

    func selectFeed(_ feed: NewsFeed) {
        helper.newsSelectFeed(feed: feed)
        take(now)
    }

    func selectFolder(_ folder: NewsFolder) {
        helper.newsSelectFolder(folder: folder)
        take(now)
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
        take(now)
    }

    /// The list of the whole account opens or closes. The ViewModel only loads "All" while it is on screen.
    func setArticlesPaneVisible(_ visible: Bool) {
        helper.newsSetArticlesPaneVisible(visible: visible)
    }

    func clearError() {
        failure = FailureNotice()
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

    /// `folderId == nil` moves the feed to the root.
    func moveFeed(feedId: Int64, folderId: Int64?) {
        helper.newsMoveFeed(feedId: feedId, folderId: folderId.map { KotlinLong(value: $0) })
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

    func syncPendingChanges() {
        helper.newsSyncPendingChanges()
    }

    /// Notify ViewModel that the News screen is visible again.
    /// Triggers a silent push of pending changes (ViewModel is singleton, init only runs once).
    func onScreenResumed() {
        helper.newsOnScreenResumed()
    }

    /// What "Mark all as read" would do with the list on screen. `nil` if there is no article.
    func markAllRequest() -> NewsMarkAllRequest? {
        let state = uiState
        return state.markAllRead().map { NewsMarkAllRequest(scope: scopeName(of: state), action: $0) }
    }

    func markAll(_ request: NewsMarkAllRequest) {
        KoinHelper.shared.getNewsViewModel().onAction(action: request.action)
    }

    /// The end of "This marks every article in …".
    private func scopeName(of state: NewsUiState) -> String {
        switch state.markAllScope {
        case .search, .starred: return String(localized: "this list")
        case .feed: return "\"\(state.selectedFeed?.title ?? "")\""
        case .folder: return "\"\(state.selectedFolder?.name ?? "")\""
        // Swift asks for this case because the enum is Kotlin's. A scope that is not above is told as the widest one.
        default: return String(localized: "all feeds")
        }
    }

    func markItemsAsReadOnScroll(itemIds: [KotlinLong]) {
        helper.newsMarkItemsAsReadOnScroll(itemIds: itemIds)
    }

    // MARK: - Settings Actions

    func updateSettings(_ newSettings: NewsSettings) {
        helper.newsUpdateSettings(settings: newSettings)
    }

    /// Helper to create a copy of settings with specific properties changed.
    /// This centralizes the copy logic and avoids duplicating all properties in every update method.
    private func copySettings(
        showThumbnails: Bool? = nil,
        dimReadArticles: Bool? = nil,
        imagePosition: KotlinImagePosition? = nil,
        imageSize: KotlinImageSize? = nil,
        hideEmptyFolders: Bool? = nil,
        folderTapBehavior: KotlinFolderTapBehavior? = nil,
        markReadOnOpen: Bool? = nil,
        markReadOnScroll: Bool? = nil,
        openInExternalBrowser: Bool? = nil,
        refreshOnOpen: Bool? = nil,
        sortOption: KotlinSortOption? = nil,
        swipeLeftAction: KotlinSwipeAction? = nil,
        swipeRightAction: KotlinSwipeAction? = nil
    ) -> NewsSettings {
        settings.doCopy(
            showThumbnails: showThumbnails ?? settings.showThumbnails,
            dimReadArticles: dimReadArticles ?? settings.dimReadArticles,
            imagePosition: imagePosition ?? settings.imagePosition,
            imageSize: imageSize ?? settings.imageSize,
            hideEmptyFolders: hideEmptyFolders ?? settings.hideEmptyFolders,
            folderTapBehavior: folderTapBehavior ?? settings.folderTapBehavior,
            markReadOnOpen: markReadOnOpen ?? settings.markReadOnOpen,
            markReadOnScroll: markReadOnScroll ?? settings.markReadOnScroll,
            openInExternalBrowser: openInExternalBrowser ?? settings.openInExternalBrowser,
            refreshOnOpen: refreshOnOpen ?? settings.refreshOnOpen,
            sortOption: sortOption ?? settings.sortOption,
            swipeLeftAction: swipeLeftAction ?? settings.swipeLeftAction,
            swipeRightAction: swipeRightAction ?? settings.swipeRightAction
        )
    }

    func updateShowThumbnails(_ value: Bool) {
        updateSettings(copySettings(showThumbnails: value))
    }

    func updateDimReadArticles(_ value: Bool) {
        updateSettings(copySettings(dimReadArticles: value))
    }

    func updateImagePosition(_ value: KotlinImagePosition) {
        updateSettings(copySettings(imagePosition: value))
    }

    func updateImageSize(_ value: KotlinImageSize) {
        updateSettings(copySettings(imageSize: value))
    }

    func updateHideEmptyFolders(_ value: Bool) {
        updateSettings(copySettings(hideEmptyFolders: value))
    }

    func updateFolderTapBehavior(_ value: KotlinFolderTapBehavior) {
        updateSettings(copySettings(folderTapBehavior: value))
    }

    func updateMarkReadOnOpen(_ value: Bool) {
        updateSettings(copySettings(markReadOnOpen: value))
    }

    func updateMarkReadOnScroll(_ value: Bool) {
        updateSettings(copySettings(markReadOnScroll: value))
    }

    func updateOpenInExternalBrowser(_ value: Bool) {
        updateSettings(copySettings(openInExternalBrowser: value))
    }

    func updateRefreshOnOpen(_ value: Bool) {
        updateSettings(copySettings(refreshOnOpen: value))
    }

    func updateSortOption(_ value: KotlinSortOption) {
        updateSettings(copySettings(sortOption: value))
    }

    func updateSwipeLeftAction(_ value: KotlinSwipeAction) {
        updateSettings(copySettings(swipeLeftAction: value))
    }

    func updateSwipeRightAction(_ value: KotlinSwipeAction) {
        updateSettings(copySettings(swipeRightAction: value))
    }

    // MARK: - Computed helpers for folder/feed grouping

    /// Feeds belonging to a specific folder
    func feeds(inFolder folderId: Int64) -> [NewsFeed] {
        feeds.filter { $0.folderId?.int64Value == folderId }
    }

    /// Unread count for a specific folder (sum of all feeds in folder)
    func unreadCount(forFolder folderId: Int64) -> Int {
        feeds(inFolder: folderId).reduce(0) { $0 + Int($1.unreadCount) }
    }

    /// Get feed title by feed ID
    func feedTitle(forFeedId feedId: Int64) -> String? {
        feeds.first { $0.id == feedId }?.title
    }
}

/// "Mark all as read" waiting for its answer. What is asked and what will be done go together, both from when the
/// button was tapped: it cannot be undone, and what is open can change under the dialog.
struct NewsMarkAllRequest {
    let scope: String
    let action: NewsUiAction
}
