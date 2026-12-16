import SwiftUI
import ComposeApp

/// Sort options for articles
enum ArticleSortOption: String, CaseIterable {
    case newest = "Newest First"
    case oldest = "Oldest First"

    init(_ kotlin: KotlinSortOption) {
        self = kotlin == .oldestFirst ? .oldest : .newest
    }

    var kotlinValue: KotlinSortOption {
        switch self {
        case .newest: return .newestFirst
        case .oldest: return .oldestFirst
        }
    }
}

/// Filter options for articles with display properties
enum ArticleFilterOption: String, CaseIterable {
    case all = "All"
    case unread = "Unread"
    case starred = "Starred"

    var symbol: String {
        switch self {
        case .all: return "tray.full"
        case .unread: return "envelope.badge"
        case .starred: return "star"
        }
    }

    var index: Int { Self.allCases.firstIndex(of: self) ?? 0 }

    init(_ kotlin: NewsFilter) {
        switch kotlin {
        case .unread: self = .unread
        case .starred: self = .starred
        default: self = .all
        }
    }

    var kotlinValue: NewsFilter {
        switch self {
        case .all: return .all
        case .unread: return .unread
        case .starred: return .starred
        }
    }
}

// MARK: - Glass Segmented Filter Bar

struct GlassSegmentedFilterBar<TabItemView: View>: UIViewRepresentable {
    var size: CGSize
    var activeTint: Color = .primary
    var inactiveTint: Color = .primary.opacity(0.45)
    var barTint: Color = .gray.opacity(0.2)
    @Binding var activeFilter: ArticleFilterOption
    @ViewBuilder var tabItemView: (ArticleFilterOption) -> TabItemView

    func makeCoordinator() -> Coordinator { Coordinator(parent: self) }

    func makeUIView(context: Context) -> UISegmentedControl {
        let items = ArticleFilterOption.allCases.map(\.rawValue)
        let control = UISegmentedControl(items: items)
        control.selectedSegmentIndex = activeFilter.index

        for (index, filter) in ArticleFilterOption.allCases.enumerated() {
            let renderer = ImageRenderer(content: tabItemView(filter))
            renderer.scale = 2
            control.setImage(renderer.uiImage, forSegmentAt: index)
        }

        DispatchQueue.main.async {
            control.subviews.forEach { view in
                if view is UIImageView, view != control.subviews.last {
                    view.alpha = 0
                }
            }
        }

        control.selectedSegmentTintColor = UIColor(barTint)
        control.setTitleTextAttributes([.foregroundColor: UIColor(activeTint)], for: .selected)
        control.setTitleTextAttributes([.foregroundColor: UIColor(inactiveTint)], for: .normal)
        control.addTarget(context.coordinator, action: #selector(Coordinator.filterSelected(_:)), for: .valueChanged)
        return control
    }

    func updateUIView(_ uiView: UISegmentedControl, context: Context) {
        // The binding depends on the feed or folder of the list, and on iPad the list changes without being recreated.
        context.coordinator.parent = self
        uiView.selectedSegmentIndex = activeFilter.index
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: UISegmentedControl, context: Context) -> CGSize? {
        size
    }

    final class Coordinator: NSObject {
        var parent: GlassSegmentedFilterBar
        init(parent: GlassSegmentedFilterBar) { self.parent = parent }

        @objc func filterSelected(_ control: UISegmentedControl) {
            let newFilter = ArticleFilterOption.allCases[control.selectedSegmentIndex]
            // Defer state update to allow UIKit animation to complete
            DispatchQueue.main.async { [weak self] in
                self?.parent.activeFilter = newFilter
            }
        }
    }
}

/// Articles list view - displays news items from a feed, folder, or filter
struct NewsArticlesView: View {
    let feed: NewsFeed?
    let folder: NewsFolder?
    @ObservedObject var viewModel: NewsViewModelWrapper
    @Binding var selectedArticle: NewsItem?
    /// The filter inside a feed or a folder, which is applied here. The list of the whole account uses the one of the
    /// ViewModel: see `activeFilter`.
    @State private var localFilter: ArticleFilterOption = .all
    /// It starts as the News settings say, and the sort menu changes it only here.
    @State private var sortOption: ArticleSortOption
    @State private var showMarkAllReadAlert = false
    @State private var displayedItems: [NewsItem] = []

    // Sticky filter: IDs captured when filter was applied (items stay visible until refresh)
    @State private var stickyUnreadIds: Set<Int64> = []
    @State private var stickyStarredIds: Set<Int64> = []

