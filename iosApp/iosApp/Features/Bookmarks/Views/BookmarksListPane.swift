import SwiftUI
import ComposeApp

/// Shared bookmarks grid/list, used by both the iPhone `BookmarksListView` and
/// the iPad `BookmarksSplitView` detail column. Only the column count differs
/// (2 on iPhone, 3 on the wider iPad pane). This is the part that used to be
/// duplicated in both files.
struct BookmarksListPane: View {
    @ObservedObject var viewModel: BookmarksViewModelWrapper
    var gridColumns: Int = 2
    @Binding var editingBookmark: Bookmark?
    @Binding var detailBookmark: Bookmark?

    var body: some View {
        ScrollView {
            if viewModel.isGridView {
                LazyVGrid(
                    columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: gridColumns),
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
