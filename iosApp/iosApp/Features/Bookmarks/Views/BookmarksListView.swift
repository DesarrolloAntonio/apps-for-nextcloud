import SwiftUI
import ComposeApp

/// Bookmarks list view with grid/list toggle, search, and filters
struct BookmarksListView: View {
    @StateObject private var viewModel = BookmarksViewModelWrapper()
    @State private var showCreateSheet = false
    @State private var showSortMenu = false
    @State private var editingBookmark: Bookmark?

    var body: some View {
        ZStack {
            // Background
            backgroundGradient

            VStack(spacing: 0) {
                // Search and filter bar
                searchAndFilterBar
                    .padding(.horizontal, 16)
                    .padding(.top, 8)

                // Stats card
                if !viewModel.bookmarks.isEmpty {
                    statsCard
                        .padding(.horizontal, 16)
                        .padding(.top, 12)
                }

                // Tags horizontal scroll
                if !viewModel.tags.isEmpty {
                    tagsScrollView
                        .padding(.top, 12)
                }

                // Content
                if viewModel.isLoading && viewModel.bookmarks.isEmpty {
                    Spacer()
                    loadingView
                    Spacer()
                } else if viewModel.bookmarks.isEmpty {
                    Spacer()
                    emptyStateView
                    Spacer()
                } else {
                    bookmarksContent
                }
            }

            // FAB
            VStack {
                Spacer()
                HStack {
                    Spacer()
                    fabButton
                        .padding(.trailing, 16)
                        .padding(.bottom, 16)
                }
            }
        }
        .navigationTitle("Bookmarks")
        .navigationBarTitleDisplayMode(.large)
        .toolbar {
            toolbarContent
        }
        .sheet(isPresented: $showCreateSheet) {
            CreateBookmarkSheet { url, title, description, tags in
                viewModel.createBookmark(url: url, title: title, description: description, tags: tags)
            }
        }
        .sheet(item: $editingBookmark) { bookmark in
            EditBookmarkSheet(bookmark: bookmark) { title, description, tags in
                viewModel.updateBookmark(bookmark: bookmark, title: title, description: description, tags: tags)
            }
        }
        .refreshable {
            await viewModel.refresh()
        }
        .errorAlert(error: $viewModel.error)
    }

    // MARK: - Background

