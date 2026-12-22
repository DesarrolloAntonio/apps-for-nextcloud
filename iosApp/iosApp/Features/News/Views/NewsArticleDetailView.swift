import SwiftUI
import SafariServices
import ComposeApp

/// Detail view for a news article
struct NewsArticleDetailView: View {
    let article: NewsItem
    let articles: [NewsItem]  // Full list for navigation
    let currentIndex: Int     // Current position in list
    @ObservedObject var viewModel: NewsViewModelWrapper
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    /// Callback to navigate to another article
    var onNavigateToArticle: ((NewsItem) -> Void)?

    /// Live article state from ViewModel (updates when read/starred changes)
    private var currentArticle: NewsItem {
        viewModel.items.first { $0.id == article.id } ?? article
    }

    /// The full body comes from the shared ViewModel's `selectItem`, as on Android. The lists carry it cut
    /// to 500 characters (`NewsItemDao`), and that one is shown only while the full one arrives.
    private var fullBody: String? {
        if let selected = viewModel.selectedItem, selected.id == article.id, let body = selected.body {
            return body
        }
        return article.body
    }

    // Article on its own, without previous/next navigation
    init(article: NewsItem, viewModel: NewsViewModelWrapper) {
        self.article = article
        self.articles = [article]
        self.currentIndex = 0
        self.viewModel = viewModel
        self.onNavigateToArticle = nil
    }

    // Full init with navigation support
    init(article: NewsItem, articles: [NewsItem], currentIndex: Int, viewModel: NewsViewModelWrapper, onNavigateToArticle: ((NewsItem) -> Void)? = nil) {
        self.article = article
        self.articles = articles
        self.currentIndex = currentIndex
        self.viewModel = viewModel
        self.onNavigateToArticle = onNavigateToArticle
    }

    private var hasPreviousArticle: Bool {
        currentIndex > 0
    }

    private var hasNextArticle: Bool {
        currentIndex < articles.count - 1
    }

    /// Get the featured image URL from mediaThumbnail or enclosureLink (if image)
    private var featuredImageURL: URL? {
        if let thumbnail = article.mediaThumbnail, !thumbnail.isEmpty {
            return URL(string: thumbnail)
        }
        if let enclosure = article.enclosureLink,
           let mime = article.enclosureMime,
           mime.hasPrefix("image/") {
            return URL(string: enclosure)
        }
        return nil
    }

    var body: some View {
        let mist = MistScheme.current(colorScheme)
        return ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                // Featured image
                if let url = featuredImageURL {
                    CachedAsyncImage(url: url) { phase in
                        switch phase {
                        case .empty:
                            Rectangle()
                                .fill(Color.gray.opacity(0.2))
                                .aspectRatio(16/9, contentMode: .fit)
                                .overlay {
                                    ProgressView()
                                }
                        case .success(let image):
                            image
                                .resizable()
                                .aspectRatio(contentMode: .fill)
                                .frame(maxHeight: 250)
                                .clipped()
                                .clipShape(RoundedRectangle(cornerRadius: MistScheme.cardRadius,
                                                            style: .continuous))
                        case .failure:
                            Rectangle()
                                .fill(Color.gray.opacity(0.1))
                                .aspectRatio(16/9, contentMode: .fit)
                                .overlay {
                                    VStack(spacing: 8) {
                                        Image(systemName: "photo")
                                            .font(.largeTitle)
                                        Text("Failed to load image")
                                            .font(.caption)
                                    }
                                    .foregroundStyle(.tertiary)
                                }
                        @unknown default:
                            EmptyView()
                        }
                    }
                    .padding(.horizontal, MistScheme.pad)
                }

                // First where it comes from, then when, and the headline large.
                VStack(alignment: .leading, spacing: 0) {
                    if let feedName = viewModel.feedTitle(forFeedId: article.feedId), !feedName.isEmpty {
                        Text(article.author.map { a in a.isEmpty ? feedName : "\(feedName) (\(a))" } ?? feedName)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(accent.mistInk(dark: mist.isDark))
                            .lineLimit(2)
                    }

                    if let pubDate = article.pubDate?.int64Value {
                        Text(formatDate(pubDate).uppercased())
                            .font(.system(size: 11, weight: .semibold))
                            .tracking(0.5)
                            .foregroundStyle(mist.secondary)
                            .padding(.top, 5)
                    }

                    Text(article.title ?? String(localized: "Untitled"))
                        .font(.system(size: 30, weight: .bold))
                        .tracking(-1)
                        .foregroundStyle(mist.label)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, 14)
                }
                .padding(.horizontal, MistScheme.pad + 6)

