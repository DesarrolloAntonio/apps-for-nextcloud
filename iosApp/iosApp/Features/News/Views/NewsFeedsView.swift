import SwiftUI
import ComposeApp

/// Main feeds list view for News (iPhone) - displays RSS feeds and folders
struct NewsFeedsView: View {
    @Environment(\.colorScheme) private var colorScheme
    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NewsViewModelWrapper()
    @State private var selectedFeed: NewsFeed?
    @State private var selectedFolder: NewsFolder?
    @State private var showAddFeedSheet = false
    @State private var showAddFolderSheet = false
    @State private var showSettingsSheet = false
    @State private var showAllArticles = false
    @State private var expandedFolders: Set<Int64> = []

    /// What is waiting for confirmation: deleting a feed or a News folder asks first, as on Android.
    private enum PendingDeletion: Identifiable {
        case feed(NewsFeed)
        case folder(NewsFolder)

        var id: String {
            switch self {
            case .feed(let f): return "feed-\(f.id)"
            case .folder(let f): return "folder-\(f.id)"
            }
        }

        var name: String {
            switch self {
            case .feed(let f): return f.title
            case .folder(let f): return f.name
            }
        }

        var message: String {
            switch self {
            case .feed:
                // Same text as on Android and the iPad: a feed can be recovered by subscribing again.
                return String(localized: """
                    "\(name)" and its articles will be removed from the server. \
                    You can subscribe again with the same URL.
                    """)
            case .folder:
                return String(localized: """
                    "\(name)" will be deleted. Its feeds move to the top level. \
                    This can't be undone.
                    """)
            }
        }
    }

    @State private var pendingDeletion: PendingDeletion?
    @State private var feedToRename: NewsFeed?
    @State private var folderToRename: NewsFolder?
    @State private var feedToMove: NewsFeed?

    var body: some View {
        feedsContent
            .alert(
                "Delete",
                isPresented: Binding(
                    get: { pendingDeletion != nil },
                    set: { if !$0 { pendingDeletion = nil } }
                ),
                presenting: pendingDeletion
            ) { target in
                Button("Cancel", role: .cancel) { pendingDeletion = nil }
                Button("Delete", role: .destructive) {
                    switch target {
                    case .feed(let feed): viewModel.deleteFeed(feedId: feed.id)
                    case .folder(let folder): viewModel.deleteFolder(folderId: folder.id)
                    }
                    pendingDeletion = nil
                }
            } message: { target in
                Text(target.message)
            }
            .sheet(item: $feedToRename) { feed in
                NewsRenameSheet(
                    kind: .feed,
                    currentName: feed.title,
                    onCancel: { feedToRename = nil },
                    onConfirm: { newTitle in
                        viewModel.renameFeed(feedId: feed.id, newTitle: newTitle)
                        feedToRename = nil
                    }
                )
            }
            .sheet(item: $folderToRename) { folder in
                NewsRenameSheet(
                    kind: .folder,
                    currentName: folder.name,
                    onCancel: { folderToRename = nil },
                    onConfirm: { newName in
                        viewModel.renameFolder(folderId: folder.id, newName: newName)
                        folderToRename = nil
                    }
                )
            }
            .sheet(item: $feedToMove) { feed in
                FeedMoveSheet(
                    feed: feed,
                    folders: viewModel.folders,
                    onCancel: { feedToMove = nil },
                    onConfirm: { folderId in
                        viewModel.moveFeed(feedId: feed.id, folderId: folderId)
                        feedToMove = nil
                    }
                )
            }
    }