    private var backgroundGradient: some View {
        LinearGradient(
            colors: [
                Color(hex: "F3F6FF"),
                Color(hex: "E8EDFF").opacity(0.5),
                Color.white
            ],
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    // MARK: - Search and Filter Bar

    private var searchAndFilterBar: some View {
        HStack(spacing: 12) {
            // Search field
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

            // View mode toggle
            Button {
                viewModel.toggleViewMode()
            } label: {
                Image(systemName: viewModel.isGridView ? "list.bullet" : "square.grid.2x2")
                    .font(.title3)
                    .foregroundStyle(Color.nextcloudBlue)
                    .frame(width: 44, height: 44)
                    .background(
                        RoundedRectangle(cornerRadius: 12)
                            .fill(Color(.systemBackground).opacity(0.9))
                    )
            }
        }
    }

    // MARK: - Stats Card

    private var statsCard: some View {
        HStack(spacing: 24) {
            statItem(value: "\(viewModel.bookmarks.count)", label: "Bookmarks", icon: "bookmark.fill")
            Divider()
                .frame(height: 30)
            statItem(value: "\(viewModel.folders.count)", label: "Folders", icon: "folder.fill")
            Divider()
                .frame(height: 30)
            statItem(value: "\(viewModel.tags.count)", label: "Tags", icon: "tag.fill")
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(.systemBackground))
        )
    }

    private func statItem(value: String, label: String, icon: String) -> some View {
        VStack(spacing: 4) {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.caption)
                    .foregroundStyle(Color.nextcloudBlue)
                Text(value)
                    .font(.headline)
                    .fontWeight(.bold)
            }
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
        }
    }

    // MARK: - Tags Scroll View

    private var tagsScrollView: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(viewModel.tags, id: \.self) { tag in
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
    }

    // MARK: - Bookmarks Content

    private var bookmarksContent: some View {
        ScrollView {
            if viewModel.isGridView {
                // Grid view
                LazyVGrid(columns: [
                    GridItem(.flexible(), spacing: 12),
                    GridItem(.flexible(), spacing: 12)
                ], spacing: 12) {
                    ForEach(viewModel.bookmarks, id: \.id) { bookmark in
                        BookmarkGridCard(
                            bookmark: bookmark,
                            onTap: { viewModel.clickBookmark(bookmark) },
                            onEdit: { editingBookmark = bookmark },
                            onDelete: { viewModel.deleteBookmark(bookmarkId: bookmark.id) }
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            } else {
                // List view
                LazyVStack(spacing: 8) {
                    ForEach(viewModel.bookmarks, id: \.id) { bookmark in
                        BookmarkListRow(
                            bookmark: bookmark,
                            onTap: { viewModel.clickBookmark(bookmark) },
                            onEdit: { editingBookmark = bookmark },
                            onDelete: { viewModel.deleteBookmark(bookmarkId: bookmark.id) }
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            }
        }
        .padding(.bottom, 80) // Space for FAB
    }

    // MARK: - FAB

    private var fabButton: some View {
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
    }

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
                .scaleEffect(1.2)
            Text("Loading bookmarks...")
                .foregroundStyle(.secondary)
        }
    }

    private var emptyStateView: some View {
        ContentUnavailableView {
            Label("No Bookmarks", systemImage: "bookmark")
        } description: {
            Text("Add your first bookmark to get started.")
        } actions: {
            Button {
                showCreateSheet = true
            } label: {
                Text("Add Bookmark")
            }
            .buttonStyle(.borderedProminent)
            .tint(Color.nextcloudBlue)
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            Menu {
                // Sort options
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
                    Label("Sort By", systemImage: "arrow.up.arrow.down")
                }

                Divider()

                // Filter toggles
                Toggle(isOn: Binding(
                    get: { viewModel.showArchived },
                    set: { _ in viewModel.toggleShowArchived() }
                )) {
                    Label("Show Archived", systemImage: "archivebox")
                }

                Toggle(isOn: Binding(
                    get: { viewModel.showUnavailable },
                    set: { _ in viewModel.toggleShowUnavailable() }
                )) {
                    Label("Show Unavailable", systemImage: "exclamationmark.triangle")
                }
            } label: {
                Image(systemName: "ellipsis.circle")
            }
        }
    }
}

// MARK: - Tag Chip

struct TagChip: View {
    let tag: String
    let isSelected: Bool
    let onTap: () -> Void

    var body: some View {
        Button {
            onTap()
        } label: {
            Text(tag)
                .font(.caption)
                .fontWeight(.medium)
                .foregroundStyle(isSelected ? .white : .primary)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(
                    Capsule()
                        .fill(isSelected ? Color.nextcloudBlue : Color(.systemGray5))
                )
        }
    }
}

// MARK: - Bookmark Grid Card

struct BookmarkGridCard: View {
    let bookmark: Bookmark
    let onTap: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void

    var body: some View {
        Button {
            onTap()
            openURL(bookmark.url)
        } label: {
            VStack(alignment: .leading, spacing: 8) {
                // Favicon or placeholder
                HStack {
                    Image(systemName: "globe")
                        .font(.title2)
                        .foregroundStyle(Color.nextcloudBlue)
                        .frame(width: 40, height: 40)
                        .background(Color.nextcloudBlue.opacity(0.1))
                        .clipShape(RoundedRectangle(cornerRadius: 8))

                    Spacer()

                    bookmarkMenu
                }

                // Title
                Text(bookmark.title)
                    .font(.subheadline)
                    .fontWeight(.medium)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                    .foregroundStyle(.primary)

                // URL
                Text(formatURL(bookmark.url))
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)

                // Tags
                if !bookmark.tags.isEmpty {
                    HStack(spacing: 4) {
                        ForEach(Array(bookmark.tags.prefix(2)), id: \.self) { tag in
                            Text(tag)
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color(.systemGray5))
                                .clipShape(Capsule())
                        }
                        if bookmark.tags.count > 2 {
                            Text("+\(bookmark.tags.count - 2)")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                }

                Spacer()

                // Footer
                HStack {
                    Image(systemName: "hand.tap")
                        .font(.caption2)
                    Text("\(bookmark.clickcount)")
                        .font(.caption2)

                    Spacer()

                    if !bookmark.available {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .font(.caption)
                            .foregroundStyle(.orange)
                    }
                }
                .foregroundStyle(.secondary)
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 16)
                    .fill(Color(.systemBackground))
            )
        }
        .buttonStyle(.plain)
    }

    private var bookmarkMenu: some View {
        Menu {
            Button {
                onEdit()
            } label: {
                Label("Edit", systemImage: "pencil")
            }

            Button {
                copyToClipboard(bookmark.url)
            } label: {
                Label("Copy URL", systemImage: "doc.on.doc")
            }

            Button {
                shareBookmark(bookmark)
            } label: {
                Label("Share", systemImage: "square.and.arrow.up")
            }

            Divider()

            Button(role: .destructive) {
                onDelete()
            } label: {
                Label("Delete", systemImage: "trash")
            }
        } label: {
            Image(systemName: "ellipsis")
                .foregroundStyle(.secondary)
                .frame(width: 24, height: 24)
        }
    }

    private func formatURL(_ url: String) -> String {
        url.replacingOccurrences(of: "https://", with: "")
           .replacingOccurrences(of: "http://", with: "")
           .replacingOccurrences(of: "www.", with: "")
    }

    private func openURL(_ urlString: String) {
        if let url = URL(string: urlString) {
            UIApplication.shared.open(url)
        }
    }

    private func copyToClipboard(_ text: String) {
        UIPasteboard.general.string = text
    }

    private func shareBookmark(_ bookmark: Bookmark) {
        // Share functionality would go here
    }
}

// MARK: - Bookmark List Row

struct BookmarkListRow: View {
    let bookmark: Bookmark
    let onTap: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void

    var body: some View {
        Button {
            onTap()
            openURL(bookmark.url)
        } label: {
            HStack(spacing: 12) {
                // Favicon
                Image(systemName: "globe")
                    .font(.title3)
                    .foregroundStyle(Color.nextcloudBlue)
                    .frame(width: 40, height: 40)
                    .background(Color.nextcloudBlue.opacity(0.1))
                    .clipShape(RoundedRectangle(cornerRadius: 8))

                // Info
                VStack(alignment: .leading, spacing: 4) {
                    Text(bookmark.title)
                        .font(.subheadline)
                        .fontWeight(.medium)
                        .lineLimit(1)
                        .foregroundStyle(.primary)

                    Text(formatURL(bookmark.url))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }

                Spacer()

                // Click count
                HStack(spacing: 4) {
                    Image(systemName: "hand.tap")
                    Text("\(bookmark.clickcount)")
                }
                .font(.caption)
                .foregroundStyle(.secondary)

                // Menu
                Menu {
                    Button {
                        onEdit()
                    } label: {
                        Label("Edit", systemImage: "pencil")
                    }

                    Button {
                        copyToClipboard(bookmark.url)
                    } label: {
                        Label("Copy URL", systemImage: "doc.on.doc")
                    }

                    Divider()

                    Button(role: .destructive) {
                        onDelete()
                    } label: {
                        Label("Delete", systemImage: "trash")
                    }
                } label: {
                    Image(systemName: "ellipsis")
                        .foregroundStyle(.secondary)
                }
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: 12)
                    .fill(Color(.systemBackground))
            )
        }
        .buttonStyle(.plain)
    }

    private func formatURL(_ url: String) -> String {
        url.replacingOccurrences(of: "https://", with: "")
           .replacingOccurrences(of: "http://", with: "")
           .replacingOccurrences(of: "www.", with: "")
    }

    private func openURL(_ urlString: String) {
        if let url = URL(string: urlString) {
            UIApplication.shared.open(url)
        }
    }

    private func copyToClipboard(_ text: String) {
        UIPasteboard.general.string = text
    }
}

