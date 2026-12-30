import SwiftUI
import ComposeApp

/// iPhone (compact width) Bookmarks layout.
///
/// A plain pushable view — the NavigationStack comes from HomeView, exactly like
/// `NewsFeedsView` / `BoardListView`. The sidebar List is the root; selecting a
/// filter/folder/tag pushes the bookmark list, and tapping a bookmark pushes its
/// detail. It has no NavigationSplitView/NavigationStack of its own, so it slides in
/// from the right like Deck, News and Notes.
struct BookmarksListView: View {
    @StateObject private var viewModel = BookmarksViewModelWrapper()

    /// Drives the sidebar → bookmark-list push. Sidebar rows are Buttons, so flipping
    /// this is what actually navigates; the system Back resets it.
    @State private var showList = false
    @State private var editingBookmark: Bookmark?
    @State private var detailBookmark: Bookmark?
    @State private var showCreateSheet = false
    /// When set, the create sheet hides its folder picker and saves into this folder.
    @State private var lockedCreateFolder: Folder?
    /// When true, the create sheet locks to root — from the "No folder" list's "+".
    @State private var lockCreateToRoot = false
    @State private var showCreateFolderSheet = false
    @State private var folderToRename: Folder?
    @State private var folderDetails: Folder?
    @State private var folderToMove: Folder?
    @State private var folderToShare: Folder?
    @State private var showBulkMoveSheet = false
    @State private var tagSearchQuery = ""
    @State private var showEmptyTrashConfirm = false

    var body: some View {
        // The shared ViewModel only reports how writes went through `snackbarMessage`. See
        // `AppSnackbar`.
        snackbarContent
            .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
    }

    @ViewBuilder
    private var snackbarContent: some View {
        BookmarksSidebarContent(
            viewModel: viewModel,
            tagSearchQuery: $tagSearchQuery,
            onNavigate: { showList = true },
            onRenameFolder: { folderToRename = $0 },
            onFolderDetails: { folderDetails = $0 },
            onMoveFolder: { folderToMove = $0 },
            onShareFolder: { folder in
                viewModel.showShareFolder(folder)
                folderToShare = folder
            },
            onBulkMoveFolders: { showBulkMoveSheet = true }
        )
        .toolbar { sidebarToolbarContent }
        .navigationDestination(isPresented: $showList) {
            BookmarksBookmarkListContent(
                viewModel: viewModel,
                editingBookmark: $editingBookmark,
                detailBookmark: $detailBookmark,
                onEmptyTrash: { showEmptyTrashConfirm = true },
                onAddGeneral: { lockedCreateFolder = nil; lockCreateToRoot = false; showCreateSheet = true },
                onAddInFolder: { folder in lockedCreateFolder = folder; lockCreateToRoot = false; showCreateSheet = true },
                onAddInRoot: { lockedCreateFolder = nil; lockCreateToRoot = true; showCreateSheet = true }
            )
            .navigationDestination(item: $detailBookmark) { bookmark in
                BookmarkDetailView(bookmark: bookmark, viewModel: viewModel)
            }
            // The system Back pops the list view but does not tell the ViewModel: the folder, the filter or the
            // tag would stay set and silently scope the next search or refresh to a view that is not on screen.
            // Once it has gone, so its content does not change while it slides away; an open bookmark covers it too.
            .onDisappear {
                if !showList { viewModel.navigateToRoot() }
            }
        }
        .sheet(isPresented: $showCreateSheet) {
            CreateBookmarkSheet(
                folders: viewModel.folderDestinations(),
                initialFolderId: viewModel.selectedFolder?.id,
                lockedFolder: lockedCreateFolder,
                lockToRoot: lockCreateToRoot
            ) { url, title, description, tags, folderId in
                viewModel.createBookmark(
                    url: url,
                    title: title,
                    description: description,
                    tags: tags,
                    folderId: folderId ?? -1
                )
            }
        }
        .sheet(item: $editingBookmark) { bookmark in
            EditBookmarkSheet(bookmark: bookmark) { title, description, tags, url in
                viewModel.updateBookmark(
                    bookmark: bookmark,
                    title: title,
                    description: description,
                    tags: tags,
                    url: url
                )
            }
        }
        .sheet(isPresented: $showCreateFolderSheet) {
            NameSheet(title: String(localized: "New Folder"), placeholder: String(localized: "Folder name")) { name in
                viewModel.createFolder(title: name)
            }
        }
        .sheet(item: $folderToRename) { folder in
            NameSheet(
                title: String(localized: "Rename Folder"), placeholder: String(localized: "Folder name"),
                initialName: folder.title
            ) { name in
                viewModel.renameFolder(folder, newTitle: name)
            }
        }
        .sheet(item: $folderDetails) { folder in
            FolderDetailsSheet(folder: folder, count: viewModel.count(inFolder: folder.id))
        }
        .sheet(item: $folderToMove) { folder in
            FolderPickerSheet(
                title: String(localized: "Move \"\(folder.title)\""),
                destinations: viewModel.folderDestinations(excluding: [folder.id])
            ) { targetId in
                viewModel.moveFolder(folder, targetFolderId: targetId)
            }
        }
        .sheet(item: $folderToShare, onDismiss: { viewModel.dismissShareFolder() }) { folder in
            ShareFolderSheet(viewModel: viewModel, folder: folder) {
                folderToShare = nil
            }
        }
        .sheet(isPresented: $showBulkMoveSheet) {
            FolderPickerSheet(
                title: String(localized: "Move selected folders"),
                destinations: viewModel.folderDestinations(excluding: viewModel.selectedFolderIds)
            ) { targetId in
                viewModel.moveSelectedFolders(targetFolderId: targetId)
            }
        }
        .alert("Empty trash?", isPresented: $showEmptyTrashConfirm) {
            Button("Cancel", role: .cancel) { }
            Button("Empty", role: .destructive) {
                viewModel.emptyTrash()
            }
        } message: {
            Text("This permanently deletes every bookmark and folder in trash. This action cannot be undone.")
        }
        .errorAlert(viewModel.error) { viewModel.dismissError() }
    }

    @ToolbarContentBuilder
    private var sidebarToolbarContent: some ToolbarContent {
        // The same indicator as Notes and News: there are changes not uploaded; tapping syncs.
        ToolbarItem(placement: .topBarTrailing) {
            if viewModel.pendingSyncCount > 0 {
                Button {
                    Task { await viewModel.refresh() }
                } label: {
                    Image(systemName: "arrow.triangle.2.circlepath")
                        .symbolEffect(.bounce, value: viewModel.pendingSyncCount)
                }
                .accessibilityLabel("Sync pending changes, \(viewModel.pendingSyncCount)")
            }
        }
        ToolbarItemGroup(placement: .topBarTrailing) {
            Menu {
                Button {
                    lockedCreateFolder = nil
                    lockCreateToRoot = false
                    showCreateSheet = true
                } label: {
                    SwiftUI.Label("New bookmark", systemImage: "bookmark")
                }
                Button {
                    showCreateFolderSheet = true
                } label: {
                    SwiftUI.Label("New folder", systemImage: "folder.badge.plus")
                }
            } label: {
                Image(systemName: "plus")
            }
            .accessibilityIdentifier("bm_fab_add")
            .accessibilityLabel("Add")
        }
    }
}
