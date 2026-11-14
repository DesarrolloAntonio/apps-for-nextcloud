import SwiftUI
import ComposeApp

/// Detail view for a news article
struct NewsArticleDetailView: View {
    let article: NewsItem
    let articles: [NewsItem]  // Full list for navigation
    let currentIndex: Int     // Current position in list
    @ObservedObject var viewModel: NewsViewModelWrapper
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent

    /// Callback to navigate to another article
    var onNavigateToArticle: ((NewsItem) -> Void)?

    /// Live article state from ViewModel (updates when read/starred changes)
    private var currentArticle: NewsItem {
        viewModel.items.first { $0.id == article.id } ?? article
    }

    /// F3 (QA 2026-11-13): las listas traen el cuerpo recortado a 500 caracteres (`NewsItemDao`), y
    /// aquí se pintaba ese recorte: el artículo acababa a media palabra («la "segur») o en el primer
    /// enlace («Hoy, con»). El cuerpo entero lo trae `selectItem` del ViewModel compartido —lo mismo
    /// que hace Android—; mientras llega, se enseña el de la lista.
    private var fullBody: String? {
        if let selected = viewModel.selectedItem, selected.id == article.id, let body = selected.body {
            return body
        }
        return article.body
    }

    // Convenience init for backward compatibility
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

                // Cabecera al modo del lienzo: primero de dónde viene, luego cuándo, y el titular
                // en grande. Antes el título iba de primero en `title2` y la procedencia se
                // resolvía con dos `Label` de icono; el feed no se decía en ninguna parte.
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

                    Text(article.title ?? "Untitled")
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
                        // Las dos candidatas, no sólo la que acabó de cabecera: el cuerpo puede
                        // traer la otra.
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
                        openURL(url)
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

    // IOS-10 (marcar leído al abrir respetando el ajuste) lo hace ahora `selectItem` del ViewModel
    // compartido, igual que en Android: antes iOS lo hacía a mano aquí y no pedía el cuerpo entero.

    private func formatDate(_ timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }

    private func stripHTML(_ html: String) -> String {
        html.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .decodingHTMLEntities()
            .trimmingCharacters(in: .whitespacesAndNewlines)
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
