import SwiftUI
import ComposeApp

// MARK: - ViewModel Wrapper

/// Thin wrapper that observes Kotlin BookmarksViewModel state and exposes it to SwiftUI.
/// Follows the same pattern as NewsViewModelWrapper.
@MainActor
class BookmarksViewModelWrapper: ObservableObject {
    /// The UI state from Kotlin ViewModel - single source of truth
    @Published private(set) var uiState: BookmarksUiState
    @Published var searchQuery: String = ""
    @Published var error: String?

    private let viewModel: BookmarksViewModel
    private var uiStateCancellable: Cancellable?

    // MARK: - Computed Properties

    var bookmarks: [Bookmark] { Array(uiState.bookmarks) }
    /// Changes made offline and waiting to upload. Notes, News and Deck show them; here they were not even exposed.
    var pendingSyncCount: Int { Int(uiState.pendingSyncCount) }
    /// The bookmark has not uploaded yet (its row says "Pending").
    func isPending(_ bookmark: Bookmark) -> Bool { uiState.pendingBookmarkIds.contains(KotlinInt(int: bookmark.id)) }
    var folders: [Folder] { Array(uiState.folders) }
    var tags: [String] { Array(uiState.tags) }
    var selectedTags: Set<String> { uiState.selectedTags }
    var isLoading: Bool { uiState.isLoading }
    var isGridView: Bool { uiState.viewMode == .grid }
    var selectedFolder: Folder? { uiState.selectedFolder }
    var folderStack: [Folder] { Array(uiState.folderStack) }
    var currentFolderChildren: [Folder] { Array(uiState.currentFolderChildren) }
    var totalBookmarkCount: Int { Int(uiState.totalBookmarkCount) }
    var tagCounts: [String: Int] {
        // Bridge via NSDictionary + NSNumber instead of casting to [String: KotlinInt].
        // Kotlin Map<String, Int> values arrive as __NSCFNumber at runtime — the
        // forced cast to KotlinInt looks like it succeeds on the outer Dictionary
        // type but crashes on iteration ("Could not cast '__NSCFNumber' to
        // 'ComposeAppInt'"). NSNumber casts are polymorphic and work for both.
        let kotlinMap = uiState.tagCounts as NSDictionary
        var result: [String: Int] = [:]
        for (key, value) in kotlinMap {
            if let k = key as? String, let v = (value as? NSNumber)?.intValue {
                result[k] = v
            }
        }
        return result
    }
    var folderCounts: [Int32: Int] {
        // Same NSNumber bridging as tagCounts — Map<Int, Int> values come back
        // as __NSCFNumber and the forced cast to [KotlinInt: KotlinInt] crashes
        // on iteration.
        let kotlinMap = uiState.folderCounts as NSDictionary
        var result: [Int32: Int] = [:]
        for (key, value) in kotlinMap {
            if let k = (key as? NSNumber)?.int32Value,
               let v = (value as? NSNumber)?.intValue {
                result[k] = v
            }
        }
        return result
    }
    var currentUserId: String? { uiState.currentUserId }
    /// A folder is "mine" if it has no owner set or its owner is the logged-in user.
    func isOwnFolder(_ folder: Folder) -> Bool {
        guard let owner = folder.userId, let me = uiState.currentUserId, !me.isEmpty else { return true }
        return owner == me
    }

    /// Roots shared WITH ME on which the server grants `canWrite`.
    private var writableSharedFolders: Set<Int32> {
        (uiState.writableSharedFolders as? Set<Int32>) ?? Set()
    }

    /// Can I **manage** this folder (rename, move, delete, share)?
    ///
    /// Being the owner is not the only way: Nextcloud shares each folder with its own `canWrite`, and the
    /// web lets you change a shared folder **with write access**. Checking only `isOwnFolder` would leave
    /// those folders with *Details* as the only option.
    ///
    /// `inherited` is passed down by the tree: the permission is granted on the root of the shared
    /// subtree and its children inherit it.
    func canManageFolder(_ folder: Folder, inherited: Bool = false) -> Bool {
        if isOwnFolder(folder) { return true }
        return inherited || writableSharedFolders.contains(folder.id)
    }

    var isBulkMode: Bool { uiState.isBulkMode }
    var selectedBookmarks: Set<Int32> { (uiState.selectedBookmarks as? Set<Int32>) ?? Set() }
    var selectedBookmark: Bookmark? { uiState.selectedBookmark }
    var snackbarMessage: String? { uiState.snackbarMessage }