    // Mark as read on scroll. Each row reports its minY in the List's named coordinate space; which articles have been
    // left behind is decided by `ScrolledPastArticles`, shared with Android.
    @State private var scrolledPast = ScrolledPastArticles()
    @State private var rowMinYs: [Int64: CGFloat] = [:]
    @State private var lastScrollAt: Date = .distantPast
    @State private var markAsReadTimer: Timer? = nil
    @State private var isViewingDetail: Bool = false  // Pause tracking while in article detail
    /// Ignore transient geometry reports right after the list changes: the scroll-to-top animation makes rows of the
    /// new list cross the screen, and they would count as seen and left behind.
    @State private var ignoreGeometryUntil: Date = .distantPast

    /// The filter the `sticky` set was last seeded for.
    ///
    /// `.task(id:)` also runs every time the view reappears, not only when the id changes. Without this,
    /// coming back from the detail view would re-seed the sticky set without the article that has just
    /// been read, and that article would vanish from the list.
    @State private var seededFilter: ArticleFilterOption?

    // Scroll position management - ID for scrolling to top
    @Namespace private var topID

    /// Callback to navigate to a different feed (arrow navigation)
    var onFeedChange: ((NewsFeed) -> Void)?

    init(feed: NewsFeed? = nil, folder: NewsFolder? = nil, viewModel: NewsViewModelWrapper, selectedArticle: Binding<NewsItem?>, onFeedChange: ((NewsFeed) -> Void)? = nil) {
        self.feed = feed
        self.folder = folder
        self.viewModel = viewModel
        self._selectedArticle = selectedArticle
        self.onFeedChange = onFeedChange
        self._sortOption = State(initialValue: ArticleSortOption(viewModel.settings.sortOption))
    }

    /// No feed and no folder: the list of the whole account.
    private var isWholeAccount: Bool { feed == nil && folder == nil }

    /// The filter of the chips. Over the whole account it is the ViewModel's, which loads what each one needs and keeps
    /// on the list what has just been read. A feed or a folder are loaded in full, and filtered here.
    private var activeFilter: ArticleFilterOption {
        isWholeAccount ? ArticleFilterOption(viewModel.uiState.currentFilter) : localFilter
    }

    private var filterSelection: Binding<ArticleFilterOption> {
        Binding(
            get: { activeFilter },
            set: { newFilter in
                if isWholeAccount {
                    viewModel.updateFilter(newFilter.kotlinValue)
                } else {
                    localFilter = newFilter
                }
            }
        )
    }

    /// "Starred" and a search have no feed or folder, but they do not show the whole account either.
    private var showsPartOfAccount: Bool {
        isWholeAccount && (activeFilter == .starred || viewModel.isSearching)
    }

    var title: String {
        feed?.title ?? folder?.name ?? "Articles"
    }

    /// Human-readable scope for the "Mark all as read" confirmation. It has to be truthful: see `markAllRead`.
    private var markAllReadScope: String {
        if let feed = feed {
            return "\"\(feed.title)\""
        } else if let folder = folder {
            return "\"\(folder.name)\""
        } else if showsPartOfAccount {
            return "this list"
        } else {
            return "all feeds"
        }
    }

    /// A feed, a folder or the list on screen. Only when that list is the whole account does it cut by id over
    /// everything, which cannot be undone.
    private func markAllRead() {
        if let feed = feed {
            viewModel.markFeedRead(feedId: feed.id)
        } else if let folder = folder {
            viewModel.markFolderRead(folderId: folder.id)
        } else if showsPartOfAccount {
            viewModel.markListedRead()
        } else {
            viewModel.markAllRead()
        }
    }

    /// Folder name lookup: folderId → folder name (lowercased for sorting)
    private var folderNameMap: [Int64: String] {
        Dictionary(uniqueKeysWithValues: viewModel.folders.map { ($0.id, $0.name.lowercased()) })
    }

    /// Feeds with unread articles (plus the current feed so arrows stay enabled),
    /// sorted matching sidebar visual order:
    /// root feeds (no folder) first by title, then folder feeds grouped by folder NAME (alphabetical)
    private var sortedFeeds: [NewsFeed] {
        let nameMap = folderNameMap
        let currentFeedId = feed?.id
        return viewModel.feeds
            .filter { $0.unreadCount > 0 || $0.id == currentFeedId }
            .sorted {
                let aIsRoot = $0.folderId?.int64Value == nil || $0.folderId?.int64Value == 0
                let bIsRoot = $1.folderId?.int64Value == nil || $1.folderId?.int64Value == 0
                if aIsRoot != bIsRoot { return aIsRoot }
                let aFolderName = nameMap[$0.folderId?.int64Value ?? 0] ?? ""
                let bFolderName = nameMap[$1.folderId?.int64Value ?? 0] ?? ""
                if aFolderName != bFolderName { return aFolderName < bFolderName }
                return $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending
            }
    }

    /// Previous feed (nil if current is first or not viewing a feed)
    private var previousFeed: NewsFeed? {
        guard let feed = feed else { return nil }
        let feeds = sortedFeeds
        guard let index = feeds.firstIndex(where: { $0.id == feed.id }), index > 0 else { return nil }
        return feeds[index - 1]
    }