                // Body content with inline images (filter duplicate featured image)
                if let body = fullBody {
                    HTMLContentView(
                        html: body,
                        // Both candidates, not only the one that ended up in the header: the body may
                        // carry the other.
                        featuredImageURLs: [article.mediaThumbnail, article.enclosureLink]
                            .compactMap { $0 }
                            .filter { !$0.isEmpty }
                    )
                    .padding(.horizontal, MistScheme.pad + 6)
                }

                Spacer(minLength: 32)
            }
            .padding(.top, featuredImageURL == nil ? 16 : 0)
        }
        // The links inside the article.
        .environment(\.openURL, OpenURLAction { url in
            openLink(url)
            return .handled
        })
        .background { MistBackground(spansSplitView: true) }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .bottomBar) {
                // Toggle read
                Button {
                    viewModel.toggleItemRead(itemId: article.id, isCurrentlyRead: !currentArticle.unread)
                } label: {
                    Image(systemName: currentArticle.unread ? "envelope.badge" : "envelope.open")
                }

                // Toggle starred
                Button {
                    viewModel.toggleItemStarred(itemId: article.id, isCurrentlyStarred: currentArticle.starred)
                } label: {
                    Image(systemName: currentArticle.starred ? "star.fill" : "star")
                        .foregroundStyle(currentArticle.starred ? .yellow : .secondary)
                }

                // Previous article
                Button {
                    if hasPreviousArticle {
                        let previousArticle = articles[currentIndex - 1]
                        onNavigateToArticle?(previousArticle)
                    }
                } label: {
                    Image(systemName: "chevron.left")
                }
                .disabled(!hasPreviousArticle)

                // Next article
                Button {
                    if hasNextArticle {
                        let nextArticle = articles[currentIndex + 1]
                        onNavigateToArticle?(nextArticle)
                    }
                } label: {
                    Image(systemName: "chevron.right")
                }
                .disabled(!hasNextArticle)

                Spacer()

                // Share
                if let urlString = article.url, let url = URL(string: urlString) {
                    ShareLink(item: url) {
                        Image(systemName: "square.and.arrow.up")
                    }
                }

                // Open in browser
                Button {
                    if let urlString = article.url, let url = URL(string: urlString) {
                        openLink(url)
                    }
                } label: {
                    Image(systemName: "safari")
                }
                .disabled(article.url == nil)
            }
        }
        .onAppear { viewModel.selectItem(article) }
        .onChange(of: article.id) { _, _ in viewModel.selectItem(article) }
    }

    // Marking as read on open (respecting the setting) is done by the shared ViewModel's
    // `selectItem`, as on Android; it also requests the full body.

    private func formatDate(_ timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }

    /// Opens a link in the app or in the browser, as the News settings say. Only web pages stay in the app:
    /// `SFSafariViewController` raises an exception with any other scheme.
    private func openLink(_ url: URL) {
        let isWebPage = ["http", "https"].contains(url.scheme?.lowercased() ?? "")
        if isWebPage && !viewModel.settings.openInExternalBrowser {
            Task { await URLUtils.presentOnTop(SFSafariViewController(url: url)) }
        } else {
            URLUtils.open(url.absoluteString)
        }
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsArticleDetailView(
            article: NewsItem(
                id: 1,
                guid: "guid",
                guidHash: "hash",
                url: "https://example.com/article",
                title: "Sample Article Title",
                author: "John Doe",
                pubDate: KotlinLong(value: Int64(Date().timeIntervalSince1970)),
                body: "<p>This is a sample article body with some <strong>HTML</strong> content.</p>",
                enclosureMime: nil,
                enclosureLink: nil,
                mediaThumbnail: nil,
                mediaDescription: nil,
                feedId: 1,
                unread: true,
                starred: false,
                lastModified: nil,
                fingerprint: nil,
                rtl: false
            ),
            viewModel: NewsViewModelWrapper()
        )
    }
}
