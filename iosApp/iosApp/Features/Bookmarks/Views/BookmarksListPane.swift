import SwiftUI
import ComposeApp

/// Shared bookmarks grid/list, for the iPhone list and the iPad detail pane. Columns adapt to the
/// available width (~2 on iPhone, ~3 on iPad).
struct BookmarksListPane: View {
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    @Binding var editingBookmark: Bookmark?
    @Binding var detailBookmark: Bookmark?
    /// Folder cards to show above the bookmarks: the folders of "Shared with You" and Trash, and the
    /// subfolders when browsing inside a folder. They live in `currentFolderChildren` (not
    /// `bookmarks`). Tapping one opens it.
    var folders: [Folder] = []
    /// Set when the user asks to permanently delete a trashed bookmark: drives the confirm alert,
    /// because the action is irreversible.
    @State private var bookmarkToPurge: Bookmark?
    /// The same for a trashed folder.
    @State private var folderToPurge: Folder?
    /// Bookmark being moved: opens the destination folder picker.
    /// Parity with Android, whose menu has "Move to folder".
    @State private var movingBookmark: Bookmark?

    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                // Subfolders in ONE group with their label, and the links below with theirs, so it is clear where the
                // folders end.
                if !folders.isEmpty {
                    MistGroupLabel(String(localized: "Folders"))
                    MistGroup {
                        ForEach(Array(folders.enumerated()), id: \.element.id) { index, folder in
                            BookmarksFolderCard(
                                folder: folder,
                                trashMode: viewModel.isTrashFilter,
                                onRestore: { viewModel.restoreTrashedFolder(folder) },
                                onDeletePermanently: { folderToPurge = folder },
                                onTap: {
                                    // Inside the trash a folder cannot be browsed: the tap restores it, as on Android.
                                    if viewModel.isTrashFilter {
                                        viewModel.restoreTrashedFolder(folder)
                                    } else {
                                        viewModel.navigateToFolder(folder)
                                    }
                                },
                                showsTopSeparator: index > 0
                            )
                        }
                    }
                    .padding(.bottom, 24)

                    if !viewModel.bookmarks.isEmpty {
                        MistGroupLabel(String(localized: "Links"))
                    }
                }

