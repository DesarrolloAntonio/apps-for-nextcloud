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
    /// Marcador que se está moviendo — abre el selector de carpeta destino.
    /// Paridad con Android, cuyo menú sí tenía «Move to folder» (2026-08-13).
    @State private var movingBookmark: Bookmark?

    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                // `02c — Bookmarks · folder` del lienzo: las subcarpetas en UN grupo con su
                // etiqueta, y los enlaces debajo con la suya. Antes eran tarjetas sueltas, cada
                // una con su material, y no se distinguía dónde acababan las carpetas.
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
            // El hueco para el botón flotante va DENTRO del scroll, no fuera.
            //
            // Estaba como `.padding(.bottom, 80)` sobre el propio `ScrollView`: eso no reserva
            // espacio al final del contenido, **encoge el scroll** 80 pt y deja una banda muerta
            // debajo. El último elemento se cortaba a media altura contra ese borde y no había
            // forma de acabar de verlo. Con las filas planas apenas se notaba; con tarjetas se ve
            // una cortada por la mitad.
            .padding(.bottom, 92)
        }
        .refreshable {
            await viewModel.refresh()
        }
        .sheet(item: $movingBookmark) { bookmark in
            // Se reutiliza la hoja de mover carpetas: ya aplana el árbol, ofrece la raíz y
            // descarta las carpetas ajenas. Sólo cambia el título.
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
            // UN grupo de cristal con todas las filas dentro, separadas por hairlines — no una
            // tarjeta por marcador. Es lo que pide el lienzo y además deja de romper la lista en
            // trocitos cuando hay muchos.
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

    /// Abre la URL fuera de la app. Sólo `http`/`https`: la URL puede venir de un marcador
    /// compartido por otra persona, así que se aplica la misma allowlist que en Deck (O5-P0-3).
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

    /// La separa de la fila de arriba dentro del grupo de cristal.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        return Button(action: onTap) {
            HStack(spacing: 13) {
                // La carpeta del lienzo: glifo relleno en el acento, sin caja detrás.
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
                    // En la papelera el ⋯ ocupa el sitio del chevron, igual que en News.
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
