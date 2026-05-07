import SwiftUI
import ComposeApp

/// News view for iPad using NavigationSplitView for list-detail layout
/// Shows feeds list in sidebar and articles in detail pane
struct NewsSplitView: View {
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?

    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NewsViewModelWrapper()
    @State private var localSearchText = ""
    @State private var selectedFeed: NewsFeed?
    @State private var selectedArticle: NewsItem?
    @State private var showAddFeedSheet = false
    @State private var showAddFolderSheet = false
    @State private var showSettingsSheet = false
    @State private var showAllArticles = false
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var expandedFolders: Set<Int64> = []
    @State private var selectedFolder: NewsFolder?
    /// Feed ID to scroll to in sidebar — only set by arrow navigation
    @State private var scrollToFeedId: Int64?
    /// Tracks whether we already triggered the initial sync for this News session.
    /// Resets in onDisappear (when navigating out of News), so a sync only fires
    /// when entering News from elsewhere — not when returning from background
    /// (background→foreground does NOT trigger onDisappear, but DOES trigger onAppear).
    @State private var didTriggerInitialSync = false
    /// Sync local search text with ViewModel for global article search
    private func syncSearchQuery() {
        viewModel.updateSearchQuery(localSearchText)
    }

    /// Sync local SwiftUI state from Kotlin ViewModel's auto-selection
    private func syncSelectionFromViewModel() {
        guard let feed = viewModel.selectedFeed, selectedFeed == nil && !showAllArticles else { return }
        selectedFeed = feed
        showAllArticles = false
        if let folderId = feed.folderId as? Int64 {
            expandedFolders.insert(folderId)
        }
    }

