import SwiftUI
import ComposeApp

/// What the pane next to the sidebar shows. With ids and not with what they are of: a feed can be renamed while it is
/// open, and the ViewModel has it as it is now.
private enum NewsPlace: Equatable {
    /// Every article of the account, with the filter of the ViewModel.
    case account
    case feed(Int64)
    case folder(Int64)
}

/// News view for iPad using NavigationSplitView for list-detail layout
/// Shows feeds list in sidebar and articles in detail pane
struct NewsSplitView: View {
    @Environment(\.colorScheme) private var colorScheme
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?

    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NewsViewModelWrapper()
    /// `nil` until something is chosen, here or by the ViewModel when the first load ends.
    @State private var place: NewsPlace?
    @State private var selectedArticle: NewsItem?
    @State private var showAddFeedSheet = false
    @State private var showAddFolderSheet = false
    @State private var showSettingsSheet = false
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var expandedFolders: Set<Int64> = []
    /// Feed ID to scroll to in sidebar — only set by arrow navigation
    @State private var scrollToFeedId: Int64?
    @State private var feedToRename: NewsFeed?
    @State private var folderToRename: NewsFolder?
    @State private var feedToMove: NewsFeed?
    /// Unsubscribing removes the feed's articles, so it asks first, as on iPhone and Android.
    @State private var feedToUnsubscribe: NewsFeed?
    /// Deleting a folder cannot be undone, so it asks too.
    @State private var folderToDelete: NewsFolder?

    // MARK: - Going somewhere

    private func show(_ feed: NewsFeed) {
        selectedArticle = nil
        place = .feed(feed.id)
        viewModel.selectFeed(feed)
    }

    private func show(_ folder: NewsFolder) {
        selectedArticle = nil
        place = .folder(folder.id)
        viewModel.selectFolder(folder)
    }

    private func showWholeAccount(_ filter: NewsFilter) {
        selectedArticle = nil
        place = .account
        viewModel.updateFilter(filter)
    }

    /// The ViewModel opens a feed by itself when the first load ends, and may have one from the last time.
    private func followViewModel() {
        guard let feed = viewModel.selectedFeed, place != .feed(feed.id) else { return }
        place = .feed(feed.id)
        if let folderId = feed.folderId?.int64Value {
            expandedFolders.insert(folderId)
        }
    }

    private var openFeed: NewsFeed? {
        guard case .feed(let id) = place else { return nil }
        return viewModel.feeds.first { $0.id == id }
    }

    /// What was open is gone: unsubscribed or deleted here, or on another device.
    private func close() {
        place = nil
        selectedArticle = nil
    }

