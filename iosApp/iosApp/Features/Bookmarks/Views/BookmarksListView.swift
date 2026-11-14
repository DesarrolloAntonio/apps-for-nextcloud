import SwiftUI
import ComposeApp

/// iPhone (compact width) Bookmarks layout.
///
/// A plain pushable view — the NavigationStack comes from HomeView, exactly like
/// `NewsFeedsView` / `BoardListView`. The sidebar List is the root; selecting a
/// filter/folder/tag pushes the bookmark list, and tapping a bookmark pushes its
/// detail. No NavigationSplitView/NavigationStack of its own, so Bookmarks now slides
/// in from the right like Deck/News/Notes instead of covering the screen.
struct BookmarksListView: View {
    @StateObject private var viewModel = BookmarksViewModelWrapper()

    /// Drives the sidebar → bookmark-list push. Sidebar rows are Buttons, so flipping
    /// this is what actually navigates; the system Back resets it.
    @State private var showList = false
    @State private var editingBookmark: Bookmark?
    @State private var detailBookmark: Bookmark?
    @State private var showCreateSheet = false
    /// When set, the create sheet hides its folder picker and saves into this folder (item 3).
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
        // IOS-4: los VM compartidos solo reportan las escrituras por `snackbarMessage` y ninguna
        // vista lo leía. Ver `AppSnackbar`.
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
        // System Back pops the list view but never tells the ViewModel — `selectedFolder`
        // stayed set, silently scoping the next search/refresh/move to the old folder
        // (bug found 2026-07-16: post-move sidebar didn't refresh; search returned nothing).
        .onChange(of: showList) { _, isShowing in
            if !isShowing && viewModel.selectedFolder != nil {
                viewModel.navigateToRoot()
            }
        }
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
        }
        .sheet(isPresented: $showCreateSheet) {
            CreateBookmarkSheet(
                // Only own folders are valid create destinations (foreign ones are read-only).
                // Se puede mover a una carpeta compartida CON escritura, no sólo a las propias.
                folders: viewModel.folders.filter { viewModel.canManageFolder($0) },
                initialFolderId: viewModel.selectedFolder?.id,
                lockedFolder: lockedCreateFolder,
                lockToRoot: lockCreateToRoot
            ) { url, title, description, tags, folderId in
                viewModel.createBookmark(
                    url: url,
                    title: title,
                    description: description,
                    tags: tags,
                    folderIdOverride: folderId ?? -1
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
            FolderNameSheet(title: "New Folder", initialName: "") { name in
                viewModel.createFolder(title: name)
            }
        }
        .sheet(item: $folderToRename) { folder in
            FolderNameSheet(title: "Rename Folder", initialName: folder.title) { name in
                viewModel.renameFolder(folder, newTitle: name)
            }
        }
        .sheet(item: $folderDetails) { folder in
            FolderDetailsSheet(folder: folder, count: viewModel.folderCounts[folder.id])
        }
        .sheet(item: $folderToMove) { folder in
            MoveFolderSheet(folder: folder, allFolders: viewModel.folders,
                            currentUserId: viewModel.currentUserId) { targetId in
                viewModel.moveFolder(folder, targetFolderId: targetId)
            }
        }
        .sheet(item: $folderToShare, onDismiss: { viewModel.dismissShareFolder() }) { folder in
            ShareFolderSheet(viewModel: viewModel, folder: folder) {
                folderToShare = nil
            }
        }
        .sheet(isPresented: $showBulkMoveSheet) {
            BulkMoveFolderSheet(
                allFolders: viewModel.folders,
                excludedIds: viewModel.selectedFolderIds,
                currentUserId: viewModel.currentUserId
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
        .errorAlert(error: $viewModel.error)
    }

    @ToolbarContentBuilder
    private var sidebarToolbarContent: some ToolbarContent {
        // F37: el mismo indicador que Notes y News — hay cambios sin subir; tocar sincroniza.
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
