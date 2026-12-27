import SwiftUI
import ComposeApp

/// Sort options for articles
enum ArticleSortOption: CaseIterable {
    case newest
    case oldest

    var title: String {
        switch self {
        case .newest: return String(localized: "Newest First")
        case .oldest: return String(localized: "Oldest First")
        }
    }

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
enum ArticleFilterOption: CaseIterable {
    case all
    case unread
    case starred

    var title: String {
        switch self {
        case .all: return String(localized: "All")
        case .unread: return String(localized: "Unread")
        case .starred: return String(localized: "Starred")
        }
    }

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
        let items = ArticleFilterOption.allCases.map(\.title)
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

/// The filter inside a feed or a folder, with what stays in the list without passing it any more: what is read with
/// "Unread" on, and what loses its star with "Starred". What passes and what stays is decided by `NewsUiState`.
///
/// The list of the whole account has the filter of the ViewModel, which also keeps what has just been read.
struct LocalNewsFilter {
    private(set) var filter: NewsFilter = .all
    private var kept: Set<KotlinLong> = []

    func listed(in state: NewsUiState) -> [NewsItem] {
        Array(state.listedItems(localFilter: filter, kept: kept))
    }

    mutating func change(to filter: NewsFilter, in state: NewsUiState) {
        self.filter = filter
        startAgain(in: state)
    }

    /// The articles have changed: the ones that pass the filter now will stay.
    mutating func keep(in state: NewsUiState) {
        kept = state.idsToKeep(localFilter: filter, kept: kept)
    }

    /// What no longer passes the filter goes.
    mutating func startAgain(in state: NewsUiState) {
        kept = state.idsToKeep(localFilter: filter, kept: [])
    }
}

/// The list of articles of what is open in the ViewModel: a feed, a folder or the whole account.
struct NewsArticlesView: View {
    @ObservedObject var viewModel: NewsViewModelWrapper
    @Binding var selectedArticle: NewsItem?
    @State private var localFilter = LocalNewsFilter()
    @State private var markAllRequest: NewsMarkAllRequest?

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

    // Scroll position management - ID for scrolling to top
    @Namespace private var topID

    /// Callback to navigate to a different feed (arrow navigation)
    var onFeedChange: ((NewsFeed) -> Void)?

    init(viewModel: NewsViewModelWrapper, selectedArticle: Binding<NewsItem?>, onFeedChange: ((NewsFeed) -> Void)? = nil) {
        self.viewModel = viewModel
        self._selectedArticle = selectedArticle
        self.onFeedChange = onFeedChange
    }

    private var state: NewsUiState { viewModel.uiState }

    /// The one of the News settings: the sort menu of the list is another door to it.
    private var sortOption: ArticleSortOption { ArticleSortOption(viewModel.settings.sortOption) }

    private var sortSelection: Binding<ArticleSortOption> {
        Binding(get: { sortOption }, set: { viewModel.updateSortOption($0.kotlinValue) })
    }

    private var activeFilter: ArticleFilterOption {
        ArticleFilterOption(state.activeFilter(localFilter: localFilter.filter))
    }

    private var filterSelection: Binding<ArticleFilterOption> {
        Binding(
            get: { activeFilter },
            set: { newFilter in
                if state.isWholeAccount {
                    viewModel.updateFilter(newFilter.kotlinValue)
                } else {
                    localFilter.change(to: newFilter.kotlinValue, in: state)
                }
            }
        )
    }

    /// Everything that replaces the whole list when it changes.
    private struct ListKey: Equatable {
        let feedId: Int64?
        let folderId: Int64?
        let filter: ArticleFilterOption
        let sort: ArticleSortOption
    }

    private var listKey: ListKey {
        ListKey(
            feedId: state.selectedFeed?.id,
            folderId: state.selectedFolder?.id,
            filter: activeFilter,
            sort: sortOption
        )
    }

    var title: String {
        state.selectedFeed?.title ?? state.selectedFolder?.name ?? String(localized: "Articles")
    }

    /// Unread count computed from actual loaded items (reactive, updates on mark as read)
    private var currentUnreadCount: Int {
        viewModel.items.filter { $0.unread }.count
    }

    /// Check if there are unread items (for mark all button)
    private var hasUnreadItems: Bool {
        viewModel.items.contains { $0.unread }
    }

