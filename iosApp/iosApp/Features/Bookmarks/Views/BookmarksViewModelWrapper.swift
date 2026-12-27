import SwiftUI
import ComposeApp

// MARK: - ViewModel Wrapper

/// The state of the shared `BookmarksViewModel`, and what can be done with it.
@MainActor
class BookmarksViewModelWrapper: KotlinState<BookmarksUiState> {
    /// The text of the search field. It goes up at once, so it only differs from the ViewModel's when that one has
    /// changed it (opening another view clears the search): see `take`.
    @Published var searchQuery: String {
        didSet {
            if searchQuery != oldValue { viewModel.updateSearchQuery(query: searchQuery) }
        }
    }
    @Published private var failure = FailureNotice()

    private let viewModel: BookmarksViewModel

    // MARK: - Computed Properties

    var bookmarks: [Bookmark] { Array(uiState.bookmarks) }
    /// Changes made offline and waiting to upload.
    var pendingSyncCount: Int { Int(uiState.pendingSyncCount) }
    /// The bookmark has not uploaded yet (its row says "Pending").
    func isPending(_ bookmark: Bookmark) -> Bool { uiState.pendingBookmarkIds.contains(KotlinInt(int: bookmark.id)) }
    var folders: [Folder] { Array(uiState.folders) }
    var tags: [String] { Array(uiState.tags) }
    var selectedTags: Set<String> { uiState.selectedTags }
    var isLoading: Bool { uiState.isLoading }
    var error: String? { failure.alert }

    /// The one of the open view, with its folder cards. The ViewModel only has an error when a view could not be loaded.
    var phase: ListPhase {
        listPhase(
            hasContent: !uiState.bookmarks.isEmpty || !folderCards.isEmpty,
            isLoading: isLoading || uiState.isRefreshing,
            hasFailed: uiState.error != nil
        )
    }

    /// Folders to render as cards in the content pane:
    /// - "Shared with You" (folders shared with me) and Trash (deleted folders), whose folders
    ///   only exist in `currentFolderChildren`.
    /// - Browsing INSIDE a folder (`selectedFolder != nil`, filter is ALL): its subfolders, to go
    ///   down without going back to the sidebar's tree (same as Android's in-folder folder cards).
    /// Root "All bookmarks" stays card-free (the sidebar already lists the root folders).
    var folderCards: [Folder] {
        switch activeFilter {
        case .sharedWithYou, .trash:
            return currentFolderChildren
        case .all where selectedFolder != nil:
            return currentFolderChildren
        default:
            return []
        }
    }
    var isGridView: Bool { uiState.viewMode == .grid }
    var selectedFolder: Folder? { uiState.selectedFolder }
    /// There is a folder above the open one, so going back goes up to it.
    var hasParentFolder: Bool { !uiState.folderStack.isEmpty }
    /// The open folder was entered from a view with folder cards ("Shared with You"), so going back returns to it.
    var enteredFolderFromFilter: Bool {
        guard selectedFolder != nil, let entry = uiState.folderEntryFilter else { return false }
        return entry != .all
    }
    var currentFolderChildren: [Folder] { Array(uiState.currentFolderChildren) }
    var totalBookmarkCount: Int { Int(uiState.totalBookmarkCount) }
    /// How many bookmarks have this tag. One look at the Kotlin map: every row asks for its own.
    func count(ofTag tag: String) -> Int? {
        // As an `NSDictionary`. The values of a Kotlin map arrive as `__NSCFNumber`, and taking them for the `KotlinInt`
        // its Swift type promises crashes.
        let counts = uiState.tagCounts as NSDictionary
        return (counts[tag] as? NSNumber)?.intValue
    }
    /// How many bookmarks there are in this folder; `-1` is the root.
    func count(inFolder folderId: Int32) -> Int? {
        let counts = uiState.folderCounts as NSDictionary
        // The key has to be made from an `Int32`: from an `Int` it would be a Kotlin `Long`, which is not in the map.
        return (counts[NSNumber(value: folderId)] as? NSNumber)?.intValue
    }
    /// Can I **manage** this folder (rename, move, delete, share)? Mine, and the ones shared with write access.
    func canManageFolder(_ folder: Folder) -> Bool {
        guard let owner = folder.userId, let me = uiState.currentUserId, !me.isEmpty, owner != me else { return true }
        return (uiState.writableSharedFolders as? Set<Int32>)?.contains(folder.id) ?? false
    }

    /// A folder anywhere in the tree.
    func folder(withId id: Int32) -> Folder? {
        func find(in list: [Folder]) -> Folder? {
            for folder in list {
                if folder.id == id { return folder }
                if let found = find(in: folder.children ?? []) { return found }
            }
            return nil
        }
        return find(in: folders)
    }

    /// The folders where something can be put, in the order of the tree. A folder that cannot be changed takes what is
    /// inside it with it, and so do the [excluded] ones: a folder cannot be moved into itself.
    func folderDestinations(excluding excluded: Set<Int32> = []) -> [FolderDestination] {
        var out: [FolderDestination] = []
        func visit(_ list: [Folder], _ level: Int) {
            for folder in list where !excluded.contains(folder.id) && canManageFolder(folder) {
                out.append(FolderDestination(id: folder.id, title: folder.title, level: level))
                visit(folder.children ?? [], level + 1)
            }
        }
        visit(folders, 0)
        return out
    }