                bookmarksSection
            }
            .padding(.top, 12)
            .padding(.bottom, 40)
        }
        .refreshable {
            await viewModel.refresh()
        }
        .sheet(item: $movingBookmark) { bookmark in
            FolderPickerSheet(title: String(localized: "Move to folder"), destinations: viewModel.folderDestinations()) { targetFolderId in
                viewModel.moveBookmarkToFolder(bookmark, targetFolderId: targetFolderId)
            }
        }
        .alert("Delete permanently?", isPresented: Binding(
            get: { bookmarkToPurge != nil },
            set: { if !$0 { bookmarkToPurge = nil } }
        ), presenting: bookmarkToPurge) { bm in
            Button("Delete", role: .destructive) {
                viewModel.permanentlyDeleteBookmark(bm)
                bookmarkToPurge = nil
            }
            Button("Cancel", role: .cancel) { bookmarkToPurge = nil }
        } message: { bm in
            Text("\"\(bm.title.isEmpty ? bm.url : bm.title)\" will be permanently deleted. This action cannot be undone.")
        }
        .alert("Delete permanently?", isPresented: Binding(
            get: { folderToPurge != nil },
            set: { if !$0 { folderToPurge = nil } }
        ), presenting: folderToPurge) { folder in
            Button("Delete", role: .destructive) {
                viewModel.permanentlyDeleteFolder(folder)
                folderToPurge = nil
            }
            Button("Cancel", role: .cancel) { folderToPurge = nil }
        } message: { folder in
            Text("\"\(folder.title)\" will be permanently deleted. This action cannot be undone.")
        }
    }

    @ViewBuilder
    private var bookmarksSection: some View {
        if viewModel.isGridView {
            // Adaptive columns: ~2 on a narrow iPhone, ~3 on the wider iPad pane.
            LazyVGrid(
                columns: [GridItem(.adaptive(minimum: 160), spacing: MistScheme.tileGap)],
                spacing: MistScheme.tileGap
            ) {
                ForEach(viewModel.bookmarks, id: \.id) { bookmark in
                    BookmarkGridCard(
                        bookmark: bookmark,
                        onEdit: { editingBookmark = bookmark },
                        onDelete: { handleDelete(bookmark) },
                        onShowDetail: { detailBookmark = bookmark },
                        onOpenInBrowser: { openInBrowser(bookmark) },
                        onMoveToFolder: { movingBookmark = bookmark },
                        trashMode: viewModel.isTrashFilter,
                        onRestore: { viewModel.restoreBookmark(bookmark) }
                    )
                }
            }
            .padding(.horizontal, MistScheme.pad)
        } else {
            // ONE glass group with all the rows inside, separated by hairlines, not one card per bookmark: a long list
            // does not break into pieces.
            MistGroup {
                LazyVStack(spacing: 0) {
                    ForEach(Array(viewModel.bookmarks.enumerated()), id: \.element.id) { index, bookmark in
                        BookmarkListRow(
                            bookmark: bookmark,
                            onEdit: { editingBookmark = bookmark },
                            onDelete: { handleDelete(bookmark) },
                            onShowDetail: { detailBookmark = bookmark },
                            onOpenInBrowser: { openInBrowser(bookmark) },
                            onMoveToFolder: { movingBookmark = bookmark },
                            trashMode: viewModel.isTrashFilter,
                            onRestore: { viewModel.restoreBookmark(bookmark) },
                            showsTopSeparator: index > 0,
                            isPending: viewModel.isPending(bookmark)
                        )
                    }
                }
            }
        }
    }

    /// Opens the URL outside the app. Only `http`/`https`: the URL may come from a bookmark shared by someone
    /// else, so the same allowlist as in Deck applies.
    private func openInBrowser(_ bookmark: Bookmark) {
        guard let url = URL(string: bookmark.url),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return }
        openURL(url)
    }

    private func handleDelete(_ bookmark: Bookmark) {
        if viewModel.isTrashFilter {
            // Permanent → confirm first (irreversible).
            bookmarkToPurge = bookmark
        } else {
            viewModel.deleteBookmark(bookmarkId: bookmark.id)
        }
    }
}

// MARK: - Folder card (content pane)

/// A tappable folder row shown in the content pane above the bookmarks, inside a glass group.
/// It is not the sidebar folder row, which carries rename/delete menus. In `trashMode` the ⋯ and
/// a long press offer Restore / Delete permanently, like the trashed-bookmark rows.
struct BookmarksFolderCard: View {
    @Environment(\.appAccent) private var accent
    let folder: Folder
    var trashMode: Bool = false
    var onRestore: () -> Void = {}
    var onDeletePermanently: () -> Void = {}
    let onTap: () -> Void

    /// Separates it from the row above inside the glass group.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        return Button(action: onTap) {
            HStack(spacing: 13) {
                // Filled glyph in the accent color, no box behind it.
                Image(systemName: "folder.fill")
                    .font(.system(size: 24))
                    .foregroundStyle(accent)
                    .frame(width: 28)
                Text(folder.title)
                    .font(.system(size: 17))
                    .foregroundStyle(s.label)
                    .lineLimit(1)
                    .truncationMode(.tail)
                Spacer(minLength: 8)
                if trashMode {
                    // In the trash the ⋯ takes the chevron's place, like in News.
                    MistMoreMenu { trashActions }
                } else {
                    MistDisclosure()
                }
            }
            .padding(.leading, 18)
            .padding(.trailing, trashMode ? 10 : 14)
            .padding(.vertical, 12)
            .frame(minHeight: 54)
            .contentShape(Rectangle())
            .overlay(alignment: .top) {
                if showsTopSeparator {
                    Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 59)
                }
            }
        }
        .buttonStyle(.plain)
        .contextMenu {
            if trashMode {
                trashActions
            }
        }
    }

    /// Shared trash actions — visible ⋮ menu + long-press.
    @ViewBuilder
    private var trashActions: some View {
        Button(action: onRestore) {
            SwiftUI.Label("Restore", systemImage: "arrow.uturn.backward")
        }
        Button(role: .destructive, action: onDeletePermanently) {
            SwiftUI.Label("Delete permanently", systemImage: "trash.slash")
        }
    }
}
