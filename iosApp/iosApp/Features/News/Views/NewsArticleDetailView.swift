import SwiftUI
import ComposeApp

/// Detail view for a news article
struct NewsArticleDetailView: View {
    let article: NewsItem
    @ObservedObject var viewModel: NewsViewModelWrapper
    @Environment(\.openURL) private var openURL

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
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                // Featured image
                if let url = featuredImageURL {
                    AsyncImage(url: url) { phase in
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
                }

                // Header
                VStack(alignment: .leading, spacing: 8) {
                    Text(article.title ?? "Untitled")
                        .font(.title2)
                        .fontWeight(.bold)

                    HStack(spacing: 12) {
                        if let author = article.author, !author.isEmpty {
                            Label(author, systemImage: "person")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }

                        if let pubDate = article.pubDate?.int64Value {
                            Label(formatDate(pubDate), systemImage: "calendar")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(.horizontal)

                Divider()

                // Body content
                if let body = article.body {
                    Text(stripHTML(body))
                        .font(.body)
                        .padding(.horizontal)
                }

                // Open in browser button
                if let urlString = article.url, let url = URL(string: urlString) {
                    Button {
                        openURL(url)
                    } label: {
                        Label("Open in Browser", systemImage: "safari")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .padding(.horizontal)
                    .padding(.top, 16)
                }

                Spacer(minLength: 32)
            }
            .padding(.top, featuredImageURL == nil ? 16 : 0)
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                HStack(spacing: 16) {
                    // Star button
                    Button {
                        viewModel.toggleItemStarred(itemId: article.id, isCurrentlyStarred: article.starred)
                    } label: {
                        Image(systemName: article.starred ? "star.fill" : "star")
                            .foregroundStyle(article.starred ? .yellow : .primary)
                    }

                    // Share button
                    if let urlString = article.url, let url = URL(string: urlString) {
                        ShareLink(item: url) {
                            Image(systemName: "square.and.arrow.up")
                        }
                    }
                }
            }
        }
        .onAppear {
            // Mark as read when viewing
            if article.unread {
                viewModel.toggleItemRead(itemId: article.id, isCurrentlyRead: false)
            }
        }
    }

    private func formatDate(_ timestamp: Int64) -> String {
        let date = Date(timeIntervalSince1970: Double(timestamp))
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        return formatter.string(from: date)
    }

    private func stripHTML(_ html: String) -> String {
        html.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            .replacingOccurrences(of: "&nbsp;", with: " ")
            .replacingOccurrences(of: "&amp;", with: "&")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&#39;", with: "'")
            .replacingOccurrences(of: "&quot;", with: "\"")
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
