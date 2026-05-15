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
    @State private var editingBookmark: Bookmark?
    @State private var detailBookmark: Bookmark?
    @State private var showCreateFolderSheet = false
    @State private var folderToRename: Folder?
    @State private var tagToRename: String?
    @State private var tagSearchQuery = ""
    @State private var showSettings = false
    @State private var showEmptyTrashConfirm = false

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            sidebarContent
        } detail: {
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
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
        .sheet(isPresented: $showSettings) {
            BookmarksSettingsSheet(viewModel: viewModel)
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

    // MARK: - Sidebar

    private var sidebarContent: some View {
        List {
            // Hero filter card (matches News/Deck pattern)
            Section {
                AppHeroFilterCard(
                    title: "All bookmarks",
                    subtitle: "Everything you've saved",
                    icon: "bookmark.fill",
                    tint: AppColors.nextcloudBlue,
                    count: viewModel.totalBookmarkCount,
                    isSelected: viewModel.activeFilter == .all && viewModel.selectedFolder == nil,
                    showChevron: false
                ) {
                    viewModel.navigateToRoot()
                    viewModel.selectFilter(.all)
                }
            }
            .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)

            Section {
                ForEach([
                    BookmarkFilterOption.recent,
                    .frequentlyClicked,
                    .sharedWithYou,
                    .duplicated,
                    .brokenLinks,
                    .trash
                ], id: \.self) { option in
                    AppSidebarFilterRow(
                        icon: option.icon,
                        title: option.displayName,
                        isSelected: viewModel.activeFilter == option
                    ) {
                        viewModel.selectFilter(option)
                    }
                }
            } header: {
                Text("Quick Access")
            }

            if !viewModel.folders.isEmpty {
                Section {
                    ForEach(viewModel.folders, id: \.id) { folder in
                        BookmarksSidebarFolderRow(
                            folder: folder,
                            isSelected: viewModel.selectedFolder?.id == folder.id,
                            count: viewModel.folderCounts[folder.id],
                            onSelect: { viewModel.navigateToFolder(folder) },
                            onRename: { folderToRename = folder },
                            onDelete: { viewModel.deleteFolder(folder) }
                        )
                    }
                } header: {
                    HStack {
                        Text("Folders")
                        Spacer()
                        Button { showCreateFolderSheet = true } label: {
                            Image(systemName: "folder.badge.plus")
                                .font(.caption)
                        }
                    }
                }
            }

            if !viewModel.tags.isEmpty {
                Section {
                    if viewModel.tags.count > 5 {
                        sidebarTagSearchField
                    }

                    let filteredTags = tagSearchQuery.isEmpty
                        ? viewModel.tags
                        : viewModel.tags.filter { $0.localizedCaseInsensitiveContains(tagSearchQuery) }

                    ForEach(filteredTags, id: \.self) { tag in
                        BookmarksSidebarTagRow(
                            tag: tag,
                            isSelected: viewModel.selectedTags.contains(tag),
                            count: viewModel.tagCounts[tag],
                            onToggle: { viewModel.toggleTag(tag) },
                            onRename: { tagToRename = tag },
                            onDelete: { viewModel.deleteTag(tag) }
                        )
                    }
                } header: {
                    Text("Tags")
                }
            }
        }
        .listStyle(.sidebar)
        .scrollContentBackground(.hidden)
        .background(AppBackgroundGradient())
        .navigationTitle("Bookmarks")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $viewModel.searchQuery, prompt: "Search")
        .onChange(of: viewModel.searchQuery) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .toolbar { sidebarToolbarContent }
        .refreshable {
            await viewModel.refresh()
        }
    }

    @ToolbarContentBuilder
    private var sidebarToolbarContent: some ToolbarContent {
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
            .accessibilityLabel("Add")

            Button {
                showSettings = true
            } label: {
                Image(systemName: "gearshape")
            }
            .accessibilityLabel("Settings")
        }
    }

    private var sidebarTagSearchField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.caption)
                .foregroundStyle(.secondary)
            TextField("Search tags...", text: $tagSearchQuery)
                .font(.callout)
            if !tagSearchQuery.isEmpty {
                Button {
                    tagSearchQuery = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    // MARK: - Detail

    private var detailContent: some View {
        NavigationStack {
            ZStack {
                AppBackgroundGradient()

                VStack(spacing: 0) {
                    detailTagChips

                    if viewModel.isLoading && viewModel.bookmarks.isEmpty {
                        Spacer()
                        AppLoadingView(message: AppStrings.loadingBookmarks)
                        Spacer()
                    } else if viewModel.bookmarks.isEmpty {
                        Spacer()
                        emptyStateView
                        Spacer()
                    } else {
                        bookmarksScrollView
                    }
                }

            }
            .navigationTitle(viewModel.screenTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { detailToolbarContent }
            .navigationDestination(item: $detailBookmark) { bookmark in
                BookmarkDetailView(bookmark: bookmark, viewModel: viewModel)
            }
        }
        .id(viewModel.selectedFolder?.id ?? Int32(0))
    }

    @ViewBuilder
    private var detailTagChips: some View {
        if viewModel.activeFilter == .all {
            let displayTags = viewModel.selectedFolder != nil
                ? viewModel.bookmarks.flatMap { Array($0.tags) }.uniqued().sorted()
                : viewModel.tags

            if !displayTags.isEmpty {
                BookmarksTagsScrollView(
                    tags: displayTags,
                    selectedTags: viewModel.selectedTags,
                    onToggle: { viewModel.toggleTag($0) }
                )
                .padding(.vertical, 8)
            }
        }
    }

    private var bookmarksScrollView: some View {
        ScrollView {
            if viewModel.isGridView {
                LazyVGrid(columns: [
                    GridItem(.flexible(), spacing: 12),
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
        .refreshable {
            await viewModel.refresh()
        }
    }

    @ViewBuilder
    private var emptyStateView: some View {
        switch viewModel.activeFilter {
        case .brokenLinks:
            AppEmptyStateView(
                icon: "link.badge.plus",
                title: "No broken links",
                description: "All your bookmarks are healthy"
            )
        case .sharedWithYou:
            AppEmptyStateView(
                icon: "person.2",
                title: "Nothing shared yet",
                description: "No bookmarks have been shared with you"
            )
        case .duplicated:
            AppEmptyStateView(
                icon: "doc.on.doc",
                title: "No duplicated bookmarks",
                description: "No bookmarks are in multiple folders"
            )
        case .trash:
            AppEmptyStateView(
                icon: "trash",
                title: "Trash is empty",
                description: "Deleted bookmarks land here for two months before being purged."
            )
        default:
            if !viewModel.searchQuery.isEmpty {
                AppEmptyStateView(
                    icon: "magnifyingglass",
                    title: "No results found",
                    description: "Try a different search term"
                )
            } else {
                AppEmptyStateView.noBookmarks {
                    showCreateSheet = true
                }
            }
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var detailToolbarContent: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            if viewModel.isTrashFilter && !viewModel.bookmarks.isEmpty {
                Button(role: .destructive) {
                    showEmptyTrashConfirm = true
                } label: {
                    Image(systemName: "trash.slash")
                }
                .accessibilityLabel("Empty trash")
            }

            Button {
                viewModel.toggleViewMode()
            } label: {
                Image(systemName: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
            }
            .accessibilityLabel(viewModel.isGridView ? "List view" : "Grid view")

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
                Image(systemName: "arrow.up.arrow.down")
            }
            .accessibilityLabel("Sort")
        }
    }
}
