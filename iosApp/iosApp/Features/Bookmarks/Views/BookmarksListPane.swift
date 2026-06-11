import SwiftUI
import ComposeApp

/// Shared bookmarks grid/list used by `BookmarksSplitView` (sidebar collapses on
/// iPhone). Columns adapt to the available width (~2 on iPhone, ~3 on iPad).
struct BookmarksListPane: View {
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    @Binding var editingBookmark: Bookmark?
    @Binding var detailBookmark: Bookmark?

    var body: some View {
        ScrollView {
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
                .padding(.vertical, 12)
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(viewModel.bookmarks, id: \.id) { bookmark in
                        BookmarkListRow(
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
                .padding(.vertical, 12)
            }
        }
        .padding(.bottom, 80)
        .refreshable {
            await viewModel.refresh()
        }
    }

    private func handleDelete(_ bookmark: Bookmark) {
        if viewModel.isTrashFilter {
            viewModel.permanentlyDeleteBookmark(bookmark)
        } else {
            viewModel.deleteBookmark(bookmarkId: bookmark.id)
        }
    }
}
