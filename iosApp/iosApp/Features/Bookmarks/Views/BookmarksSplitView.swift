import SwiftUI
import ComposeApp

/// iPad split view for Bookmarks using NavigationSplitView.
/// Sidebar: Quick Access filters + Folders + Tags
/// Detail: Bookmark list/grid with search, sort, tag chips
/// Pure coordinator — every visual building block lives in BookmarkRowViews /
/// BookmarksSidebarRows / BookmarksSharedComponents / BookmarksSheets.
struct BookmarksSplitView: View {
    var onDismiss: (() -> Void)?

    @StateObject private var viewModel = BookmarksViewModelWrapper()

    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var showCreateSheet = false
    /// When set, the create sheet hides its folder picker and saves into this folder.
    @State private var lockedCreateFolder: Folder?
    /// When true, the create sheet locks to root — from the "No folder" list's "+".
    @State private var lockCreateToRoot = false
    @State private var editingBookmark: Bookmark?
    @State private var detailBookmark: Bookmark?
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
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebarContent
        } detail: {
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        // A single background for all panes: with one per pane there is a cut at the divider.
        .mistSharedCanvas(tint: nil)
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

    // MARK: - Sidebar

    private var sidebarContent: some View {
        BookmarksSidebarContent(
            viewModel: viewModel,
            tagSearchQuery: $tagSearchQuery,
            // An open bookmark goes back to the list, or the tap would seem to do nothing.
            onNavigate: { detailBookmark = nil },
            onRenameFolder: { folderToRename = $0 },
            onFolderDetails: { folderDetails = $0 },
            onMoveFolder: { folderToMove = $0 },
            onShareFolder: { folder in
                viewModel.showShareFolder(folder)
                folderToShare = folder
            },
            onBulkMoveFolders: { showBulkMoveSheet = true },
            usesTintedSidebarBackground: true
        )
        .toolbar { sidebarToolbarContent }
    }

    @ToolbarContentBuilder
    private var sidebarToolbarContent: some ToolbarContent {
        // The same indicator as Notes and News: there are changes not yet uploaded; tapping syncs.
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
        if let onDismiss = onDismiss {
            ToolbarItem(placement: .topBarLeading) {
                Button {
                    onDismiss()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 17, weight: .semibold))
                }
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

    // MARK: - Detail

    private var detailContent: some View {
        NavigationStack {
            BookmarksBookmarkListContent(
                viewModel: viewModel,
                editingBookmark: $editingBookmark,
                detailBookmark: $detailBookmark,
                onEmptyTrash: { showEmptyTrashConfirm = true },
                onAddGeneral: { lockedCreateFolder = nil; lockCreateToRoot = false; showCreateSheet = true },
                onAddInFolder: { folder in lockedCreateFolder = folder; lockCreateToRoot = false; showCreateSheet = true },
                onAddInRoot: { lockedCreateFolder = nil; lockCreateToRoot = true; showCreateSheet = true },
                // The "+" is provided by the sidebar, which is visible at the same time as this pane.
                showsAddButton: false,
                usesLargeTitle: false
            )
            .navigationDestination(item: $detailBookmark) { bookmark in
                BookmarkDetailView(bookmark: bookmark, viewModel: viewModel)
            }
        }
        .id(viewModel.selectedFolder?.id ?? Int32(0))
    }
}
