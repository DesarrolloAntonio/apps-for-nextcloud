import SwiftUI
import ComposeApp

/// News view for iPad using NavigationSplitView for list-detail layout
/// Shows feeds list in sidebar and articles in detail pane
struct NewsSplitView: View {
    /// Optional callback to dismiss and return to Home (for iPad)
    var onDismiss: (() -> Void)?

    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NewsViewModelWrapper()
    @State private var searchText = ""
    @State private var selectedFeed: NewsFeed?
    @State private var selectedArticle: NewsItem?
    @State private var showAddFeedSheet = false
    @State private var showAddFolderSheet = false
    @State private var showSettingsSheet = false
    @State private var showAllArticles = false
    @State private var columnVisibility: NavigationSplitViewVisibility = .all
    @State private var expandedFolders: Set<Int64> = []
    @State private var selectedFolder: NewsFolder?

    /// First feed for auto-selection
    private var firstFeed: NewsFeed? {
        viewModel.filteredFeeds.first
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
        .onChange(of: viewModel.isLoading) { _, isLoading in
            // Auto-select first feed when feeds finish loading
            if !isLoading && selectedFeed == nil && !showAllArticles && !viewModel.feeds.isEmpty {
                selectedFeed = viewModel.feeds.first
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
            NewsSettingsSheet()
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
        List {
            if viewModel.isLoading && viewModel.feeds.isEmpty {
                loadingView
                    .frame(maxWidth: .infinity)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
            } else if viewModel.feeds.isEmpty {
                emptyStateView
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
            } else {
                quickFiltersSection
                feedsSection
            }
        }
        .listStyle(.sidebar)
        .scrollContentBackground(.hidden)
        .background(backgroundGradient)
        .refreshable {
            viewModel.refresh()
        }
        .navigationTitle("News")
        .navigationBarTitleDisplayMode(.large)
        .searchable(text: $searchText, prompt: "Search feeds")
        .toolbar { toolbarContent }
        .onChange(of: searchText) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
    }

    // MARK: - Quick Filters Section

    private var quickFiltersSection: some View {
        Section {
            // All Articles row (like Upcoming Cards in Deck)
            Button {
                selectedFeed = nil
                selectedArticle = nil
                showAllArticles = true
                viewModel.updateFilter(.all)
                viewModel.clearSelection()
            } label: {
                allArticlesRow(isSelected: showAllArticles && viewModel.uiState.currentFilter == .all)
            }
            .buttonStyle(.plain)

            // Unread filter
            Button {
                selectedFeed = nil
                selectedArticle = nil
                showAllArticles = true
                viewModel.updateFilter(.unread)
            } label: {
                filterRow(
                    title: "Unread",
                    icon: "circle.fill",
                    iconColor: .accentColor,
                    count: viewModel.totalUnreadCount,
                    isSelected: showAllArticles && viewModel.uiState.currentFilter == .unread
                )
            }
            .buttonStyle(.plain)

            // Starred filter
            Button {
                selectedFeed = nil
                selectedArticle = nil
                showAllArticles = true
                viewModel.updateFilter(.starred)
            } label: {
                filterRow(
                    title: "Starred",
                    icon: "star.fill",
                    iconColor: .yellow,
                    count: viewModel.totalStarredCount,
                    isSelected: showAllArticles && viewModel.uiState.currentFilter == .starred
                )
            }
            .buttonStyle(.plain)
        }
        .listRowInsets(EdgeInsets(top: 4, leading: 8, bottom: 4, trailing: 8))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
    }

    private func allArticlesRow(isSelected: Bool) -> some View {
        HStack(spacing: 12) {
            Image(systemName: "newspaper.fill")
                .font(.title3)
                .foregroundStyle(.white)

            VStack(alignment: .leading, spacing: 2) {
                Text("All Articles")
                    .font(.headline)
                    .foregroundStyle(.white)

                Text("View all your feeds")
                    .font(.caption)
                    .foregroundStyle(.white.opacity(0.8))
            }

            Spacer()
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(themeManager.accentColor)
                .overlay(
                    RoundedRectangle(cornerRadius: 12)
                        .stroke(isSelected ? Color.white : Color.clear, lineWidth: 3)
                )
        )
    }

    private func filterRow(
        title: String,
        icon: String,
        iconColor: Color,
        count: Int,
        isSelected: Bool
    ) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.title2)
                .foregroundStyle(iconColor)
                .frame(width: 32)

            Text(title)
                .font(.body)
                .foregroundStyle(.primary)

            Spacer()

            if count > 0 {
                Text("\(count)")
                    .font(.body)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 8)
        .padding(.horizontal, 8)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(isSelected ? iconColor.opacity(0.15) : Color(.systemBackground))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(isSelected ? iconColor : Color.clear, lineWidth: 2)
        )
    }

    // MARK: - Feeds & Folders Section

    private var feedsSection: some View {
        Section("Feeds") {
            // Folders with their nested feeds
            ForEach(viewModel.folders, id: \.id) { folder in
                FolderRowView(
                    folder: folder,
                    feeds: viewModel.feeds(inFolder: folder.id),
                    unreadCount: viewModel.unreadCount(forFolder: folder.id),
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
                        isSelected: selectedFeed?.id == feed.id && !showAllArticles,
                        onDelete: {
                            viewModel.deleteFeed(feedId: feed.id)
                        }
                    )
                }
                .buttonStyle(.plain)
            }
        }
        .listRowInsets(EdgeInsets(top: 4, leading: 8, bottom: 4, trailing: 8))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
    }

    // MARK: - Detail Content

    @ViewBuilder
    private var detailContent: some View {
        if showAllArticles || selectedFeed != nil || selectedFolder != nil {
            NavigationStack {
                ArticlesListView(
                    viewModel: viewModel,
                    feedTitle: selectedFeed?.title ?? selectedFolder?.name ?? filterTitle,
                    selectedArticle: $selectedArticle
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

    private var filterTitle: String {
        switch viewModel.uiState.currentFilter {
        case .all: return "All Articles"
        case .unread: return "Unread"
        case .starred: return "Starred"
        default: return "Articles"
        }
    }

    // MARK: - Background

    private var backgroundGradient: some View {
        LinearGradient(
            colors: themeManager.gradientColors,
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    // MARK: - Loading & Empty States

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
                .scaleEffect(1.2)
            Text("Loading feeds...")
                .foregroundStyle(.secondary)
        }
    }

    private var emptyStateView: some View {
        ContentUnavailableView {
            Label("No Feeds", systemImage: "newspaper")
        } description: {
            Text("Add your first RSS feed to get started")
        } actions: {
            Button {
                showAddFeedSheet = true
            } label: {
                Text("Add Feed")
            }
            .buttonStyle(.borderedProminent)
            .tint(themeManager.accentColor)
        }
    }

    // MARK: - Toolbar

    @ToolbarContentBuilder
    private var toolbarContent: some ToolbarContent {
        // Back arrow on the left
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

        // Toolbar buttons on the right
        ToolbarItemGroup(placement: .topBarTrailing) {
            // Refresh button
            Button {
                viewModel.refresh()
            } label: {
                Image(systemName: "arrow.clockwise")
            }
            .disabled(viewModel.isRefreshing)

            // Add menu (feed or folder)
            Menu {
                Button {
                    showAddFeedSheet = true
                } label: {
                    SwiftUI.Label("Add Feed", systemImage: "plus.circle")
                }

                Button {
                    showAddFolderSheet = true
                } label: {
                    SwiftUI.Label("New Folder", systemImage: "folder.badge.plus")
                }
            } label: {
                Image(systemName: "plus")
            }

            // Settings button
            Button {
                showSettingsSheet = true
            } label: {
                Image(systemName: "gearshape")
            }
        }
    }
}

// MARK: - Articles List View (for detail pane)

struct ArticlesListView: View {
    @ObservedObject var viewModel: NewsViewModelWrapper
    let feedTitle: String
    @Binding var selectedArticle: NewsItem?

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.items.isEmpty {
                VStack(spacing: 16) {
                    ProgressView()
                    Text("Loading articles...")
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if viewModel.items.isEmpty {
                ContentUnavailableView(
                    "No Articles",
                    systemImage: "doc.text",
                    description: Text("No articles found")
                )
            } else {
                List(viewModel.items, id: \.id, selection: Binding(
                    get: { selectedArticle?.id },
                    set: { newId in
                        selectedArticle = viewModel.items.first { $0.id == newId }
                    }
                )) { article in
                    ArticleRowView(article: article) {
                        selectedArticle = article
                    }
                    .tag(article.id)
                    .swipeActions(edge: .leading, allowsFullSwipe: true) {
                        Button {
                            viewModel.toggleItemRead(itemId: article.id, isCurrentlyRead: !article.unread)
                        } label: {
                            Label(
                                article.unread ? "Read" : "Unread",
                                systemImage: article.unread ? "envelope.open" : "envelope.badge"
                            )
                        }
                        .tint(.blue)
                    }
                    .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                        Button {
                            viewModel.toggleItemStarred(itemId: article.id, isCurrentlyStarred: article.starred)
                        } label: {
                            Label(
                                article.starred ? "Unstar" : "Star",
                                systemImage: article.starred ? "star.slash" : "star"
                            )
                        }
                        .tint(.yellow)
                    }
                }
                .listStyle(.plain)
            }
        }
        .navigationTitle(feedTitle)
        .navigationBarTitleDisplayMode(.inline)
        .refreshable {
            viewModel.refresh()
        }
        .navigationDestination(item: $selectedArticle) { article in
            NewsArticleDetailView(article: article, viewModel: viewModel)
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