    var snackbarMessage: String? { uiState.snackbarMessage?.localized }

    /// The active view honours the sort picker (Recent and Frequent have a fixed order; server views
    /// are drawn as they arrive).
    var activeFilterAdmitsSort: Bool { uiState.activeFilter.supportsSorting }

    /// The REAL order of the list, for the subtitle, not the picker's when it is not used.
    var effectiveOrderLabel: String? {
        switch uiState.activeFilter {
        case .recent: return String(localized: "by date added")
        case .frequentlyClicked: return String(localized: "by clicks")
        default: return activeFilterAdmitsSort ? String(localized: "by \(sortBy.displayName.lowercased())") : nil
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
        // This `default` is required (the enum comes from Kotlin via Obj-C) and it is also a trap: it turns
        // any missing filter into "All" silently, with the wrong title and no row marked. A filter added to
        // the Kotlin enum has to be added HERE too.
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
        case .all: return String(localized: "Bookmarks")
        case .noFolder: return String(localized: "No folder")
        case .recent: return String(localized: "Recent")
        case .frequentlyClicked: return String(localized: "Frequently Clicked")
        case .sharedWithYou: return String(localized: "Shared with You")
        case .archived: return String(localized: "Archived")
        case .duplicated: return String(localized: "Duplicated")
        case .brokenLinks: return String(localized: "Broken Links")
        case .untagged: return String(localized: "Untagged")
        case .trash: return String(localized: "Trash")
        }
    }

    /// Whether the active filter is the Trash bin (different actions: restore vs hard delete).
    var isTrashFilter: Bool { activeFilter == .trash }

    // MARK: - Init

    init() {
        viewModel = KoinHelper.shared.getBookmarksViewModel()
        let flow = KoinIOSHelperKt.koinHelper.observeBookmarksUiState()
        searchQuery = flow.currentValue()?.searchQuery ?? ""
        super.init(flow)
    }

    override func take(_ new: BookmarksUiState) {
        super.take(new)
        failure.take(new.error, isLoad: true, phase: phase)
        // Compared with what the ViewModel has NOW and not with this state, which is already late: taking back the
        // echo of what was typed would eat letters.
        if now.searchQuery != searchQuery { searchQuery = now.searchQuery }
    }

    func dismissError() {
        failure = FailureNotice()
        viewModel.clearError()
    }

    // MARK: - Bookmark Actions

    func refresh() async {
        viewModel.refreshBookmarks()
        // Wait for it to really finish. `refreshBookmarks()` raises `isRefreshing`, not `isLoading`, so
        // watching only `isLoading` there would be nothing to wait for and the indicator would go away on
        // release.
        await awaitLoadingFinished { [weak self] in
            guard let self else { return false }
            return self.uiState.isRefreshing || self.isLoading
        }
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

    /// - Parameter folderId: `-1` is the root ("No folder").
    func createBookmark(url: String, title: String, description: String, tags: [String], folderId: Int32) {
        viewModel.createBookmark(url: url, title: title, description: description, tags: tags, folderId: folderId)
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

    /// The bookmark of the detail. The ViewModel keeps it up to date, also when an edit takes it off the list.
    func selectBookmark(_ bookmark: Bookmark?) {
        viewModel.selectBookmark(bookmark: bookmark)
    }

    // MARK: - Folder Navigation

    func navigateToFolder(_ folder: Folder) {
        viewModel.navigateToFolder(folder: folder)
    }

    /// From the sidebar, which shows the whole tree: it is a jump and not a descent, so going back does not walk the
    /// folders visited before.
    func jumpToFolder(_ folder: Folder) {
        viewModel.jumpToFolder(folder: folder)
    }

    func navigateUp() {
        _ = viewModel.navigateUp()
    }

    func navigateToRoot() {
        viewModel.navigateToRoot()
    }

    // MARK: - Folder Management

    /// In the open folder, or in the root if there is none or it is read-only.
    func createFolder(title: String) {
        viewModel.createFolder(title: title)
    }

    func renameFolder(_ folder: Folder, newTitle: String) {
        viewModel.renameFolder(folder: folder, newTitle: newTitle)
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

    func moveFolder(_ folder: Folder, targetFolderId: Int32) {
        viewModel.moveFolder(folder: folder, targetFolderId: targetFolderId)
    }

    func moveBookmarkToFolder(_ bookmark: Bookmark, targetFolderId: Int32) {
        viewModel.moveBookmarkToFolder(bookmark: bookmark, targetFolderId: targetFolderId)
    }

    // MARK: - Tag Management

    func renameTag(oldTag: String, newTag: String) {
        viewModel.renameTag(oldTag: oldTag, newTag: newTag)
    }

    func deleteTag(_ tag: String) {
        viewModel.deleteTag(tag: tag)
    }

    // MARK: - Snackbar

    func clearSnackbar() {
        viewModel.clearSnackbar()
    }
}
