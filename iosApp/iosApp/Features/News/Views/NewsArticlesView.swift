import SwiftUI
import ComposeApp

/// Sort options for articles
enum ArticleSortOption: String, CaseIterable {
    case newest = "Newest First"
    case oldest = "Oldest First"
    case unreadFirst = "Unread First"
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

    /// Convert to NewsFilter for ViewModel
    var newsFilter: NewsFilter {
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
    @State private var selectedArticle: NewsItem?
    @State private var selectedFilter: ArticleFilterOption = .all
    @State private var sortOption: ArticleSortOption = .newest
    @State private var showMarkAllReadAlert = false
    @State private var displayedItems: [NewsItem] = []

    init(feed: NewsFeed? = nil, folder: NewsFolder? = nil, viewModel: NewsViewModelWrapper) {
        self.feed = feed
        self.folder = folder
        self.viewModel = viewModel
    }

    var title: String {
        feed?.title ?? folder?.name ?? "Articles"
    }

    /// Compute filtered and sorted items (used for async update)
    private func computeDisplayedItems() -> [NewsItem] {
        let items = viewModel.items

        // Filter
        let filtered: [NewsItem]
        switch selectedFilter {
        case .all:
            filtered = items
        case .unread:
            filtered = items.filter { $0.unread }
        case .starred:
            filtered = items.filter { $0.starred }
        }

        // Sort
        switch sortOption {
        case .newest:
            return filtered.sorted { ($0.pubDate?.int64Value ?? 0) > ($1.pubDate?.int64Value ?? 0) }
        case .oldest:
            return filtered.sorted { ($0.pubDate?.int64Value ?? 0) < ($1.pubDate?.int64Value ?? 0) }
        case .unreadFirst:
            return filtered.sorted { item1, item2 in
                if item1.unread != item2.unread {
                    return item1.unread && !item2.unread
                }
                return (item1.pubDate?.int64Value ?? 0) > (item2.pubDate?.int64Value ?? 0)
            }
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
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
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
            Button("Mark All Read", role: .destructive) {
                if let feed = feed {
                    viewModel.markFeedRead(feedId: feed.id)
                } else {
                    // For folders, mark all read globally (or implement folder-specific later)
                    viewModel.markAllRead()
                }
            }
        } message: {
            Text("This will mark all articles in this feed as read.")
        }
        .task {
            displayedItems = computeDisplayedItems()
        }
        .task(id: selectedFilter) {
            // Small yield to allow animation to complete
            try? await Task.sleep(for: .milliseconds(50))
            displayedItems = computeDisplayedItems()
        }
        .task(id: sortOption) {
            try? await Task.sleep(for: .milliseconds(50))
            displayedItems = computeDisplayedItems()
        }
        .onChange(of: viewModel.items) { _, _ in
            displayedItems = computeDisplayedItems()
        }
        .onAppear {
            if let feed = feed {
                viewModel.selectFeed(feed)
            } else if let folder = folder {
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
                activeFilter: $selectedFilter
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
            let hasUnread = hasUnreadItems
            Image(systemName: "checkmark.circle")
                .font(.system(size: 18, weight: .medium))
                .frame(width: 44, height: 44)
                .contentShape(Circle())
                .glassEffect(.regular.interactive(), in: .circle)
                .opacity(hasUnread ? 1.0 : 0.4)
                .onTapGesture {
                    if hasUnread {
                        showMarkAllReadAlert = true
                    }
                }
        }
    }

    private var legacyFilterToolbar: some View {
        HStack(spacing: 12) {
            // Segmented picker for filters
            Picker("Filter", selection: $selectedFilter) {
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
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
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
        List {
            ForEach(displayedItems, id: \.id) { article in
                ArticleRowView(article: article, settings: viewModel.settings) {
                    selectedArticle = article
                }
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

        }
        .listStyle(.plain)
        .refreshable {
            viewModel.refresh()
        }
    }

}

// MARK: - Article Row View

struct ArticleRowView: View {
    let article: NewsItem
    let settings: NewsSettings
    let onTap: () -> Void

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

    /// Image dimensions based on size setting from Kotlin settings
    private var imageFrame: (width: CGFloat, height: CGFloat) {
        switch settings.imageSize {
        case .compact:
            return (50, 50)
        case .large:
            return (140, 105)
        case .square:
            return (90, 90)
        default:
            return (50, 50)
        }
    }

    /// Check if image size is large (for alignment)
    private var isLargeImage: Bool {
        settings.imageSize == .large
    }

    var body: some View {
        Button(action: onTap) {
            HStack(alignment: isLargeImage ? .center : .top, spacing: 12) {
                // Image on left
                if currentImagePosition == .left {
                    thumbnailView
                }

                // Unread indicator
                if article.unread && currentImagePosition != .left {
                    Circle()
                        .fill(Color.accentColor)
                        .frame(width: 8, height: 8)
                        .padding(.top, 6)
                }

                // Text content
                textContent

                Spacer()

                // Image on right (default)
                if currentImagePosition == .right {
                    thumbnailView
                }

                // Star indicator (if no thumbnail)
                if article.starred && thumbnailURL == nil {
                    Image(systemName: "star.fill")
                        .foregroundStyle(.yellow)
                        .font(.caption)
                }
            }
            .overlay(alignment: .topTrailing) {
                // Star indicator overlaid on thumbnail (right position)
                if article.starred && thumbnailURL != nil && currentImagePosition == .right {
                    starBadge
                        .offset(x: 4, y: -4)
                }
            }
            .overlay(alignment: .topLeading) {
                // Star indicator overlaid on thumbnail (left position)
                if article.starred && thumbnailURL != nil && currentImagePosition == .left {
                    starBadge
                        .offset(x: -4, y: -4)
                }
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
            .opacity(settings.dimReadArticles && !article.unread ? 0.6 : 1.0)
        }
        .buttonStyle(.plain)
    }

    // MARK: - Subviews

    private var textContent: some View {
        VStack(alignment: .leading, spacing: 4) {
            // Unread indicator for left image position
            HStack(spacing: 8) {
                if article.unread && currentImagePosition == .left {
                    Circle()
                        .fill(Color.accentColor)
                        .frame(width: 8, height: 8)
                }

                // Title
                Text(article.title ?? "Untitled")
                    .font(.headline)
                    .foregroundStyle(.primary)
                    .lineLimit(2)
                    .fontWeight(article.unread ? .semibold : .regular)
            }

            // Author and date
            HStack(spacing: 8) {
                if let author = article.author, !author.isEmpty {
                    Text(author)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                if let pubDate = article.pubDate?.int64Value {
                    Text(formatDate(pubDate))
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                }
            }

            // Preview of body
            if let body = article.body {
                Text(stripHTML(body))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .lineLimit(isLargeImage ? 3 : 2)
            }
        }
    }

    @ViewBuilder
    private var thumbnailView: some View {
        if let url = thumbnailURL {
            AsyncImage(url: url, transaction: Transaction(animation: nil)) { phase in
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
        }
    }

    private var starBadge: some View {
        Image(systemName: "star.fill")
            .foregroundStyle(.yellow)
            .font(.caption)
            .padding(4)
            .background(.ultraThinMaterial, in: Circle())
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
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsArticlesView(feed: nil, viewModel: NewsViewModelWrapper())
    }
}