    // Tag dialogs
    var editingTag: String? { uiState.editingTag }

    /// The active view honours the sort picker (Recent and Frequent have a fixed order; server views
    /// are drawn as they arrive).
    var activeFilterAdmitsSort: Bool { uiState.activeFilter.supportsSorting }

    /// The REAL order of the list, for the subtitle, not the picker's when it is not used.
    var effectiveOrderLabel: String? {
        switch uiState.activeFilter {
        case .recent: return "by date added"
        case .frequentlyClicked: return "by clicks"
        default: return activeFilterAdmitsSort ? "by \(sortBy.displayName.lowercased())" : nil
        }
    }

    var activeFilter: BookmarkFilterOption {
        switch uiState.activeFilter {
        case .all: return .all
        case .root: return .noFolder
        case .recent: return .recent
        case .frequentlyClicked: return .frequentlyClicked
        case .sharedWithYou: return .sharedWithYou
        case .archived: return .archived
        case .duplicated: return .duplicated
        case .brokenLinks: return .brokenLinks
        case .untagged: return .untagged
        case .trash: return .trash
        // ⚠️ This `default` is required (the enum comes from Kotlin via Obj-C) and it is also a trap: it
        // swallows any missing filter and turns it into "All" **silently**. That is how UNTAGGED was lost:
        // the filter was selected but the title said "Bookmarks" and the row was not marked. If you add a
        // filter to the Kotlin enum, add it HERE too.
        default: return .all
        }
    }

    var sortBy: BookmarkSortOption {
        switch uiState.sortBy {
        case .lastModified: return .lastModified
        case .title: return .title
        case .url: return .url
        case .clickCount: return .clickCount
        case .added: return .added
        default: return .lastModified
        }
    }

    /// Screen title based on active filter or folder
    var screenTitle: String {
        if let folder = selectedFolder {
            return folder.title
        }
        switch activeFilter {
        case .all: return "Bookmarks"
        case .noFolder: return "No folder"
        case .recent: return "Recent"
        case .frequentlyClicked: return "Frequently Clicked"
        case .sharedWithYou: return "Shared with You"
        case .archived: return "Archived"
        case .duplicated: return "Duplicated"
        case .brokenLinks: return "Broken Links"
        case .untagged: return "Untagged"
        case .trash: return "Trash"
        }
    }

    /// Whether the active filter is the Trash bin (different actions: restore vs hard delete).
    var isTrashFilter: Bool { activeFilter == .trash }

    // MARK: - Init

    init() {
        self.uiState = BookmarksUiState(
            bookmarks: [],
            folders: [],
            tags: [],
            selectedFolder: nil,
            folderStack: [],
            currentFolderChildren: [],
            selectedTags: Set(),
            searchQuery: "",
            isLoading: true,
            isRefreshing: false,
            error: nil,
            pendingSyncCount: 0,
            pendingBookmarkIds: Set(),
            activeFilter: .all,
            folderEntryFilter: nil,
            scrollToTopEvent: 0,
            sortBy: .lastModified,
            viewMode: .list,
            snackbarMessage: nil,
            showCreateFolderDialog: false,
            editingFolder: nil,
            folderToDelete: nil,
            showMoveFolderPicker: false,
            movingFolder: nil,
            totalBookmarkCount: 0,
            folderCounts: [:],
            tagCounts: [:],
            editingTag: nil,
            selectedBookmark: nil,
            selectedBookmarks: Set(),
            isBulkMode: false,
            folderToShowDetails: nil,
            selectedFolders: Set(),
            isFolderSelectionMode: false,
            sharingFolder: nil,
            folderShares: [],
            folderPublicLink: nil,
            isLoadingShares: false,
            currentUserId: nil,
            writableSharedFolders: Set()
        )
        self.viewModel = KoinHelper.shared.getBookmarksViewModel()
        observeState()
    }