    var body: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            // Sidebar: Feeds list
            sidebarContent
        } detail: {
            // Detail pane: Articles list or article detail
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        .onChange(of: viewModel.selectedFeed?.id) { _, _ in
            // Kotlin ViewModel auto-selects after sync — sync to local SwiftUI state
            syncSelectionFromViewModel()
        }
        .onChange(of: viewModel.isLoading) { _, isLoading in
            // After sync completes, if Kotlin didn't select any feed, fall back to Unread filter
            if !isLoading && viewModel.selectedFeed == nil && selectedFeed == nil && !showAllArticles && !viewModel.feeds.isEmpty {
                showAllArticles = true
                viewModel.updateFilter(.unread)
            }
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
            // Only trigger sync on real entry to News, not on background→foreground.
            if !didTriggerInitialSync {
                didTriggerInitialSync = true
                viewModel.onScreenResumed()
            }
            // Sync selection on re-entry (ViewModel is singleton, may already have a selection)
            syncSelectionFromViewModel()
        }
        .onDisappear {
            didTriggerInitialSync = false
        }
    }

    // MARK: - Sidebar Content

    private var sidebarContent: some View {
        ScrollViewReader { proxy in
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
            .listStyle(.sidebar)
            .scrollContentBackground(.hidden)
            .background(
                LinearGradient(
                    colors: themeManager.gradientColors,
                    startPoint: .top,
                    endPoint: .bottom
                )
                .ignoresSafeArea()
            )
            .refreshable {
                await viewModel.refresh()
            }
            .onChange(of: scrollToFeedId) { _, newId in
                if let feedId = newId {
                    withAnimation {
                        proxy.scrollTo("feed-\(feedId)", anchor: .center)
                    }
                    scrollToFeedId = nil
                }
            }
        }
        .navigationTitle("News")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $localSearchText, prompt: "Search")
        .toolbar { toolbarContent }
        .onChange(of: localSearchText) { _, newValue in
            syncSearchQuery()
        }
    }

    // MARK: - Quick Filters Section

    private var quickFiltersSection: some View {
        NewsQuickFiltersSection(
            showChevron: false,
            accentColor: themeManager.accentColor,
            totalUnreadCount: viewModel.isSearching ? viewModel.searchResultUnreadCount : viewModel.totalUnreadCount,
            totalStarredCount: viewModel.isSearching ? viewModel.searchResultStarredCount : viewModel.totalStarredCount,
            currentFilter: viewModel.uiState.currentFilter,
            showAllArticles: showAllArticles,
            onUnread: {
                selectedFeed = nil
                selectedArticle = nil
                showAllArticles = true
                viewModel.updateFilter(.unread)
            },
            onStarred: {
                selectedFeed = nil
                selectedArticle = nil
                showAllArticles = true
                viewModel.updateFilter(.starred)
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
                    isSelected: selectedFolder?.id == folder.id && !showAllArticles,
                    selectedFeed: showAllArticles ? nil : selectedFeed,
                    folderTapBehavior: FolderTapBehavior.from(viewModel.settings.folderTapBehavior),
                    onFolderTap: {
                        showAllArticles = false
                        selectedFeed = nil
                        selectedFolder = folder
                        selectedArticle = nil
                        viewModel.selectFolder(folder)
                    },
                    onFeedSelect: { feed in
                        showAllArticles = false
                        selectedFolder = nil
                        selectedFeed = feed
                        selectedArticle = nil
                        viewModel.selectFeed(feed)
                    },
                    onDeleteFolder: {
                        viewModel.deleteFolder(folderId: folder.id)
                    },
                    onDeleteFeed: { feed in
                        viewModel.deleteFeed(feedId: feed.id)
                    }
                )
            }

            // Feeds without folder
            ForEach(viewModel.feedsWithoutFolder, id: \.id) { feed in
                Button {
                    showAllArticles = false
                    selectedFolder = nil
                    selectedFeed = feed
                    selectedArticle = nil
                    viewModel.selectFeed(feed)
                } label: {
                    FeedRowView(
                        feed: feed,
                        displayCount: viewModel.displayCount(for: feed),
                        isSearching: viewModel.isSearching,
                        isSelected: selectedFeed?.id == feed.id && !showAllArticles,
                        onDelete: {
                            viewModel.deleteFeed(feedId: feed.id)
                        }
                    )
                }
                .buttonStyle(.plain)
                .id("feed-\(feed.id)")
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

    // MARK: - Detail Content

    @ViewBuilder
    private var detailContent: some View {
        if showAllArticles || selectedFeed != nil || selectedFolder != nil {
            NavigationStack {
                NewsArticlesView(
                    feed: selectedFeed,
                    folder: selectedFolder,
                    viewModel: viewModel,
                    selectedArticle: $selectedArticle,
                    onFeedChange: { newFeed in
                        selectedFeed = newFeed
                        selectedFolder = nil
                        selectedArticle = nil
                        viewModel.selectFeed(newFeed)
                        // Auto-expand parent folder in sidebar
                        if let folderId = newFeed.folderId?.int64Value {
                            expandedFolders.insert(folderId)
                        }
                        // Trigger sidebar scroll (only for arrow navigation)
                        scrollToFeedId = newFeed.id
                    }
                )
            }
        } else {
            ContentUnavailableView(
                "Select a Feed",
                systemImage: "newspaper",
                description: Text("Choose a feed or folder from the sidebar to view articles")
            )
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        // Back arrow on the left (matching Deck pattern)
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

        // Toolbar buttons on the right (matching Deck pattern)
        ToolbarItemGroup(placement: .topBarTrailing) {
            // Add feed/folder menu
            NewsAddMenu(
                onAddFeed: { showAddFeedSheet = true },
                onAddFolder: { showAddFolderSheet = true }
            )

            // Settings button
            Button {
                showSettingsSheet = true
            } label: {
                Image(systemName: "gearshape")
            }
        }
    }
}

// MARK: - Previews

#Preview("iPad") {
    NewsSplitView()
        .previewDevice("iPad Pro (12.9-inch) (6th generation)")
        .environmentObject(ThemeManager())
}

#Preview("iPad Landscape") {
    NewsSplitView()
        .previewDevice("iPad Pro (12.9-inch) (6th generation)")
        .previewInterfaceOrientation(.landscapeLeft)
        .environmentObject(ThemeManager())
}