// MARK: - Create Bookmark Sheet

struct CreateBookmarkSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var url = ""
    @State private var title = ""
    @State private var description = ""
    @State private var tagsText = ""

    let onCreate: (String, String, String, [String]) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section("URL") {
                    TextField("https://example.com", text: $url)
                        .keyboardType(.URL)
                        .autocapitalization(.none)
                        .autocorrectionDisabled()
                }

                Section("Title") {
                    TextField("Bookmark title", text: $title)
                }

                Section("Description (Optional)") {
                    TextEditor(text: $description)
                        .frame(minHeight: 60)
                }

                Section("Tags (Optional)") {
                    TextField("tag1, tag2, tag3", text: $tagsText)
                        .autocapitalization(.none)
                }
            }
            .navigationTitle("New Bookmark")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let tags = tagsText.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }
                        onCreate(url, title, description, tags)
                        dismiss()
                    }
                    .disabled(url.isEmpty || title.isEmpty)
                }
            }
        }
    }
}

// MARK: - Edit Bookmark Sheet

struct EditBookmarkSheet: View {
    @Environment(\.dismiss) private var dismiss
    let bookmark: Bookmark

    @State private var title: String
    @State private var description: String
    @State private var tagsText: String

    let onSave: (String, String, [String]) -> Void

    init(bookmark: Bookmark, onSave: @escaping (String, String, [String]) -> Void) {
        self.bookmark = bookmark
        self.onSave = onSave
        _title = State(initialValue: bookmark.title)
        _description = State(initialValue: bookmark.description)
        _tagsText = State(initialValue: bookmark.tags.joined(separator: ", "))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("URL") {
                    Text(bookmark.url)
                        .foregroundStyle(.secondary)
                }

                Section("Title") {
                    TextField("Bookmark title", text: $title)
                }

                Section("Description") {
                    TextEditor(text: $description)
                        .frame(minHeight: 60)
                }

                Section("Tags") {
                    TextField("tag1, tag2, tag3", text: $tagsText)
                        .autocapitalization(.none)
                }
            }
            .navigationTitle("Edit Bookmark")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let tags = tagsText.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }
                        onSave(title, description, tags)
                        dismiss()
                    }
                    .disabled(title.isEmpty)
                }
            }
        }
    }
}

