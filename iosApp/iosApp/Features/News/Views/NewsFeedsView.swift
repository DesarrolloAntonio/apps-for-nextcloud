import SwiftUI
import ComposeApp

/// Main feeds list view for News (iPhone) - displays RSS feeds and folders
struct NewsFeedsView: View {
    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NewsViewModelWrapper()
    @State private var localSearchText = ""
    @State private var selectedFeed: NewsFeed?
    @State private var selectedFolder: NewsFolder?
    @State private var showAddFeedSheet = false
    @State private var showAddFolderSheet = false
    @State private var showSettingsSheet = false
    @State private var showAllArticles = false
    @State private var expandedFolders: Set<Int64> = []

    /// IOS-15: borrar un feed o una carpeta de News es **irreversible** —se van sus artículos— y no
    /// pedía ninguna confirmación: un roce en el menú contextual y adiós. Android sí confirma.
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
                // Sí se puede deshacer: te vuelves a suscribir con la misma URL. Es el texto que
                // ya usan Android y el iPad.
                return "\"\(name)\" and its articles will be removed from the server. " +
                    "You can subscribe again with the same URL."
            case .folder:
                return "\"\(name)\" will be deleted. Its feeds move to the top level. " +
                    "This can't be undone."
            }
        }
    }

    @State private var pendingDeletion: PendingDeletion?
    @State private var feedToRename: NewsFeed?
    @State private var feedToMove: NewsFeed?

    /// Sync local search text with ViewModel for global article search
    private func syncSearchQuery() {
        viewModel.updateSearchQuery(localSearchText)
    }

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
                FeedRenameSheet(
                    feed: feed,
                    onCancel: { feedToRename = nil },
                    onConfirm: { nuevo in
                        viewModel.renameFeed(feedId: feed.id, newTitle: nuevo)
                        feedToRename = nil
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
        List {
            if viewModel.isLoading && viewModel.feeds.isEmpty {
                NewsLoadingView(initialSyncProgress: viewModel.initialSyncProgress)
                    .frame(maxWidth: .infinity)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
            } else if viewModel.feeds.isEmpty {
                NewsEmptyStateView(accentColor: themeManager.accentColor) {
                    showAddFeedSheet = true
                }
                .listRowBackground(Color.clear)
                .listRowSeparator(.hidden)
            } else {
                quickFiltersSection
                feedsSection
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(NewsBackgroundGradient(colors: themeManager.gradientColors))
        .navigationTitle("News")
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
            }
        }
        .searchable(text: $localSearchText, prompt: "Search all articles...")
        .onChange(of: localSearchText) { _, newValue in
            syncSearchQuery()
        }
        .refreshable {
            await viewModel.refresh()
        }
        .navigationDestination(isPresented: $showAllArticles) {
            NewsArticlesViewLocal(feed: nil, viewModel: viewModel)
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
            showChevron: true,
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

    private var feedsSection: some View {
        Section {
            // Folders with their nested feeds
            ForEach(viewModel.visibleFolders, id: \.id) { folder in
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
                    // IOS-15: borrar un feed o una carpeta es irreversible y no pedía nada.
                    onDeleteFolder: { pendingDeletion = .folder(folder) },
                    onDeleteFeed: { feed in pendingDeletion = .feed(feed) },
                    onRenameFeed: { feed in feedToRename = feed },
                    onMoveFeed: { feed in feedToMove = feed }
                )
            }

            // Feeds without folder
            ForEach(viewModel.feedsWithoutFolder, id: \.id) { feed in
                Button {
                    viewModel.selectFeed(feed)
                    selectedFeed = feed
                } label: {
                    HStack {
                        FeedRowView(
                            feed: feed,
                            displayCount: viewModel.displayCount(for: feed),
                            isSearching: viewModel.isSearching,
                            isSelected: false,
                            onDelete: { pendingDeletion = .feed(feed) },
                            onRename: { feedToRename = feed },
                            onMove: { feedToMove = feed }
                        )

                        // Chevron for navigation on iPhone
                        Image(systemName: "chevron.right")
                            .font(.caption)
                            .foregroundStyle(.tertiary)
                            .padding(.trailing, 8)
                    }
                }
                .buttonStyle(.plain)
            }
        } header: {
            HStack(spacing: 6) {
                Text((viewModel.isLoading || viewModel.isRefreshing) ? "Syncing feeds…" : "Feeds")
                if viewModel.isLoading || viewModel.isRefreshing {
                    ProgressView()
                        .controlSize(.mini)
                }
            }
        }
        .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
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