    /// Next feed (nil if current is last or not viewing a feed)
    private var nextFeed: NewsFeed? {
        guard let feed = feed else { return nil }
        let feeds = sortedFeeds
        guard let index = feeds.firstIndex(where: { $0.id == feed.id }), index < feeds.count - 1 else { return nil }
        return feeds[index + 1]
    }

    /// Unread count computed from actual loaded items (reactive, updates on mark as read)
    private var currentUnreadCount: Int {
        viewModel.items.filter { $0.unread }.count
    }

    /// Recomputes the list, first keeping whatever is being viewed and still unread.
    ///
    /// Seeding the `sticky` set only when the filter changes is not enough: on moving to another feed with the filter
    /// set there are no articles loaded yet, so the set would stay empty and opening an article would remove it from
    /// the list, which would shift under the finger.
    private func refreshDisplayedItems() {
        if !isWholeAccount && localFilter == .unread {
            stickyUnreadIds.formUnion(viewModel.items.filter { $0.unread }.map { $0.id })
        }
        displayedItems = computeDisplayedItems()
    }

    private func computeDisplayedItems() -> [NewsItem] {
        let items = viewModel.items

        // Filter using sticky IDs (items stay visible until refresh)
        let filtered: [NewsItem]
        if isWholeAccount {
            // Already filtered by the ViewModel.
            filtered = items
        } else {
            switch localFilter {
            case .all:
                filtered = items
            case .unread:
                // Show items that are unread OR were unread when filter was applied
                filtered = items.filter { $0.unread || stickyUnreadIds.contains($0.id) }
            case .starred:
                // Show items that are starred OR were starred when filter was applied
                filtered = items.filter { $0.starred || stickyStarredIds.contains($0.id) }
            }
        }

        // Sort
        switch sortOption {
        case .newest:
            return filtered.sorted { ($0.pubDate?.int64Value ?? 0) > ($1.pubDate?.int64Value ?? 0) }
        case .oldest:
            return filtered.sorted { ($0.pubDate?.int64Value ?? 0) < ($1.pubDate?.int64Value ?? 0) }
        }
    }

