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
    /// Drives sidebar → list navigation when the split collapses on iPhone.
    /// Sidebar rows are Buttons (not List selection), so flipping this to
    /// .detail is what actually pushes the list; the system Back sets it
    /// back to .sidebar. Ignored on iPad (regular width).
    @State private var preferredCompactColumn: NavigationSplitViewColumn = .sidebar
    @State private var showCreateSheet = false
    /// When set, the create sheet hides its folder picker and saves into this folder (item 3).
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
        // IOS-4: los VM compartidos solo reportan las escrituras por `snackbarMessage` y ninguna
        // vista lo leía. Ver `AppSnackbar`.
        snackbarContent
            .appSnackbar(message: viewModel.snackbarMessage) { viewModel.clearSnackbar() }
    }

    @ViewBuilder
    private var snackbarContent: some View {
        NavigationSplitView(columnVisibility: $columnVisibility, preferredCompactColumn: $preferredCompactColumn) {
            sidebarContent
        } detail: {
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        // Un solo fondo para todos los paneles: con uno por panel se veía un corte en el separador.
        .mistSharedCanvas(tint: nil)
        // Compact-width back-to-sidebar never told the ViewModel — `selectedFolder` stayed
        // set, silently scoping search/refresh/move to the old folder (bug 2026-07-16).
        // On regular width the detail stays visible, so the selection is legitimately kept.
        .onChange(of: preferredCompactColumn) { _, column in
            if column == .sidebar && viewModel.selectedFolder != nil {
                viewModel.navigateToRoot()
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

    /// Show the bookmarks list when a sidebar option is tapped on iPhone.
    private func showListPane() {
        preferredCompactColumn = .detail
    }

    // MARK: - Sidebar

    private var sidebarContent: some View {
        BookmarksSidebarContent(
            viewModel: viewModel,
            tagSearchQuery: $tagSearchQuery,
            onNavigate: { showListPane() },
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
                // El "+" lo pone la barra lateral, que se ve a la vez que este panel.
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