    @ViewBuilder
    private var feedsContent: some View {
        // Glass groups in a `ScrollView`, not a `List`: a `List` cannot group several rows in one card,
        // and nothing here needs it, since the actions are in menus and not in `swipeActions`.
        ScrollView {
            VStack(spacing: 0) {
                if viewModel.phase == .loading {
                    NewsLoadingView(initialSyncProgress: viewModel.initialSyncProgress)
                        .frame(maxWidth: .infinity)
                        .padding(.top, 60)
                } else if viewModel.phase == .failed {
                    AppEmptyStateView.loadFailed(viewModel.loadFailure) { Task { await viewModel.refresh() } }
                        .padding(.top, 40)
                } else if viewModel.feeds.isEmpty {
                    AppEmptyStateView.noFeeds(accentColor: themeManager.accentColor) {
                        showAddFeedSheet = true
                    }
                    .padding(.top, 40)
                } else {
                    if viewModel.showsSyncBanner {
                        NewsSyncBanner(progress: viewModel.initialSyncProgress)
                            .padding(.bottom, 20)
                    }
                    if viewModel.uiState.showingSavedArticles, let notice = viewModel.uiState.notice?.localized {
                        NewsSavedArticlesNotice(text: notice)
                            .padding(.bottom, 14)
                    }
                    quickFiltersSection
                        .padding(.bottom, 26)
                    feedsSection
                }
            }
            .padding(.top, 8)
            .padding(.bottom, 40)
        }
        .scrollIndicators(.hidden)
        .background { MistBackground() }
        .navigationTitle("News")
        // Large title, like "Boards", "Bookmarks" and "Notes" on iPhone. Without this it inherits
        // Home's `.inline`.
        .navigationBarTitleDisplayMode(.large)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                // Sync pending changes button
                if viewModel.pendingSyncCount > 0 || viewModel.isSyncing {
                    Button {
                        viewModel.syncPendingChanges()
                    } label: {
                        if viewModel.isSyncing {
                            ProgressView()
                        } else {
                            Image(systemName: "arrow.triangle.2.circlepath.icloud")
                        }
                    }
                    .disabled(viewModel.isSyncing)
                }

                NewsAddMenu(
                    onAddFeed: { showAddFeedSheet = true },
                    onAddFolder: { showAddFolderSheet = true }
                )

                Button {
                    showSettingsSheet = true
                } label: {
                    Image(systemName: "gearshape")
                }
                .accessibilityLabel("News Settings")
            }
        }
        .searchable(text: $viewModel.searchQuery, prompt: "Search all articles...")
        .refreshable {
            await viewModel.refresh()
        }
        .navigationDestination(isPresented: $showAllArticles) {
            NewsArticlesViewLocal(feed: nil, viewModel: viewModel)
                .onAppear { viewModel.setArticlesPaneVisible(true) }
                // Once it has gone, or the list would be emptied while it slides away. An open article also covers it,
                // and needs the list for its arrows.
                .onDisappear {
                    if !showAllArticles { viewModel.setArticlesPaneVisible(false) }
                }
        }
        .navigationDestination(item: $selectedFeed) { feed in
            NewsArticlesViewLocal(feed: feed, viewModel: viewModel) { newFeed in
                selectedFeed = newFeed
                viewModel.selectFeed(newFeed)
                // Auto-expand parent folder when navigating back
                if let folderId = newFeed.folderId?.int64Value {
                    expandedFolders.insert(folderId)
                }
            }
        }
        .navigationDestination(item: $selectedFolder) { folder in
            NewsArticlesViewLocal(folder: folder, viewModel: viewModel)
        }
        .sheet(isPresented: $showAddFeedSheet) {
            AddFeedSheet(folders: viewModel.folders) { url, folderId in
                viewModel.createFeed(url: url, folderId: folderId)
            }
        }
        .sheet(isPresented: $showAddFolderSheet) {
            AddFolderSheet { name in
                viewModel.createFolder(name: name)
            }
        }
        .sheet(isPresented: $showSettingsSheet) {
            NewsSettingsSheet(viewModel: viewModel)
                .environmentObject(themeManager)
        }
        .alert("Error", isPresented: .init(
            get: { viewModel.error != nil },
            set: { if !$0 { viewModel.clearError() } }
        )) {
            Button("OK") { viewModel.clearError() }
        } message: {
            Text(viewModel.error ?? "")
        }
        .onAppear {
            viewModel.onScreenResumed()
        }
    }

    // MARK: - Quick Filters Section

    private var quickFiltersSection: some View {
        NewsQuickFiltersSection(
            accentColor: themeManager.accentColor,
            totalUnreadCount: viewModel.isSearching ? viewModel.searchResultUnreadCount : viewModel.totalUnreadCount,
            totalStarredCount: viewModel.isSearching ? viewModel.searchResultStarredCount : viewModel.totalStarredCount,
            currentFilter: viewModel.uiState.currentFilter,
            showAllArticles: false, // iPhone doesn't track selection visually
            onUnread: {
                viewModel.updateFilter(.unread)
                showAllArticles = true
            },
            onStarred: {
                viewModel.updateFilter(.starred)
                showAllArticles = true
            }
        )
    }

    // MARK: - Feeds & Folders Section

    @ViewBuilder
    private var feedsSection: some View {
        let folders = viewModel.visibleFolders
        let loose = viewModel.feedsWithoutFolder

        if !folders.isEmpty {
            MistGroupLabel(String(localized: "Folders")) { syncingIndicator }
            MistGroup {
                ForEach(Array(folders.enumerated()), id: \.element.id) { index, folder in
                    FolderRowView(
                        folder: folder,
                        feeds: viewModel.feeds(inFolder: folder.id),
                        unreadCount: viewModel.displayCount(forFolder: folder.id),
                        isSearching: viewModel.isSearching,
                        getDisplayCountForFeed: { feed in viewModel.displayCount(for: feed) },
                        isExpanded: Binding(
                            get: { expandedFolders.contains(folder.id) },
                            set: { isExpanded in
                                if isExpanded {
                                    expandedFolders.insert(folder.id)
                                } else {
                                    expandedFolders.remove(folder.id)
                                }
                            }
                        ),
                        isSelected: false,
                        folderTapBehavior: FolderTapBehavior.from(viewModel.settings.folderTapBehavior),
                        onFolderTap: {
                            viewModel.selectFolder(folder)
                            selectedFolder = folder
                        },
                        onFeedSelect: { feed in
                            viewModel.selectFeed(feed)
                            selectedFeed = feed
                        },
                        onRenameFolder: { folderToRename = folder },
                        // Deleting a feed or a folder asks first.
                        onDeleteFolder: { pendingDeletion = .folder(folder) },
                        onDeleteFeed: { feed in pendingDeletion = .feed(feed) },
                        onRenameFeed: { feed in feedToRename = feed },
                        onMoveFeed: { feed in feedToMove = feed },
                        showsTopSeparator: index > 0
                    )
                }
            }
            .padding(.bottom, 26)
        }

        if !loose.isEmpty {
            MistGroupLabel(String(localized: "Feeds")) {
                if folders.isEmpty { syncingIndicator }
            }
            MistGroup {
                ForEach(Array(loose.enumerated()), id: \.element.id) { index, feed in
                    Button {
                        viewModel.selectFeed(feed)
                        selectedFeed = feed
                    } label: {
                        FeedRowView(
                            feed: feed,
                            displayCount: viewModel.displayCount(for: feed),
                            isSearching: viewModel.isSearching,
                            isSelected: false,
                            onDelete: { pendingDeletion = .feed(feed) },
                            onRename: { feedToRename = feed },
                            onMove: { feedToMove = feed },
                            showsTopSeparator: index > 0
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    /// "Syncing feeds…", to the right of the first group's label.
    @ViewBuilder
    private var syncingIndicator: some View {
        // With the large notice in view, this one is redundant.
        if (viewModel.isLoading || viewModel.isRefreshing) && !viewModel.showsSyncBanner {
            HStack(spacing: 5) {
                ProgressView().controlSize(.mini)
                Text("Syncing…")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(MistScheme.current(colorScheme).secondary)
            }
        }
    }
}

// MARK: - Add Feed Sheet

struct AddFeedSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var feedUrl = ""
    @State private var selectedFolderId: Int64?
    let folders: [NewsFolder]
    let onCreate: (String, Int64?) -> Void

    init(folders: [NewsFolder] = [], onCreate: @escaping (String, Int64?) -> Void) {
        self.folders = folders
        self.onCreate = onCreate
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Feed URL", text: $feedUrl)
                        .keyboardType(.URL)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                } header: {
                    Text("RSS Feed URL")
                } footer: {
                    Text("Enter the URL of an RSS or Atom feed")
                }

                if !folders.isEmpty {
                    Section {
                        Picker("Folder", selection: $selectedFolderId) {
                            Text("No folder").tag(nil as Int64?)
                            ForEach(folders, id: \.id) { folder in
                                Text(folder.name).tag(folder.id as Int64?)
                            }
                        }
                    } header: {
                        Text("Organization")
                    } footer: {
                        Text("Optionally add this feed to a folder")
                    }
                }
            }
            .navigationTitle("Add Feed")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add") {
                        onCreate(feedUrl, selectedFolderId)
                        dismiss()
                    }
                    .disabled(feedUrl.isEmpty)
                }
            }
        }
    }
}

// MARK: - Add Folder Sheet

struct AddFolderSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var folderName = ""
    let onCreate: (String) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Folder name", text: $folderName)
                        .autocorrectionDisabled()
                } header: {
                    Text("Name")
                } footer: {
                    Text("Enter a name for the new folder")
                }
            }
            .navigationTitle("New Folder")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Create") {
                        onCreate(folderName)
                        dismiss()
                    }
                    .disabled(folderName.isEmpty)
                }
            }
        }
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsFeedsView()
    }
    .environmentObject(ThemeManager())
}