    /// Check if there are unread items (for mark all button)
    private var hasUnreadItems: Bool {
        viewModel.items.contains { $0.unread }
    }

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.items.isEmpty {
                loadingView
            } else if displayedItems.isEmpty {
                emptyStateView
            } else {
                articleListContent
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // The background goes here and not on the list: on the list alone, "Loading articles…" and
        // the empty state would show over the system white.
        .background { MistBackground(spansSplitView: true) }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            // Left-aligned title with unread count
            ToolbarItem(placement: .principal) {
                VStack(spacing: 1) {
                    Text(title)
                        .font(.headline)
                        .lineLimit(1)
                    if currentUnreadCount > 0 {
                        Text("\(currentUnreadCount) unread")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }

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

                // Feed navigation arrows
                if feed != nil && onFeedChange != nil {
                    Button {
                        if let prev = previousFeed { onFeedChange?(prev) }
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.subheadline.weight(.semibold))
                            .padding(10)
                            .contentShape(Circle())
                    }
                    .disabled(previousFeed == nil)

                    Button {
                        if let next = nextFeed { onFeedChange?(next) }
                    } label: {
                        Image(systemName: "chevron.right")
                            .font(.subheadline.weight(.semibold))
                            .padding(10)
                            .contentShape(Circle())
                    }
                    .disabled(nextFeed == nil)
                }
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            filterToolbar
                .padding(.horizontal, 16)
                .padding(.bottom, 8)
        }
        .navigationDestination(item: $selectedArticle) { article in
            if let index = displayedItems.firstIndex(where: { $0.id == article.id }) {
                NewsArticleDetailView(
                    article: article,
                    articles: displayedItems,
                    currentIndex: index,
                    viewModel: viewModel,
                    onNavigateToArticle: { newArticle in
                        selectedArticle = newArticle
                    }
                )
            } else {
                NewsArticleDetailView(article: article, viewModel: viewModel)
            }
        }
        .alert("Mark All as Read", isPresented: $showMarkAllReadAlert) {
            Button("Cancel", role: .cancel) { }
            Button("Mark All Read", role: .destructive) { markAllRead() }
        } message: {
            Text("This marks every article in \(markAllReadScope) as read. This can't be undone.")
        }
        .task {
            refreshDisplayedItems()
        }
        .onChange(of: selectedArticle) { oldValue, newValue in
            if newValue != nil {
                // Entering article detail - pause scroll tracking
                isViewingDetail = true
                cancelMarkAsRead()
            } else if oldValue != nil {
                // Returning from article detail - keep paused briefly, then resume
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(300))
                    isViewingDetail = false
                }
            }
        }
        .task(id: localFilter) {
            // Only when the filter really changes; nothing is touched when the view reappears.
            guard seededFilter != localFilter else { return }
            seededFilter = localFilter

            // Capture sticky IDs when applying a filter
            switch localFilter {
            case .all:
                stickyUnreadIds.removeAll()
                stickyStarredIds.removeAll()
            case .unread:
                stickyUnreadIds = Set(viewModel.items.filter { $0.unread }.map { $0.id })
                stickyStarredIds.removeAll()
            case .starred:
                stickyStarredIds = Set(viewModel.items.filter { $0.starred }.map { $0.id })
                stickyUnreadIds.removeAll()
            }

            // Small yield to allow animation to complete
            try? await Task.sleep(for: .milliseconds(50))
            refreshDisplayedItems()
        }
        .task(id: sortOption) {
            try? await Task.sleep(for: .milliseconds(50))
            refreshDisplayedItems()
        }
        .onChange(of: viewModel.items) { _, _ in
            // Don't clear sticky IDs here - they should persist until filter changes or refresh.
            // They are cleared in .task(id: localFilter), .refreshable and resetScrollState().

            // Don't reset scroll tracking on item changes - just update displayed items
            refreshDisplayedItems()
        }
        .onChange(of: viewModel.settings.sortOption) { _, newOption in
            sortOption = ArticleSortOption(newOption)
        }
        // On iPad this view stays when going from a feed to "Unread" and back. The filter left in the previous feed
        // would hide articles in the next one.
        .onChange(of: isWholeAccount) { _, isWholeAccount in
            if isWholeAccount { localFilter = .all }
        }
        .onAppear {
            // Only select if not already selected — this fires on every appear,
            // including when returning from a pushed article detail. Calling selectFeed
            // unconditionally would clear items in the ViewModel and destroy the List,
            // losing scroll position.
            if let feed = feed, viewModel.selectedFeed?.id != feed.id {
                viewModel.selectFeed(feed)
            } else if let folder = folder, viewModel.selectedFolder?.id != folder.id {
                viewModel.selectFolder(folder)
            }
        }
    }

    // MARK: - Filter Toolbar

    @ViewBuilder
    private var filterToolbar: some View {
        if #available(iOS 26.0, *) {
            glassFilterToolbar
        } else {
            legacyFilterToolbar
        }
    }

    @available(iOS 26.0, *)
    private var glassFilterToolbar: some View {
        HStack(spacing: 8) {
            // Segmented filter with glass effect
            GlassSegmentedFilterBar(
                size: CGSize(width: 220, height: 44),
                barTint: .gray.opacity(0.3),
                activeFilter: filterSelection
            ) { filter in
                VStack(spacing: 2) {
                    Image(systemName: filter.symbol)
                        .font(.system(size: 14))
                    Text(filter.rawValue)
                        .font(.system(size: 10))
                        .fontWeight(.medium)
                }
                .symbolVariant(.fill)
                .frame(maxWidth: .infinity)
            }
            .glassEffect(.regular.interactive(), in: .capsule)
            .frame(width: 220, height: 44)

            // Sort button with glass effect
            Menu {
                Picker("Sort", selection: $sortOption) {
                    ForEach(ArticleSortOption.allCases, id: \.self) { option in
                        Text(option.rawValue).tag(option)
                    }
                }
            } label: {
                Image(systemName: "arrow.up.arrow.down")
                    .font(.system(size: 18, weight: .medium))
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
            }
            .glassEffect(.regular.interactive(), in: .circle)

            // Mark all as read button with glass effect
            Button {
                showMarkAllReadAlert = true
            } label: {
                Image(systemName: "checkmark.rectangle.stack")
                    .font(.system(size: 18, weight: .medium))
                    .frame(width: 44, height: 44)
                    .contentShape(Circle())
            }
            .glassEffect(.regular.interactive(), in: .circle)
            .disabled(!hasUnreadItems)
        }
    }

    private var legacyFilterToolbar: some View {
        HStack(spacing: 12) {
            // Segmented picker for filters
            Picker("Filter", selection: filterSelection) {
                ForEach(ArticleFilterOption.allCases, id: \.self) { filter in
                    Text(filter.rawValue).tag(filter)
                }
            }
            .pickerStyle(.segmented)

            Spacer()

            // Sort menu
            Menu {
                Picker("Sort", selection: $sortOption) {
                    ForEach(ArticleSortOption.allCases, id: \.self) { option in
                        Text(option.rawValue).tag(option)
                    }
                }
            } label: {
                Image(systemName: "arrow.up.arrow.down")
            }

            // Mark all as read button
            Button {
                showMarkAllReadAlert = true
            } label: {
                Image(systemName: "checkmark.circle")
            }
            .disabled(!hasUnreadItems)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(.ultraThinMaterial)
    }

    // MARK: - Views

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
            Text("Loading articles...")
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private var emptyStateView: some View {
        ContentUnavailableView {
            Label("No Articles", systemImage: "doc.text")
        } description: {
            Text("No articles found in this feed")
        }
    }

    private var articleListContent: some View {
        ScrollViewReader { proxy in
            List {
                // Invisible anchor for scrolling to top
                Color.clear
                    .frame(height: 0)
                    .listRowInsets(EdgeInsets())
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)
                    .id(topID)

                ForEach(displayedItems, id: \.id) { article in
                    ArticleRowView(
                        article: article,
                        settings: viewModel.settings,
                        feedTitle: feed != nil ? nil : viewModel.feedTitle(forFeedId: article.feedId)
                    ) {
                        selectedArticle = article
                    }
                    // The padding goes INSIDE the card, or its `clipShape` cuts the text.
                    .padding(.horizontal, 15)
                    .padding(.vertical, 13)
                    .mistCard(radius: 26)
                    .padding(.vertical, 7)
                    // In SwiftUI the `leading` edge is revealed by dragging to the RIGHT, so it uses
                    // `swipeRightAction`, and `trailing` uses `swipeLeftAction`.
                    .swipeActions(edge: .leading, allowsFullSwipe: true) {
                        swipeButton(for: viewModel.settings.swipeRightAction, article: article)
                    }
                    .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                        swipeButton(for: viewModel.settings.swipeLeftAction, article: article)
                    }
                    // Measure `minY`, not `maxY`: the `List` drops the cell as soon as its bottom edge
                    // crosses the top one, so a row's `maxY` never reports a negative value.
                    .onGeometryChange(for: CGFloat.self) { geo in
                        geo.frame(in: .named("articleListSpace")).minY
                    } action: { _, newMinY in
                        rowMoved(article.id, to: newMinY)
                    }
                    // The `listRow*` modifiers must go LAST, after `.onGeometryChange`: placed before it, that
                    // modifier wraps them and the `List` does not see them (opaque white background on every
                    // row, separators between cards, insets ignored).
                    .listRowInsets(EdgeInsets(top: 0, leading: MistScheme.pad,
                                              bottom: 0, trailing: MistScheme.pad))
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
                }
            }
            .listStyle(.plain)
            .listSectionSeparator(.hidden, edges: .all)
            .scrollContentBackground(.hidden)
            .environment(\.defaultMinListRowHeight, 0)
            .coordinateSpace(name: "articleListSpace")
            .onAppear {
                debugLog("🔵 [iOS] articleListContent appeared, items count: \(displayedItems.count), markReadOnScroll: \(viewModel.settings.markReadOnScroll)")
            }
            .refreshable {
                stickyUnreadIds.removeAll()
                stickyStarredIds.removeAll()
                cancelMarkAsRead()
                rowMinYs.removeAll()
                await viewModel.refresh()
            }
            // Any of these replaces ALL of `displayedItems`, so the scroll state has to be reset: with stale positions
            // over a new list, the read marker would fire on articles the user has never seen.
            .onChange(of: activeFilter) { _, _ in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
            }
            .onChange(of: sortOption) { _, _ in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
            }
            // Without this, leaving the screen during the 1 s debounce would mark articles as read after
            // the user has left.
            .onDisappear { cancelMarkAsRead() }
            // Scroll to top and reset state when feed or folder changes
            .onChange(of: feed?.id) { _, newFeedId in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
                // Update ViewModel selection when feed changes (for iPad split view)
                if let feed = feed, newFeedId != nil {
                    viewModel.selectFeed(feed)
                }
            }
            .onChange(of: folder?.id) { _, newFolderId in
                resetScrollState()
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
                }
                // Update ViewModel selection when folder changes (for iPad split view)
                if let folder = folder, newFolderId != nil {
                    viewModel.selectFolder(folder)
                }
            }
        }
    }

    // MARK: - Mark as read on scroll

    /// Start over when the list changes.
    private func resetScrollState() {
        cancelMarkAsRead()
        scrolledPast = ScrolledPastArticles()
        rowMinYs.removeAll()
        stickyUnreadIds.removeAll()
        stickyStarredIds.removeAll()
        // Until the items arrive from Kotlin (deferred via Task @MainActor) and the scroll-to-top animation ends.
        ignoreGeometryUntil = Date().addingTimeInterval(0.6)
    }

    private func rowMoved(_ id: Int64, to minY: CGFloat) {
        guard viewModel.settings.markReadOnScroll, !isViewingDetail, Date() >= ignoreGeometryUntil else { return }
        rowMinYs[id] = minY
        lastScrollAt = Date()
        _ = scrolledPast.onViewport(items: [], visibleIds: [KotlinLong(value: id)], isScrolling: true)
        if markAsReadTimer == nil { scheduleMarkAsRead(after: Self.scrollPause) }
    }

    /// How long the list has to be still to count as a stop.
    private static let scrollPause: TimeInterval = 1

    /// One timer that looks at the time of the last movement when it fires, and not one per movement: every row on
    /// screen reports on every frame.
    private func scheduleMarkAsRead(after delay: TimeInterval) {
        markAsReadTimer = Timer.scheduledTimer(withTimeInterval: delay, repeats: false) { [self] _ in
            // The `Timer` was scheduled from the view, so it fires on the main run loop.
            MainActor.assumeIsolated {
                markAsReadTimer = nil
                let remaining = Self.scrollPause - Date().timeIntervalSince(lastScrollAt)
                if remaining > 0.01 {
                    scheduleMarkAsRead(after: remaining)
                } else {
                    markScrolledPast()
                }
            }
        }
    }

    private func cancelMarkAsRead() {
        markAsReadTimer?.invalidate()
        markAsReadTimer = nil
    }

    private func markScrolledPast() {
        let read = scrolledPast.onViewport(items: displayedItems, visibleIds: visibleIds(), isScrolling: false)
        guard !read.isEmpty else { return }
        // Add to sticky IDs so they remain visible until refresh
        if !isWholeAccount && localFilter == .unread {
            stickyUnreadIds.formUnion(read.map { $0.int64Value })
        }
        viewModel.markItemsAsReadOnScroll(itemIds: read)
    }

    /// What is on screen, from top to bottom.
    ///
    /// The `List` drops a row without a last report, so the ones left above keep a `minY` just under 0. The one the top
    /// edge is cutting, still on screen, is the LAST of them.
    private func visibleIds() -> [KotlinLong] {
        let reported = displayedItems.filter { rowMinYs[$0.id] != nil }
        let top = reported.lastIndex { (rowMinYs[$0.id] ?? 0) < 0 } ?? 0
        return reported.dropFirst(top).map { KotlinLong(value: $0.id) }
    }

    /// Translates the chosen setting into the real gesture button. `NONE` draws nothing, which is
    /// exactly what the user asked for when choosing it.
    @ViewBuilder
    private func swipeButton(for action: KotlinSwipeAction, article: NewsItem) -> some View {
        switch action {
        case .markRead:
            Button {
                viewModel.toggleItemRead(itemId: article.id, isCurrentlyRead: !article.unread)
            } label: {
                Label(
                    article.unread ? "Read" : "Unread",
                    systemImage: article.unread ? "envelope.open" : "envelope.badge"
                )
            }
            .tint(.blue)
        case .star:
            Button {
                viewModel.toggleItemStarred(itemId: article.id, isCurrentlyStarred: article.starred)
            } label: {
                Label(
                    article.starred ? "Unstar" : "Star",
                    systemImage: article.starred ? "star.slash" : "star"
                )
            }
            .tint(.yellow)
        case .share:
            if let url = URL(string: article.url ?? "") {
                ShareLink(item: url) {
                    Label("Share", systemImage: "square.and.arrow.up")
                }
                .tint(.gray)
            }
        default:
            EmptyView()
        }
    }
}