    /// The two panes, and what moves them.
    private var panes: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            // Sidebar: Feeds list
            sidebarContent
        } detail: {
            // Detail pane: Articles list or article detail
            detailContent
        }
        .navigationSplitViewStyle(.balanced)
        // One background for all panes: one per pane shows a cut at the separator.
        .mistSharedCanvas(tint: nil)
        .onChange(of: viewModel.selectedFeed?.id) { _, _ in followViewModel() }
        .onChange(of: viewModel.feeds.map(\.id)) { _, ids in
            if case .feed(let id) = place, !ids.contains(id) { close() }
        }
        .onChange(of: viewModel.folders.map(\.id)) { _, ids in
            if case .folder(let id) = place, !ids.contains(id) { close() }
        }
        // `initial`: the feeds may already be loaded from the last time News was open.
        .onChange(of: viewModel.isLoading, initial: true) { _, isLoading in
            // After sync completes, if Kotlin didn't select any feed, fall back to Unread filter. Not over an open
            // folder: adding a feed also ends a load.
            if !isLoading && viewModel.selectedFeed == nil && place == nil && !viewModel.feeds.isEmpty {
                showWholeAccount(.unread)
            }
        }
        .onChange(of: place) { _, place in
            viewModel.setArticlesPaneVisible(place == .account)
        }
        .onAppear {
            viewModel.onScreenResumed()
            followViewModel()
        }
        .onDisappear { viewModel.setArticlesPaneVisible(false) }
    }

    var body: some View {
        panes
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
        .alert(
            "Unsubscribe?",
            isPresented: Binding(
                get: { feedToUnsubscribe != nil },
                set: { if !$0 { feedToUnsubscribe = nil } }
            ),
            presenting: feedToUnsubscribe
        ) { feed in
            Button("Cancel", role: .cancel) { feedToUnsubscribe = nil }
            Button("Unsubscribe", role: .destructive) {
                viewModel.deleteFeed(feedId: feed.id)
                feedToUnsubscribe = nil
            }
        } message: { feed in
            Text(
                String(localized: """
                    "\(feed.title)" and its articles will be removed from the server. \
                    You can subscribe again with the same URL.
                    """)
            )
        }
        .alert(
            "Delete folder?",
            isPresented: Binding(
                get: { folderToDelete != nil },
                set: { if !$0 { folderToDelete = nil } }
            ),
            presenting: folderToDelete
        ) { folder in
            Button("Cancel", role: .cancel) { folderToDelete = nil }
            Button("Delete", role: .destructive) {
                viewModel.deleteFolder(folderId: folder.id)
                folderToDelete = nil
            }
        } message: { folder in
            Text("\"\(folder.name)\" will be deleted. Its feeds move to the top level. This can't be undone.")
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
    }

    // MARK: - Sidebar Content

    private var sidebarContent: some View {
        ScrollViewReader { proxy in
            // Same glass groups as the iPhone. See `NewsFeedsView.feedsContent`.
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
            // No background of its own (like Deck). The system sidebar is glass and what is behind it shows
            // through; an opaque background here would cover it.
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
        .searchable(text: $viewModel.searchQuery, prompt: "Search")
        .toolbar { toolbarContent }
    }

    // MARK: - Quick Filters Section

    private var quickFiltersSection: some View {
        NewsQuickFiltersSection(
            accentColor: themeManager.accentColor,
            totalUnreadCount: viewModel.isSearching ? viewModel.searchResultUnreadCount : viewModel.totalUnreadCount,
            totalStarredCount: viewModel.isSearching ? viewModel.searchResultStarredCount : viewModel.totalStarredCount,
            currentFilter: viewModel.uiState.currentFilter,
            showAllArticles: place == .account,
            onUnread: { showWholeAccount(.unread) },
            onStarred: { showWholeAccount(.starred) }
        )
    }

    // MARK: - Feeds & Folders Section

    @ViewBuilder
    private var feedsSection: some View {
        let folders = viewModel.visibleFolders
        let loose = Array(viewModel.uiState.looseFeeds)
        let openFeed = self.openFeed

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
                        isSelected: place == .folder(folder.id),
                        selectedFeed: openFeed,
                        folderTapBehavior: FolderTapBehavior.from(viewModel.settings.folderTapBehavior),
                        onFolderTap: { show(folder) },
                        onFeedSelect: { feed in show(feed) },
                        onRenameFolder: { folderToRename = folder },
                        onDeleteFolder: { folderToDelete = folder },
                        onDeleteFeed: { feed in
                            feedToUnsubscribe = feed
                        },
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
                        show(feed)
                    } label: {
                        FeedRowView(
                            feed: feed,
                            displayCount: viewModel.displayCount(for: feed),
                            isSearching: viewModel.isSearching,
                            isSelected: place == .feed(feed.id),
                            onDelete: { feedToUnsubscribe = feed },
                            onRename: { feedToRename = feed },
                            onMove: { feedToMove = feed },
                            showsTopSeparator: index > 0
                        )
                    }
                    .buttonStyle(.plain)
                    .id("feed-\(feed.id)")
                }
            }
        }
    }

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

    // MARK: - Detail Content

    @ViewBuilder
    private var detailContent: some View {
        if place != nil {
            NavigationStack {
                NewsArticlesView(
                    viewModel: viewModel,
                    selectedArticle: $selectedArticle,
                    onFeedChange: { newFeed in
                        show(newFeed)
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
            // No background of its own: the pane would stay system white while the feeds download, with no
            // sign that it is loading.
            Group {
                if viewModel.isLoading || viewModel.initialSyncProgress != nil || viewModel.phase == .loading {
                    NewsLoadingView(initialSyncProgress: viewModel.initialSyncProgress)
                } else {
                    ContentUnavailableView(
                        "Select a Feed",
                        systemImage: "newspaper",
                        description: Text("Choose a feed or folder from the sidebar to view articles")
                    )
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background { MistBackground(spansSplitView: true) }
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
            .accessibilityLabel("News Settings")
        }
    }
}

// MARK: - Previews

#Preview("iPad") {
    NewsSplitView()
        .environmentObject(ThemeManager())
}

#Preview("iPad Landscape", traits: .landscapeLeft) {
    NewsSplitView()
        .environmentObject(ThemeManager())
}
