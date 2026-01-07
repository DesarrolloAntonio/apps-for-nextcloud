import SwiftUI
import ComposeApp

/// Articles list view - displays news items from a feed, folder, or filter
struct NewsArticlesView: View {
    let feed: NewsFeed?
    let folder: NewsFolder?
    @ObservedObject var viewModel: NewsViewModelWrapper
    @State private var selectedArticle: NewsItem?

    init(feed: NewsFeed? = nil, folder: NewsFolder? = nil, viewModel: NewsViewModelWrapper) {
        self.feed = feed
        self.folder = folder
        self.viewModel = viewModel
    }

    var title: String {
        feed?.title ?? folder?.name ?? "Articles"
    }

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.items.isEmpty {
                loadingView
            } else if viewModel.items.isEmpty {
                emptyStateView
            } else {
                articleListContent
            }
        }
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .refreshable {
            viewModel.refresh()
        }
        .navigationDestination(item: $selectedArticle) { article in
            NewsArticleDetailView(article: article, viewModel: viewModel)
        }
        .onAppear {
            if let feed = feed {
                viewModel.selectFeed(feed)
            } else if let folder = folder {
                viewModel.selectFolder(folder)
            }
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

    private var articleListContent: some View {
        List {
            ForEach(viewModel.items, id: \.id) { article in
                ArticleRowView(article: article) {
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
    }
}

// MARK: - Article Row View

struct ArticleRowView: View {
    let article: NewsItem
    let onTap: () -> Void

    /// Get the thumbnail URL from mediaThumbnail or enclosureLink (if image)
    private var thumbnailURL: URL? {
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
        Button(action: onTap) {
            HStack(alignment: .top, spacing: 12) {
                // Unread indicator
                if article.unread {
                    Circle()
                        .fill(Color.accentColor)
                        .frame(width: 8, height: 8)
                        .padding(.top, 6)
                }

                // Text content
                VStack(alignment: .leading, spacing: 4) {
                    // Title
                    Text(article.title ?? "Untitled")
                        .font(.headline)
                        .foregroundStyle(.primary)
                        .lineLimit(2)
                        .fontWeight(article.unread ? .semibold : .regular)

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
                            .lineLimit(2)
                    }
                }

                Spacer()

                // Thumbnail image
                if let url = thumbnailURL {
                    AsyncImage(url: url) { phase in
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
                    .frame(width: 80, height: 60)
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                }

                // Star indicator (if no thumbnail or alongside)
                if article.starred && thumbnailURL == nil {
                    Image(systemName: "star.fill")
                        .foregroundStyle(.yellow)
                        .font(.caption)
                }
            }
            .overlay(alignment: .topTrailing) {
                // Star indicator overlaid on thumbnail
                if article.starred && thumbnailURL != nil {
                    Image(systemName: "star.fill")
                        .foregroundStyle(.yellow)
                        .font(.caption)
                        .padding(4)
                        .background(.ultraThinMaterial, in: Circle())
                        .offset(x: 4, y: -4)
                }
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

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