// MARK: - Article Row View

struct ArticleRowView: View {
    let article: NewsItem
    let settings: NewsSettings
    let feedTitle: String?
    let onTap: () -> Void

    @Environment(\.appAccent) private var accent

    /// Get the thumbnail URL from mediaThumbnail, enclosureLink (if image), or first image in body
    private var thumbnailURL: URL? {
        guard settings.showThumbnails else { return nil }
        // 1. Try mediaThumbnail first
        if let thumbnail = article.mediaThumbnail, !thumbnail.isEmpty {
            return URL(string: thumbnail)
        }
        // 2. Try enclosureLink if it's an image
        if let enclosure = article.enclosureLink,
           let mime = article.enclosureMime,
           mime.hasPrefix("image/") {
            return URL(string: enclosure)
        }
        // 3. Extract first image from body HTML
        if let body = article.body, !body.isEmpty,
           let imageUrl = extractFirstImageURL(from: body) {
            return URL(string: imageUrl)
        }
        return nil
    }

    /// Extract the first image URL from HTML content
    private func extractFirstImageURL(from html: String) -> String? {
        let pattern = "<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return nil
        }
        let nsString = html as NSString
        let range = NSRange(location: 0, length: nsString.length)
        guard let match = regex.firstMatch(in: html, options: [], range: range),
              match.numberOfRanges > 1 else {
            return nil
        }
        let urlRange = match.range(at: 1)
        let imageUrl = nsString.substring(with: urlRange)
        // Skip data URLs and tracking pixels
        if imageUrl.hasPrefix("data:") || imageUrl.contains("1x1") || imageUrl.contains("pixel") {
            return nil
        }
        return imageUrl
    }

    /// Map Kotlin ImagePosition to Swift ArticleImagePosition for display logic
    private var currentImagePosition: ArticleImagePosition {
        switch settings.imagePosition {
        case .left: return .left
        case .right: return .right
        default: return .right
        }
    }

    /// Image dimensions matching Android: COMPACT 56×56, LARGE 140×90, SQUARE 90×90
    private var imageFrame: (width: CGFloat, height: CGFloat) {
        switch settings.imageSize {
        case .compact:
            return (56, 56)
        case .large:
            return (140, 90)
        case .square:
            return (90, 90)
        default:
            return (56, 56)
        }
    }

    /// Check if image size is compact (for two-row layout)
    private var isCompactImage: Bool {
        settings.imageSize == .compact
    }

    var body: some View {
        Button(action: onTap) {
            Group {
                if isCompactImage {
                    compactLayout
                } else {
                    standardLayout
                }
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
            .opacity(settings.dimReadArticles && !article.unread ? 0.6 : 1.0)
        }
        .buttonStyle(.plain)
    }

    /// Standard layout for Large and Square image sizes (single row with image and content side by side)
    private var standardLayout: some View {
        HStack(alignment: .center, spacing: 12) {
            // Image on left with star badge
            if currentImagePosition == .left {
                thumbnailWithStarBadge(alignment: .topLeading)
            }

            // Text content
            VStack(alignment: .leading, spacing: 2) {
                // Feed title
                if let feedTitle = feedTitle {
                    Text(feedTitle)
                        .font(.caption2)
                        .foregroundStyle(.tint)
                        .lineLimit(1)
                }

                // Unread indicator + Article title
                HStack(alignment: .center, spacing: 6) {
                    if article.unread {
                        Circle()
                            .fill(accent)
                            .frame(width: 8, height: 8)
                    }
                    Text(article.title ?? "Untitled")
                        .font(.subheadline)
                        .foregroundStyle(article.unread ? .primary : .secondary)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                        .fontWeight(article.unread ? .bold : .regular)
                }

                // Body preview (2 lines like Android), or the URL if the article is only a link.
                if let link = linkOnlyURL {
                    linkLine(link)
                } else if let body = article.body {
                    let preview = String(stripHTML(body).prefix(100))
                    if !preview.isEmpty {
                        Text(preview)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)
                    }
                }

                // Author · Date
                HStack(spacing: 0) {
                    if let author = article.author, !author.isEmpty {
                        Text(author)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                        Text(" · ")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    if let pubDate = article.pubDate?.int64Value {
                        Text(formatDate(pubDate))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }

            Spacer(minLength: 0)

            // Image on right with star badge (default)
            if currentImagePosition == .right {
                thumbnailWithStarBadge(alignment: .topTrailing)
            }

            // Star indicator when no thumbnail
            if thumbnailURL == nil && article.starred {
                Image(systemName: "star.fill")
                    .foregroundStyle(Color(red: 1.0, green: 0.7, blue: 0.0))
                    .font(.caption)
            }
        }
    }

    /// Compact layout: two rows - first row has image+title/meta, second row has preview
    private var compactLayout: some View {
        VStack(alignment: .leading, spacing: 8) {
            // First row: thumbnail + title + meta info
            HStack(alignment: .center, spacing: 12) {
                // Image on left with star badge
                if currentImagePosition == .left {
                    thumbnailWithStarBadge(alignment: .topLeading)
                }

                // Title and meta info
                VStack(alignment: .leading, spacing: 2) {
                    // Feed title
                    if let feedTitle = feedTitle {
                        Text(feedTitle)
                            .font(.caption2)
                            .foregroundStyle(.tint)
                            .lineLimit(1)
                    }

                    // Unread indicator + Article title
                    HStack(alignment: .center, spacing: 6) {
                        if article.unread {
                            Circle()
                                .fill(accent)
                                .frame(width: 8, height: 8)
                        }
                        Text(article.title ?? "Untitled")
                            .font(.subheadline)
                            .foregroundStyle(article.unread ? .primary : .secondary)
                            .lineLimit(2)
                            // Without this, on rows WITH a thumbnail the `List` gives it a single line and
                            // cuts the headline with "…" despite `lineLimit(2)`.
                            .fixedSize(horizontal: false, vertical: true)
                            .fontWeight(article.unread ? .bold : .regular)
                    }

                    // Author · Date
                    HStack(spacing: 0) {
                        if let author = article.author, !author.isEmpty {
                            Text(author)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                            Text(" · ")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        if let pubDate = article.pubDate?.int64Value {
                            Text(formatDate(pubDate))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }

                Spacer(minLength: 0)

                // Image on right with star badge (default)
                if currentImagePosition == .right {
                    thumbnailWithStarBadge(alignment: .topTrailing)
                }
            }

            // Second row: body preview (full width, 150 chars, 2 lines), or the URL.
            if let link = linkOnlyURL {
                linkLine(link)
            } else if let body = article.body {
                let preview = String(stripHTML(body).prefix(150))
                if !preview.isEmpty {
                    Text(preview)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }
            }
        }
    }

    // MARK: - Link-only article

    /// The URL to show when the article is nothing but a link (Hacker News style feeds: `hnrss.org`
    /// sends a body like "Article URL: … Comments URL: … Points: … # Comments: …"). Those rows show the
    /// URL instead of an excerpt of that body.
    ///
    /// The rule does not look at the feed name: it strips the URLs and the labels of that format
    /// from the text, and if no prose is left, the article is a link.
    private var linkOnlyURL: String? {
        guard let url = article.url, !url.isEmpty else { return nil }
        let text = stripHTML(article.body ?? "")
        let withoutURLs = text.replacingOccurrences(of: "https?://\\S+", with: " ",
                                                     options: .regularExpression)
        let withoutLabels = withoutURLs.replacingOccurrences(
            of: "(?i)(article url|comments url|points|# ?comments)\\s*:?|[0-9#:]",
            with: " ", options: .regularExpression)
        let letters = withoutLabels.unicodeScalars.filter { CharacterSet.letters.contains($0) }.count
        return letters < 15 ? url : nil
    }

    private func linkLine(_ url: String) -> some View {
        HStack(spacing: 5) {
            Image(systemName: "link")
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(.tint)
            Text(URLUtils.formatForDisplay(url))
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .truncationMode(.middle)
        }
    }

    // MARK: - Subviews

    /// Thumbnail with star badge overlay (matches Android ThumbnailWithStarBadge)
    @ViewBuilder
    private func thumbnailWithStarBadge(alignment: Alignment) -> some View {
        if let url = thumbnailURL {
            ZStack(alignment: alignment) {
                CachedAsyncImage(url: url) { phase in
                    switch phase {
                    case .empty:
                        RoundedRectangle(cornerRadius: 8)
                            .fill(Color.gray.opacity(0.2))
                            .overlay {
                                ProgressView()
                                    .scaleEffect(0.7)
                            }
                    case .success(let image):
                        image
                            .resizable()
                            .aspectRatio(contentMode: .fill)
                    case .failure:
                        RoundedRectangle(cornerRadius: 8)
                            .fill(Color.gray.opacity(0.1))
                            .overlay {
                                Image(systemName: "photo")
                                    .foregroundStyle(.tertiary)
                            }
                    @unknown default:
                        EmptyView()
                    }
                }
                .frame(width: imageFrame.width, height: imageFrame.height)
                .clipShape(RoundedRectangle(cornerRadius: 8))

                // Star badge overlay
                if article.starred {
                    Circle()
                        .fill(.ultraThinMaterial)
                        .frame(width: 20, height: 20)
                        .overlay {
                            Image(systemName: "star.fill")
                                .foregroundStyle(Color(red: 1.0, green: 0.7, blue: 0.0))
                                .font(.system(size: 10))
                        }
                        .offset(
                            x: alignment == .topTrailing ? 4 : -4,
                            y: -4
                        )
                }
            }
        }
    }

    // MARK: - Helpers

    private func formatDate(_ timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        let formatter = RelativeDateTimeFormatter()
        formatter.unitsStyle = .abbreviated
        return formatter.localizedString(for: date, relativeTo: Date())
    }

    private func stripHTML(_ html: String) -> String {
        html.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            // The list brings the body cut to 500 characters and the cut can fall inside a tag, such as
            // `<a target="_blank" …` without `>` (same as Android, `HtmlUtils.stripHtmlTagsForPreview`). It
            // goes before decoding entities so a legitimate `&lt;` is not eaten.
            .replacingOccurrences(of: "<[^>]*$", with: "", options: .regularExpression)
            // The same cut can fall inside an entity ("&#03", "&").
            .replacingOccurrences(of: "&[#a-zA-Z0-9]{0,8}$", with: "", options: .regularExpression)
            .decodingHTMLEntities()
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

// MARK: - iPhone Wrapper (owns selectedArticle as @State)

/// Wrapper for iPhone: creates a local @State for selectedArticle
/// so NavigationStack push/pop works with internal state management.
/// iPad uses NewsArticlesView directly with a Binding from NewsSplitView.
struct NewsArticlesViewLocal: View {
    let feed: NewsFeed?
    let folder: NewsFolder?
    @ObservedObject var viewModel: NewsViewModelWrapper
    @State private var selectedArticle: NewsItem?
    var onFeedChange: ((NewsFeed) -> Void)?

    init(feed: NewsFeed? = nil, folder: NewsFolder? = nil, viewModel: NewsViewModelWrapper, onFeedChange: ((NewsFeed) -> Void)? = nil) {
        self.feed = feed
        self.folder = folder
        self.viewModel = viewModel
        self.onFeedChange = onFeedChange
    }

    var body: some View {
        NewsArticlesView(
            feed: feed,
            folder: folder,
            viewModel: viewModel,
            selectedArticle: $selectedArticle,
            onFeedChange: onFeedChange
        )
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsArticlesViewLocal(feed: nil, viewModel: NewsViewModelWrapper())
    }

}