    var body: some View {
        // Once per drawing: it is filtered and sorted each time.
        let articles = localFilter.listed(in: state)
        Group {
            if viewModel.isLoading && viewModel.items.isEmpty {
                loadingView
            } else if articles.isEmpty {
                emptyStateView
            } else {
                articleList(articles)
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
                if state.selectedFeed != nil && onFeedChange != nil {
                    let previousFeed = state.previousFeed
                    let nextFeed = state.nextFeed
                    Button {
                        if let previousFeed { onFeedChange?(previousFeed) }
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.subheadline.weight(.semibold))
                            .padding(10)
                            .contentShape(Circle())
                    }
                    .disabled(previousFeed == nil)

                    Button {
                        if let nextFeed { onFeedChange?(nextFeed) }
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
            if let index = articles.firstIndex(where: { $0.id == article.id }) {
                NewsArticleDetailView(
                    article: article,
                    articles: articles,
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
        .alert(
            "Mark All as Read",
            isPresented: Binding(get: { markAllRequest != nil }, set: { if !$0 { markAllRequest = nil } }),
            presenting: markAllRequest
        ) { request in
            Button("Cancel", role: .cancel) { }
            Button("Mark All Read", role: .destructive) { viewModel.markAll(request) }
        } message: { request in
            Text("This marks every article in \(request.scope) as read. This can't be undone.")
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
        // With another list the scroll state starts again: with stale positions the read marker would fire on articles the
        // user has never seen. Here and not in the `List`, which is not there while the new articles arrive.
        .onChange(of: listKey) { _, _ in
            resetScrollState()
            localFilter.startAgain(in: state)
        }
        .onChange(of: viewModel.items, initial: true) { _, _ in localFilter.keep(in: state) }
        // On iPad this view stays when going from a feed to "Unread" and back. The filter left in the previous feed
        // would hide articles in the next one.
        .onChange(of: state.isWholeAccount) { _, isWholeAccount in
            if isWholeAccount { localFilter.change(to: .all, in: state) }
        }
        // Without this, leaving the screen during the 1 s debounce would mark articles as read after
        // the user has left.
        .onDisappear { cancelMarkAsRead() }
    }

    // MARK: - Filter Toolbar

    private var filterToolbar: some View {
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
                    Text(filter.title)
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
                Picker("Sort", selection: sortSelection) {
                    ForEach(ArticleSortOption.allCases, id: \.self) { option in
                        Text(option.title).tag(option)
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
                markAllRequest = viewModel.markAllRequest()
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

    private func articleList(_ articles: [NewsItem]) -> some View {
        ScrollViewReader { proxy in
            List {
                // Invisible anchor for scrolling to top
                Color.clear
                    .frame(height: 0)
                    .listRowInsets(EdgeInsets())
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)
                    .id(topID)

                ForEach(articles, id: \.id) { article in
                    ArticleRowView(
                        article: article,
                        preview: state.previewOf(item: article),
                        settings: viewModel.settings,
                        feedTitle: state.selectedFeed != nil ? nil : viewModel.feedTitle(forFeedId: article.feedId)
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
                debugLog("🔵 [iOS] articleList appeared, items count: \(articles.count), markReadOnScroll: \(viewModel.settings.markReadOnScroll)")
            }
            .refreshable {
                localFilter.startAgain(in: state)
                cancelMarkAsRead()
                rowMinYs.removeAll()
                await viewModel.refresh()
            }
            .onChange(of: listKey) { _, _ in
                withAnimation {
                    proxy.scrollTo(topID, anchor: .top)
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
        // Until the items arrive from Kotlin and the scroll-to-top animation ends.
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
        let articles = localFilter.listed(in: state)
        let read = scrolledPast.onViewport(items: articles, visibleIds: visibleIds(in: articles), isScrolling: false)
        guard !read.isEmpty else { return }
        viewModel.markItemsAsReadOnScroll(itemIds: read)
    }

    /// What is on screen, from top to bottom.
    ///
    /// The `List` drops a row without a last report, so the ones left above keep a `minY` just under 0. The one the top
    /// edge is cutting, still on screen, is the LAST of them.
    private func visibleIds(in articles: [NewsItem]) -> [KotlinLong] {
        let reported = articles.filter { rowMinYs[$0.id] != nil }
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

    // Taken out of the text of the article, which is long, once per row.
    private let thumbnailURL: URL?
    /// The article is nothing but a link: its address goes in the place of the summary.
    private let linkURL: String?
    private let summary: String

    @Environment(\.appAccent) private var accent

    init(
        article: NewsItem,
        preview: NewsArticlePreview,
        settings: NewsSettings,
        feedTitle: String?,
        onTap: @escaping () -> Void
    ) {
        self.article = article
        self.settings = settings
        self.feedTitle = feedTitle
        self.onTap = onTap
        thumbnailURL = settings.showThumbnails ? preview.thumbnailUrl.flatMap { URL(string: $0) } : nil
        linkURL = preview.linkUrl
        summary = linkURL == nil ? preview.summary(maxLength: settings.imageSize == .compact ? 150 : 100) : ""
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
                    Text(article.title ?? String(localized: "Untitled"))
                        .font(.subheadline)
                        .foregroundStyle(article.unread ? .primary : .secondary)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                        .fontWeight(article.unread ? .bold : .regular)
                }

                summaryLines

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
                        Text(article.title ?? String(localized: "Untitled"))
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

            // Second row, at full width.
            summaryLines
        }
    }

    // MARK: - Summary

    @ViewBuilder
    private var summaryLines: some View {
        if let linkURL {
            linkLine(linkURL)
        } else if !summary.isEmpty {
            Text(summary)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(2)
        }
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
}

// MARK: - iPhone Wrapper (owns selectedArticle as @State)

/// Wrapper for iPhone: creates a local @State for selectedArticle
/// so NavigationStack push/pop works with internal state management.
/// iPad uses NewsArticlesView directly with a Binding from NewsSplitView.
struct NewsArticlesViewLocal: View {
    @ObservedObject var viewModel: NewsViewModelWrapper
    @State private var selectedArticle: NewsItem?
    var onFeedChange: ((NewsFeed) -> Void)?

    init(viewModel: NewsViewModelWrapper, onFeedChange: ((NewsFeed) -> Void)? = nil) {
        self.viewModel = viewModel
        self.onFeedChange = onFeedChange
    }

    var body: some View {
        NewsArticlesView(viewModel: viewModel, selectedArticle: $selectedArticle, onFeedChange: onFeedChange)
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsArticlesViewLocal(viewModel: NewsViewModelWrapper())
    }

}