    private func observeState() {
        let wrapper = KoinIOSHelperKt.koinHelper.observeBookmarksUiState()
        uiStateCancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                if let errorMessage = state.error {
                    self?.error = errorMessage
                }
            }
        }
    }

    // MARK: - Bookmark Actions

    func refresh() async {
        viewModel.refreshBookmarks()
        // Wait for it to really finish, not half a second blindly. `refreshBookmarks()` raises
        // `isRefreshing`, not `isLoading`: watching only `isLoading` there was nothing to wait for and the
        // indicator went away on release.
        await awaitLoadingFinished { [weak self] in
            guard let self else { return false }
            return self.uiState.isRefreshing || self.isLoading
        }
    }

    func updateSearchQuery(_ query: String) {
        viewModel.updateSearchQuery(query: query)
    }

    func toggleTag(_ tag: String) {
        viewModel.toggleTag(tag: tag)
    }

    /// Enter a tag from the sidebar: replaces the selection instead of adding to it.
    /// The chips inside the list keep using `toggleTag`, which is multi-select there.
    func selectTag(_ tag: String) {
        viewModel.selectTag(tag: tag)
    }

    func toggleViewMode() {
        let newMode: BookmarkViewMode = isGridView ? .list : .grid
        viewModel.changeViewMode(viewMode: newMode)
    }

    func changeSortBy(_ sortOption: BookmarkSortOption) {
        let kotlinSortBy: BookmarkSortBy
        switch sortOption {
        case .lastModified: kotlinSortBy = .lastModified
        case .title: kotlinSortBy = .title
        case .url: kotlinSortBy = .url
        case .clickCount: kotlinSortBy = .clickCount
        case .added: kotlinSortBy = .added
        }
        viewModel.changeSortBy(sortBy: kotlinSortBy)
    }

    func selectFilter(_ filter: BookmarkFilterOption) {
        let kotlinFilter: BookmarkFilter
        switch filter {
        case .all: kotlinFilter = .all
        case .noFolder: kotlinFilter = .root
        case .recent: kotlinFilter = .recent
        case .frequentlyClicked: kotlinFilter = .frequentlyClicked
        case .sharedWithYou: kotlinFilter = .sharedWithYou
        case .archived: kotlinFilter = .archived
        case .duplicated: kotlinFilter = .duplicated
        case .brokenLinks: kotlinFilter = .brokenLinks
        case .untagged: kotlinFilter = .untagged
        case .trash: kotlinFilter = .trash
        }
        viewModel.selectFilter(filter: kotlinFilter)
    }

    /// - Parameter folderIdOverride: destination folder chosen in the sheet.
    ///   `-1` = root ("No folder"); `>= 0` = that folder id.
    func createBookmark(url: String, title: String, description: String, tags: [String], folderIdOverride: Int32) {
        viewModel.createBookmark(
            url: url,
            title: title,
            description: description,
            tags: tags,
            folderIdOverride: KotlinInt(int: folderIdOverride)
        )
    }

    func updateBookmark(bookmark: Bookmark, title: String, description: String, tags: [String], url: String) {
        viewModel.updateBookmark(bookmark: bookmark, title: title, description: description, tags: tags, url: url, folders: nil)
    }

    func deleteBookmark(bookmarkId: Int32) {
        viewModel.deleteBookmark(bookmarkId: bookmarkId)
    }

    // MARK: - Trash actions

    func restoreBookmark(_ bookmark: Bookmark) {
        viewModel.restoreBookmark(bookmark: bookmark)
    }

    func permanentlyDeleteBookmark(_ bookmark: Bookmark) {
        viewModel.permanentlyDeleteBookmark(bookmark: bookmark)
    }

    func emptyTrash() {
        viewModel.emptyTrash()
    }

    func clickBookmark(_ bookmark: Bookmark) {
        viewModel.clickBookmark(bookmark: bookmark)
    }

    func selectBookmark(_ bookmark: Bookmark?) {
        viewModel.selectBookmark(bookmark: bookmark)
    }

    // MARK: - Folder Navigation

    func navigateToFolder(_ folder: Folder) {
        viewModel.navigateToFolder(folder: folder)
    }

    func navigateUp() -> Bool {
        return viewModel.navigateUp()
    }

    func navigateToRoot() {
        viewModel.navigateToRoot()
    }

    // MARK: - Folder Management

    func showCreateFolderDialog() {
        viewModel.showCreateFolderDialog()
    }

    func dismissCreateFolderDialog() {
        viewModel.dismissCreateFolderDialog()
    }

    func createFolder(title: String) {
        let parentId = selectedFolder?.id ?? Int32(-1)
        viewModel.createFolder(title: title, parentFolder: KotlinInt(int: parentId))
    }

    func showEditFolder(_ folder: Folder) {
        viewModel.showEditFolder(folder: folder)
    }

    func dismissEditFolder() {
        viewModel.dismissEditFolder()
    }

    func renameFolder(_ folder: Folder, newTitle: String) {
        viewModel.renameFolder(folder: folder, newTitle: newTitle)
    }

    func showDeleteFolder(_ folder: Folder) {
        viewModel.showDeleteFolder(folder: folder)
    }

    func dismissDeleteFolder() {
        viewModel.dismissDeleteFolder()
    }

    func deleteFolder(_ folder: Folder) {
        viewModel.deleteFolder(folder: folder)
    }

    // MARK: Folder bulk selection (Android parity: mode auto-activates while selection non-empty)

    var isFolderSelectionMode: Bool { uiState.isFolderSelectionMode }
    var selectedFolderIds: Set<Int32> { (uiState.selectedFolders as? Set<Int32>) ?? Set() }

    func toggleFolderSelection(_ folderId: Int32) {
        viewModel.toggleFolderSelection(folderId: folderId)
    }

    func clearFolderSelection() {
        viewModel.clearFolderSelection()
    }

    func deleteSelectedFolders() {
        viewModel.deleteSelectedFolders()
    }

    func moveSelectedFolders(targetFolderId: Int32) {
        viewModel.moveSelectedFolders(targetFolderId: targetFolderId)
    }

    // MARK: Folder sharing (state lives in the shared VM; the sheet reads it live)

    var folderShares: [Share] { Array(uiState.folderShares) }
    var folderPublicLink: String? { uiState.folderPublicLink }
    var isLoadingShares: Bool { uiState.isLoadingShares }

    /// Loads shares + public link for the folder and marks it as the sharing target.
    func showShareFolder(_ folder: Folder) {
        viewModel.showShareFolder(folder: folder)
    }

    func dismissShareFolder() {
        viewModel.dismissShareFolder()
    }

    func shareWithUser(_ username: String, canWrite: Bool, canShare: Bool) {
        viewModel.shareWithUser(username: username, canWrite: canWrite, canShare: canShare)
    }

    func updateSharePermissions(shareId: Int32, canWrite: Bool, canShare: Bool) {
        viewModel.updateSharePermissions(shareId: shareId, canWrite: canWrite, canShare: canShare)
    }

    func deleteShare(shareId: Int32) {
        viewModel.deleteShare(shareId: shareId)
    }

    func togglePublicLink() {
        viewModel.togglePublicLink()
    }

    /// Restore a trashed folder back to its original parent (Trash view).
    func restoreTrashedFolder(_ folder: Folder) {
        viewModel.restoreTrashedFolder(folder: folder)
    }

    /// Permanently delete a folder already in trash — cannot be undone (Trash view).
    func permanentlyDeleteFolder(_ folder: Folder) {
        viewModel.permanentlyDeleteFolder(folder: folder)
    }

    func showMoveFolderPicker(_ folder: Folder) {
        viewModel.showMoveFolderPicker(folder: folder)
    }

    func dismissMoveFolderPicker() {
        viewModel.dismissMoveFolderPicker()
    }

    func moveFolder(_ folder: Folder, targetFolderId: Int32) {
        viewModel.moveFolder(folder: folder, targetFolderId: targetFolderId)
    }

    func moveBookmarkToFolder(_ bookmark: Bookmark, targetFolderId: Int32) {
        viewModel.moveBookmarkToFolder(bookmark: bookmark, targetFolderId: targetFolderId)
    }

    // MARK: - Tag Management

    func showEditTag(_ tag: String) {
        viewModel.showEditTag(tag: tag)
    }

    func dismissEditTag() {
        viewModel.dismissEditTag()
    }

    func renameTag(oldTag: String, newTag: String) {
        viewModel.renameTag(oldTag: oldTag, newTag: newTag)
    }

    func deleteTag(_ tag: String) {
        viewModel.deleteTag(tag: tag)
    }

    // MARK: - Bulk Operations

    func toggleBulkMode() {
        viewModel.toggleBulkMode()
    }

    func toggleBookmarkSelection(_ bookmarkId: Int32) {
        viewModel.toggleBookmarkSelection(bookmarkId: bookmarkId)
    }

    func selectAllBookmarks() {
        viewModel.selectAllBookmarks()
    }

    func clearSelection() {
        viewModel.clearSelection()
    }

    func deleteSelectedBookmarks() {
        viewModel.deleteSelectedBookmarks()
    }

    func moveSelectedToFolder(_ targetFolderId: Int32) {
        viewModel.moveSelectedToFolder(targetFolderId: targetFolderId)
    }

    func addTagsToSelected(_ tags: [String]) {
        viewModel.addTagsToSelected(tags: tags)
    }

    // MARK: - Snackbar

    func clearSnackbar() {
        viewModel.clearSnackbar()
    }

    deinit {
        uiStateCancellable?.cancel()
    }
}
