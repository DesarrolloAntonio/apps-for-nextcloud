import SwiftUI
import ComposeApp

/// iPad split view for Bookmarks using NavigationSplitView.
/// Sidebar: Quick Access filters + Folders + Tags
/// Detail: Bookmark list/grid with search, sort, tag chips
/// Follows DeckSplitView / NewsSplitView pattern.
struct BookmarksSplitView: View {
    var onDismiss: (() -> Void)?

    @StateObject private var viewModel = BookmarksViewModelWrapper()
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var showCreateSheet = false
    @State private var editingBookmark: Bookmark?
    @State private var showCreateFolderSheet = false
    @State private var folderToRename: Folder?
    @State private var tagToRename: String?
    @State private var showSortMenu = false
    @State private var tagSearchQuery = ""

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
                viewModel.updateBookmark(bookmark: bookmark, title: title, description: description, tags: tags, url: url)
            }
        }
        .sheet(isPresented: $showCreateFolderSheet) {
            createFolderSheet
        }
        .sheet(item: $folderToRename) { folder in
            renameFolderSheet(folder: folder)
        }
        .errorAlert(error: $viewModel.error)
    }

    // MARK: - Sidebar

    private var sidebarContent: some View {
        List {
            // Quick Access Section
            Section {
                sidebarFilterItem(
                    icon: "bookmark.fill",
                    title: "All bookmarks",
                    isSelected: viewModel.activeFilter == .all && viewModel.selectedFolder == nil,
                    count: viewModel.totalBookmarkCount > 0 ? viewModel.totalBookmarkCount : nil
                ) {
                    viewModel.navigateToRoot()
                    viewModel.selectFilter(.all)
                }

                sidebarFilterItem(
                    icon: "clock.fill",
                    title: "Recent",
                    isSelected: viewModel.activeFilter == .recent
                ) {
                    viewModel.selectFilter(.recent)
                }

                sidebarFilterItem(
                    icon: "chart.line.uptrend.xyaxis",
                    title: "Frequently clicked",
                    isSelected: viewModel.activeFilter == .frequentlyClicked
                ) {
                    viewModel.selectFilter(.frequentlyClicked)
                }

                sidebarFilterItem(
                    icon: "person.2.fill",
                    title: "Shared with you",
                    isSelected: viewModel.activeFilter == .sharedWithYou
                ) {
                    viewModel.selectFilter(.sharedWithYou)
                }

                sidebarFilterItem(
                    icon: "doc.on.doc.fill",
                    title: "Duplicated",
                    isSelected: viewModel.activeFilter == .duplicated
                ) {
                    viewModel.selectFilter(.duplicated)
                }

                sidebarFilterItem(
                    icon: "link.badge.plus",
                    title: "Broken links",
                    isSelected: viewModel.activeFilter == .brokenLinks
                ) {
                    viewModel.selectFilter(.brokenLinks)
                }
            } header: {
                Text("Quick Access")
            }

            // Folders Section
            if !viewModel.folders.isEmpty {
                Section {
                    ForEach(viewModel.folders, id: \.id) { folder in
                        sidebarFolderRow(folder: folder)
                    }
                } header: {
                    HStack {
                        Text("Folders")
                        Spacer()
                        Button {
                            showCreateFolderSheet = true
                        } label: {
                            Image(systemName: "folder.badge.plus")
                                .font(.caption)
                        }
                    }
                }
            }

            // Tags Section
            if !viewModel.tags.isEmpty {
                Section {
                    // Tag search (only show when >5 tags)
                    if viewModel.tags.count > 5 {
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

                    let filteredTags = tagSearchQuery.isEmpty
                        ? viewModel.tags
                        : viewModel.tags.filter { $0.localizedCaseInsensitiveContains(tagSearchQuery) }

                    ForEach(filteredTags, id: \.self) { tag in
                        sidebarTagRow(tag: tag)
                    }
                } header: {
                    Text("Tags")
                }
            }
        }
        .listStyle(.sidebar)
        .navigationTitle("Bookmarks")
        .toolbar {
            if let onDismiss = onDismiss {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        onDismiss()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "chevron.left")
                            Text("Home")
                        }
                    }
                }
            }
        }
        .refreshable {
            await viewModel.refresh()
        }
    }

    // MARK: - Detail Content

    private var detailContent: some View {
        NavigationStack {
            ZStack {
                AppBackgroundGradient()

                VStack(spacing: 0) {
                    // Search bar
                    searchBar
                        .padding(.horizontal, 16)
                        .padding(.top, 8)

                    // Tag chips (only in ALL filter)
                    if viewModel.activeFilter == .all {
                        let displayTags = viewModel.selectedFolder != nil
                            ? viewModel.bookmarks.flatMap { Array($0.tags) }.uniqued().sorted()
                            : viewModel.tags

                        if !displayTags.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(displayTags, id: \.self) { tag in
                                        TagChip(
                                            tag: tag,
                                            isSelected: viewModel.selectedTags.contains(tag)
                                        ) {
                                            viewModel.toggleTag(tag)
                                        }
                                    }
                                }
                                .padding(.horizontal, 16)
                            }
                            .padding(.vertical, 8)
                        }
                    }

                    // Content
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

                // FAB
                VStack {
                    Spacer()
                    HStack {
                        Spacer()
                        Button {
                            showCreateSheet = true
                        } label: {
                            Image(systemName: "plus")
                                .font(.title2.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(width: 56, height: 56)
                                .background(
                                    Circle()
                                        .fill(Color.nextcloudBlue)
                                        .shadow(color: Color.nextcloudBlue.opacity(0.4), radius: 8, x: 0, y: 4)
                                )
                        }
                        .padding(.trailing, 16)
                        .padding(.bottom, 16)
                    }
                }
            }
            .navigationTitle(viewModel.screenTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    HStack(spacing: 8) {
                        // View mode toggle
                        Button {
                            viewModel.toggleViewMode()
                        } label: {
                            Image(systemName: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
                        }

                        // Sort menu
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
                    }
                }
            }
        }
        .id(viewModel.selectedFolder?.id ?? Int32(0))
    }

    // MARK: - Search Bar

    private var searchBar: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(.secondary)

            TextField("Search bookmarks...", text: $viewModel.searchQuery)
                .textFieldStyle(.plain)
                .autocapitalization(.none)
                .onChange(of: viewModel.searchQuery) { _, newValue in
                    viewModel.updateSearchQuery(newValue)
                }

            if !viewModel.searchQuery.isEmpty {
                Button {
                    viewModel.searchQuery = ""
                    viewModel.updateSearchQuery("")
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(Color(.systemBackground).opacity(0.9))
        )
    }

    // MARK: - Bookmarks Scroll View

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
                            onTap: {
                                viewModel.clickBookmark(bookmark)
                            },
                            onEdit: { editingBookmark = bookmark },
                            onDelete: { viewModel.deleteBookmark(bookmarkId: bookmark.id) }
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
                            onTap: {
                                viewModel.clickBookmark(bookmark)
                            },
                            onEdit: { editingBookmark = bookmark },
                            onDelete: { viewModel.deleteBookmark(bookmarkId: bookmark.id) }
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

    // MARK: - Empty State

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

    // MARK: - Sidebar Items

    private func sidebarFilterItem(
        icon: String,
        title: String,
        isSelected: Bool,
        count: Int? = nil,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack {
                Image(systemName: icon)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .secondary)
                    .frame(width: 24)
                Text(title)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .primary)
                Spacer()
                if let count = count {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 2)
                        .background(
                            Capsule()
                                .fill(Color(.systemGray5))
                        )
                }
            }
        }
        .listRowBackground(
            isSelected ? Color.nextcloudBlue.opacity(0.1) : Color.clear
        )
    }

    @ViewBuilder
    private func sidebarFolderRow(folder: Folder) -> some View {
        let isSelected = viewModel.selectedFolder?.id == folder.id

        Button {
            viewModel.navigateToFolder(folder)
        } label: {
            HStack {
                Image(systemName: "folder.fill")
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .secondary)
                    .frame(width: 24)
                Text(folder.title)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .primary)
            }
        }
        .listRowBackground(
            isSelected ? Color.nextcloudBlue.opacity(0.1) : Color.clear
        )
        .contextMenu {
            Button {
                folderToRename = folder
            } label: {
                Label("Rename", systemImage: "pencil")
            }
            Button(role: .destructive) {
                viewModel.deleteFolder(folder)
            } label: {
                Label("Delete", systemImage: "trash")
            }
        }
    }

    private func sidebarTagRow(tag: String) -> some View {
        let isSelected = viewModel.selectedTags.contains(tag)
        let count = viewModel.tagCounts[tag]

        return Button {
            viewModel.toggleTag(tag)
        } label: {
            HStack {
                Image(systemName: "tag.fill")
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .secondary)
                    .frame(width: 24)
                Text(tag)
                    .foregroundStyle(isSelected ? Color.nextcloudBlue : .primary)
                Spacer()
                if let count = count, count > 0 {
                    Text("\(count)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .listRowBackground(
            isSelected ? Color.nextcloudBlue.opacity(0.1) : Color.clear
        )
        .contextMenu {
            Button {
                tagToRename = tag
            } label: {
                Label("Rename", systemImage: "pencil")
            }
            Button(role: .destructive) {
                viewModel.deleteTag(tag)
            } label: {
                Label("Delete", systemImage: "trash")
            }
        }
    }

    // MARK: - Sheets

    private var createFolderSheet: some View {
        FolderNameSheet(title: "New Folder", initialName: "") { name in
            viewModel.createFolder(title: name)
        }
    }

    private func renameFolderSheet(folder: Folder) -> some View {
        FolderNameSheet(title: "Rename Folder", initialName: folder.title) { name in
            viewModel.renameFolder(folder, newTitle: name)
        }
    }
}

// MARK: - Folder Name Sheet

private struct FolderNameSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String
    @State private var name: String
    let onSave: (String) -> Void

    init(title: String, initialName: String, onSave: @escaping (String) -> Void) {
        self.title = title
        self._name = State(initialValue: initialName)
        self.onSave = onSave
    }

    var body: some View {
        NavigationStack {
            Form {
                TextField("Folder name", text: $name)
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(name)
                        dismiss()
                    }
                    .disabled(name.isEmpty)
                }
            }
        }
    }
}

// MARK: - Array Extension

private extension Array where Element: Hashable {
    func uniqued() -> [Element] {
        var seen = Set<Element>()
        return filter { seen.insert($0).inserted }
    }
}
