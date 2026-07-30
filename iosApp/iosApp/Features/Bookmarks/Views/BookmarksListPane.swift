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
    /// alert (irreversible action was firing with no prompt, reported 2026-07-17).
    @State private var bookmarkToPurge: Bookmark?

    /// Experimento de diseño — ver `BookmarkRowStyle`. El contenedor cambia con la fila: `news` va
    /// pegada y con separador, los otros dos necesitan aire entre elementos.
    @AppStorage("bookmarkRowStyle") private var rowStyleRaw: String = BookmarkRowStyle.news.rawValue
    private var rowStyle: BookmarkRowStyle { BookmarkRowStyle(rawValue: rowStyleRaw) ?? .news }

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if !folders.isEmpty {
                    LazyVStack(spacing: 8) {
                        ForEach(folders, id: \.id) { folder in
                            BookmarksFolderCard(
                                folder: folder,
                                trashMode: viewModel.isTrashFilter,
                                onRestore: { viewModel.restoreTrashedFolder(folder) },
                                onDeletePermanently: { viewModel.permanentlyDeleteFolder(folder) },
                                onTap: { viewModel.navigateToFolder(folder) }
                            )
                        }
                    }
                    .padding(.horizontal, 16)
                }

                bookmarksSection
            }
            .padding(.vertical, 12)
        }
        .padding(.bottom, 80)
        .refreshable {
            await viewModel.refresh()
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
                columns: [GridItem(.adaptive(minimum: 160), spacing: 12)],
                spacing: 12
            ) {
                ForEach(viewModel.bookmarks, id: \.id) { bookmark in
                    BookmarkGridCard(
                        bookmark: bookmark,
                        onTap: { viewModel.clickBookmark(bookmark) },
                        onEdit: { editingBookmark = bookmark },
                        onDelete: { handleDelete(bookmark) },
                        onShowDetail: { detailBookmark = bookmark },
                        trashMode: viewModel.isTrashFilter,
                        onRestore: { viewModel.restoreBookmark(bookmark) }
                    )
                }
            }
            .padding(.horizontal, 16)
        } else {
            // `news`: filas seguidas con una línea entre medias, como los artículos de News. Los
            // otros dos diseños separan con espacio y no llevan línea.
            LazyVStack(spacing: rowStyle == .news ? 0 : (rowStyle == .elevated ? 12 : 8)) {
                ForEach(Array(viewModel.bookmarks.enumerated()), id: \.element.id) { index, bookmark in
                    BookmarkListRow(
                        bookmark: bookmark,
                        onTap: { viewModel.clickBookmark(bookmark) },
                        onEdit: { editingBookmark = bookmark },
                        onDelete: { handleDelete(bookmark) },
                        onShowDetail: { detailBookmark = bookmark },
                        trashMode: viewModel.isTrashFilter,
                        onRestore: { viewModel.restoreBookmark(bookmark) }
                    )

                    if rowStyle == .news, index < viewModel.bookmarks.count - 1 {
                        Divider()
                    }
                }
            }
            .padding(.horizontal, 16)
        }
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
    let folder: Folder
    var trashMode: Bool = false
    var onRestore: () -> Void = {}
    var onDeletePermanently: () -> Void = {}
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 12) {
                Image(systemName: "folder.fill")
                    .font(.title3)
                    .foregroundStyle(Color.nextcloudBlue)
                    .frame(width: 44, height: 44)
                    .background(Color.nextcloudBlue.opacity(0.1))
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                Text(folder.title)
                    .font(.body)
                    .foregroundStyle(.primary)
                Spacer()
                if trashMode {
                    // Visible actions menu (long-press is not discoverable).
                    Menu {
                        trashActions
                    } label: {
                        Image(systemName: "ellipsis")
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(.secondary)
                            .frame(width: 24, height: 24)
                    }
                    .buttonStyle(.borderless)
                }
                Image(systemName: "chevron.right")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .padding(12)
            // Material, no un color fijo: sobre el degradado teñido la tarjeta tiene que levantar
            // igual en claro que en oscuro.
            .background(.regularMaterial)
            .clipShape(RoundedRectangle(cornerRadius: 12))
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
