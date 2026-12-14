import SwiftUI
import ComposeApp

/// Shared bookmarks grid/list used by `BookmarksSplitView` (sidebar collapses on
/// iPhone). Columns adapt to the available width (~2 on iPhone, ~3 on iPad).
struct BookmarksListPane: View {
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    @Binding var editingBookmark: Bookmark?
    @Binding var detailBookmark: Bookmark?
    /// Folder cards to show above the bookmarks. Used by the "Shared with You" and Trash
    /// views, whose folders live in `currentFolderChildren` (not `bookmarks`). Tapping one
    /// opens it. Empty for every other view.
    var folders: [Folder] = []
    /// Set when the user asks to permanently delete a trashed bookmark — drives the confirm
    /// alert (an irreversible action used to fire with no prompt).
    @State private var bookmarkToPurge: Bookmark?
    /// Bookmark being moved: opens the destination folder picker.
    /// Parity with Android, whose menu has "Move to folder".
    @State private var movingBookmark: Bookmark?

    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                // Subfolders in ONE group with their label, and the links below with theirs. They used to be loose
                // cards, each with its own material, and it was not clear where the folders ended.
                if !folders.isEmpty {
                    MistGroupLabel("Folders")
                    MistGroup {
                        ForEach(Array(folders.enumerated()), id: \.element.id) { index, folder in
                            BookmarksFolderCard(
                                folder: folder,
                                trashMode: viewModel.isTrashFilter,
                                onRestore: { viewModel.restoreTrashedFolder(folder) },
                                onDeletePermanently: { viewModel.permanentlyDeleteFolder(folder) },
                                onTap: { viewModel.navigateToFolder(folder) },
                                showsTopSeparator: index > 0
                            )
                        }
                    }
                    .padding(.bottom, 24)

                    if !viewModel.bookmarks.isEmpty {
                        MistGroupLabel("Links")
                    }
                }

                bookmarksSection
            }
            .padding(.top, 12)
            // The space for the floating button goes INSIDE the scroll, not outside.
            //
            // It used to be `.padding(.bottom, 80)` on the `ScrollView` itself: that does not reserve space at the end
            // of the content, it **shrinks the scroll** by 80 pt and leaves a dead band below. The last element was cut
            // at half height against that edge and there was no way to see it fully. With flat rows it was barely
            // noticeable; with cards one shows up cut in half.
            .padding(.bottom, 92)
        }
        .refreshable {
            await viewModel.refresh()
        }
        .sheet(item: $movingBookmark) { bookmark in
            // The move-folder sheet is reused: it already flattens the tree, offers the root and discards folders
            // that are not the user's. Only the title changes.
            BulkMoveFolderSheet(
                allFolders: viewModel.folders,
                excludedIds: [],
                currentUserId: viewModel.currentUserId,
                title: "Move to folder"
            ) { targetFolderId in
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
                        onTap: { viewModel.clickBookmark(bookmark) },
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
            // ONE glass group with all the rows inside, separated by hairlines, not one card per bookmark. It is what
            // the design asks for and it also stops breaking the list into pieces when there are many.
            MistGroup {
                LazyVStack(spacing: 0) {
                    ForEach(Array(viewModel.bookmarks.enumerated()), id: \.element.id) { index, bookmark in
                        BookmarkListRow(
                            bookmark: bookmark,
                            onTap: { viewModel.clickBookmark(bookmark) },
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

/// A tappable folder card shown in the content pane above the bookmarks — used by the
/// "Shared with You" and Trash views. Styled like a bookmark row (white rounded card),
/// not the sidebar folder row (which is List-styled and carries rename/delete menus).
/// In `trashMode` a long-press offers Restore / Delete permanently (parity with the
/// trashed-bookmark rows and the Android folder kebab).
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
                // The design's folder: filled glyph in the accent color, no box behind it.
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