// MARK: - Sort Options

enum BookmarkSortOption: String, CaseIterable {
    case lastModified = "LAST_MODIFIED"
    case title = "TITLE"
    case url = "URL"
    case clickCount = "CLICK_COUNT"
    case added = "ADDED"

    var displayName: String {
        switch self {
        case .lastModified: return "Last Modified"
        case .title: return "Title"
        case .url: return "URL"
        case .clickCount: return "Most Visited"
        case .added: return "Date Added"
        }
    }
}

// MARK: - Bookmark Identifiable

extension Bookmark: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

// MARK: - ViewModel Wrapper

@MainActor
class BookmarksViewModelWrapper: ObservableObject {
    @Published private(set) var uiState: BookmarksUiState
    @Published var searchQuery: String = ""
    @Published var error: String?

    private let viewModel: BookmarksViewModel
    private var uiStateCancellable: Cancellable?

    var bookmarks: [Bookmark] { Array(uiState.bookmarks) }
    var folders: [Folder] { Array(uiState.folders) }
    var tags: [String] { Array(uiState.tags) }
    var selectedTags: Set<String> { uiState.selectedTags as! Set<String> }
    var isLoading: Bool { uiState.isLoading }
    var showArchived: Bool { uiState.showArchived }
    var showUnavailable: Bool { uiState.showUnavailable }
    var isGridView: Bool { uiState.viewMode == .grid }
    var sortBy: BookmarkSortOption {
        switch uiState.sortBy {
        case .lastModified: return .lastModified
        case .title: return .title
        case .url: return .url
        case .clickCount: return .clickCount
        case .added: return .added
        default: return .lastModified
        }
    }

    init() {
        self.uiState = BookmarksUiState(
            bookmarks: [],
            folders: [],
            tags: [],
            selectedFolder: nil,
            selectedTags: Set(),
            searchQuery: "",
            isLoading: true,
            error: nil,
            showArchived: false,
            showUnavailable: false,
            sortBy: .lastModified,
            viewMode: .grid
        )
        self.viewModel = KoinHelper.shared.getBookmarksViewModel()
        observeState()
    }

    private func observeState() {
        let wrapper = KoinIOSHelperKt.koinHelper.observeBookmarksUiState()
        uiStateCancellable = wrapper.watch { [weak self] state in
            Task { @MainActor in
                self?.uiState = state
                if let errorMessage = state.error {
                    self?.error = errorMessage
                }
            }
        }
    }

    func refresh() async {
        viewModel.refreshBookmarks()
        try? await Task.sleep(nanoseconds: 500_000_000)
    }

    func updateSearchQuery(_ query: String) {
        viewModel.updateSearchQuery(query: query)
    }

    func toggleTag(_ tag: String) {
        viewModel.toggleTag(tag: tag)
    }

    func toggleViewMode() {
        let newMode: BookmarkViewMode = isGridView ? .list : .grid
        viewModel.changeViewMode(viewMode: newMode)
    }

    func changeSortBy(_ sortOption: BookmarkSortOption) {
        let kotlinSortBy: BookmarkSortBy
        switch sortOption {
        case .lastModified: kotlinSortBy = .lastModified
        case .title: kotlinSortBy = .title
        case .url: kotlinSortBy = .url
        case .clickCount: kotlinSortBy = .clickCount
        case .added: kotlinSortBy = .added
        }
        viewModel.changeSortBy(sortBy: kotlinSortBy)
    }

    func toggleShowArchived() {
        viewModel.toggleShowArchived()
    }

    func toggleShowUnavailable() {
        viewModel.toggleShowUnavailable()
    }

    func createBookmark(url: String, title: String, description: String, tags: [String]) {
        viewModel.createBookmark(url: url, title: title, description: description, tags: tags)
    }

    func updateBookmark(bookmark: Bookmark, title: String, description: String, tags: [String]) {
        viewModel.updateBookmark(bookmark: bookmark, title: title, description: description, tags: tags)
    }

    func deleteBookmark(bookmarkId: Int32) {
        viewModel.deleteBookmark(bookmarkId: bookmarkId)
    }

    func clickBookmark(_ bookmark: Bookmark) {
        viewModel.clickBookmark(bookmark: bookmark)
    }

    deinit {
        uiStateCancellable?.cancel()
    }
}
