import SwiftUI
import ComposeApp

/// iPhone-sized Bookmarks list view: header (search + view toggle), stats, tag chips, content, FAB.
/// Pure coordinator — all building blocks live in BookmarkRowViews / BookmarksSharedComponents /
/// BookmarksSheets. Sidebar variant for iPad lives in BookmarksSplitView.
struct BookmarksListView: View {
    @StateObject private var viewModel = BookmarksViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var editingBookmark: Bookmark?
    @State private var detailBookmark: Bookmark?
    @State private var showSettings = false

    var body: some View {
        ZStack {
            AppBackgroundGradient()

            VStack(spacing: 0) {
                if !viewModel.bookmarks.isEmpty {
                    BookmarksStatsCard(
                        bookmarksCount: viewModel.bookmarks.count,
                        foldersCount: viewModel.folders.count,
                        tagsCount: viewModel.tags.count
                    )
                    .padding(.horizontal, 16)
                    .padding(.top, 12)
                }

                if !viewModel.tags.isEmpty {
                    BookmarksTagsScrollView(
                        tags: viewModel.tags,
                        selectedTags: viewModel.selectedTags,
                        onToggle: { viewModel.toggleTag($0) }
                    )
                    .padding(.top, 12)
                }

                if viewModel.isLoading && viewModel.bookmarks.isEmpty {
                    Spacer()
                    AppLoadingView(message: AppStrings.loadingBookmarks)
                    Spacer()
                } else if viewModel.bookmarks.isEmpty {
                    Spacer()
                    AppEmptyStateView.noBookmarks { showCreateSheet = true }
                    Spacer()
                } else {
                    bookmarksContent
                }
            }

        }
        .navigationTitle("Bookmarks")
        .navigationBarTitleDisplayMode(.large)
        .toolbar { toolbarContent }
        .searchable(text: $viewModel.searchQuery, prompt: "Search bookmarks")
        .onChange(of: viewModel.searchQuery) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .sheet(isPresented: $showCreateSheet) {
            CreateBookmarkSheet { url, title, description, tags in
                viewModel.createBookmark(url: url, title: title, description: description, tags: tags)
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
        .sheet(isPresented: $showSettings) {
            BookmarksSettingsSheet(viewModel: viewModel)
        }
        .navigationDestination(item: $detailBookmark) { bookmark in
            BookmarkDetailView(bookmark: bookmark, viewModel: viewModel)
        }
        .refreshable {
            await viewModel.refresh()
        }
        .errorAlert(error: $viewModel.error)
    }

    // MARK: - Content

    private var bookmarksContent: some View {
        ScrollView {
            if viewModel.isGridView {
                LazyVGrid(columns: [
                    GridItem(.flexible(), spacing: 12),
                    GridItem(.flexible(), spacing: 12)
                ], spacing: 12) {
                    ForEach(viewModel.bookmarks, id: \.id) { bookmark in
                        BookmarkGridCard(
                            bookmark: bookmark,
                            onTap: { viewModel.clickBookmark(bookmark) },
                            onEdit: { editingBookmark = bookmark },
                            onDelete: {
                                if viewModel.isTrashFilter {
                                    viewModel.permanentlyDeleteBookmark(bookmark)
                                } else {
                                    viewModel.deleteBookmark(bookmarkId: bookmark.id)
                                }
                            },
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
                            onDelete: {
                                if viewModel.isTrashFilter {
                                    viewModel.permanentlyDeleteBookmark(bookmark)
                                } else {
                                    viewModel.deleteBookmark(bookmarkId: bookmark.id)
                                }
                            },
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
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            Button {
                showCreateSheet = true
            } label: {
                Image(systemName: "plus")
            }
            .accessibilityLabel("New bookmark")

            Button {
                viewModel.toggleViewMode()
            } label: {
                Image(systemName: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
            }
            .accessibilityLabel(viewModel.isGridView ? "List view" : "Grid view")

            Menu {
                Menu {
                    ForEach(BookmarkSortOption.allCases, id: \.self) { option in
                        Button {
                            viewModel.changeSortBy(option)
                        } label: {
                            HStack {
                                Text(option.displayName)
                                if viewModel.sortBy == option {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    SwiftUI.Label("Sort By", systemImage: "arrow.up.arrow.down")
                }

                Menu {
                    ForEach(BookmarkFilterOption.allCases, id: \.self) { filter in
                        Button {
                            viewModel.selectFilter(filter)
                        } label: {
                            HStack {
                                Text(filter.displayName)
                                if viewModel.activeFilter == filter {
                                    Image(systemName: "checkmark")
                                }
                            }
                        }
                    }
                } label: {
                    SwiftUI.Label("Filter", systemImage: "line.3.horizontal.decrease")
                }

                Divider()

                Button {
                    showSettings = true
                } label: {
                    SwiftUI.Label("Settings", systemImage: "gearshape")
                }
            } label: {
                Image(systemName: "ellipsis.circle")
            }
            .accessibilityLabel("More options")
        }
    }
}
