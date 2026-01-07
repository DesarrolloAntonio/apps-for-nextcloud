import SwiftUI
import ComposeApp

/// Main feeds list view for News (iPhone) - displays RSS feeds and folders
struct NewsFeedsView: View {
    @EnvironmentObject private var themeManager: ThemeManager
    @StateObject private var viewModel = NewsViewModelWrapper()
    @State private var searchText = ""
    @State private var selectedFeed: NewsFeed?
    @State private var showAddFeedSheet = false
    @State private var showSettingsSheet = false
    @State private var showAllArticles = false

    var body: some View {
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
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .background(backgroundGradient)
        .navigationTitle("News")
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button {
                    showAddFeedSheet = true
                } label: {
                    Image(systemName: "plus")
                }

                Button {
                    showSettingsSheet = true
                } label: {
                    Image(systemName: "gearshape")
                }
            }
        }
        .searchable(text: $searchText, prompt: "Search feeds")
        .onChange(of: searchText) { _, newValue in
            viewModel.updateSearchQuery(newValue)
        }
        .refreshable {
            viewModel.refresh()
        }
        .navigationDestination(isPresented: $showAllArticles) {
            NewsArticlesView(feed: nil, viewModel: viewModel)
        }
        .navigationDestination(item: $selectedFeed) { feed in
            NewsArticlesView(feed: feed, viewModel: viewModel)
        }
        .sheet(isPresented: $showAddFeedSheet) {
            AddFeedSheet { url, folderId in
                viewModel.createFeed(url: url, folderId: folderId)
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

    // MARK: - Quick Filters Section

    private var quickFiltersSection: some View {
        Section {
            // All Articles row (like Upcoming Cards in Deck)
            Button {
                viewModel.updateFilter(.all)
                viewModel.clearSelection()
                showAllArticles = true
            } label: {
                allArticlesRow
            }
            .buttonStyle(.plain)

            // Unread filter
            Button {
                viewModel.updateFilter(.unread)
                showAllArticles = true
            } label: {
                filterRow(
                    title: "Unread",
                    icon: "circle.fill",
                    iconColor: .accentColor,
                    count: viewModel.totalUnreadCount
                )
            }
            .buttonStyle(.plain)

            // Starred filter
            Button {
                viewModel.updateFilter(.starred)
                showAllArticles = true
            } label: {
                filterRow(
                    title: "Starred",
                    icon: "star.fill",
                    iconColor: .yellow,
                    count: viewModel.totalStarredCount
                )
            }
            .buttonStyle(.plain)
        }
        .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
    }

    private var allArticlesRow: some View {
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

            Image(systemName: "chevron.right")
                .font(.caption)
                .foregroundStyle(.white.opacity(0.6))
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(themeManager.accentColor)
        )
    }

    private func filterRow(
        title: String,
        icon: String,
        iconColor: Color,
        count: Int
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

            Image(systemName: "chevron.right")
                .font(.caption)
                .foregroundStyle(.tertiary)
        }
        .padding(.vertical, 12)
        .padding(.horizontal, 12)
        .background(
            RoundedRectangle(cornerRadius: 12)
                .fill(Color(.systemBackground))
        )
    }

    // MARK: - Feeds Section

    private var feedsSection: some View {
        Section("Feeds") {
            ForEach(viewModel.filteredFeeds, id: \.id) { feed in
                Button {
                    selectedFeed = feed
                } label: {
                    HStack {
                        FeedRowView(
                            feed: feed,
                            isSelected: false,
                            onDelete: {
                                viewModel.deleteFeed(feedId: feed.id)
                            }
                        )

                        // Chevron for navigation on iPhone
                        Image(systemName: "chevron.right")
                            .font(.caption)
                            .foregroundStyle(.tertiary)
                            .padding(.trailing, 8)
                    }
                }
                .buttonStyle(.plain)
            }
        }
        .listRowInsets(EdgeInsets(top: 4, leading: 16, bottom: 4, trailing: 16))
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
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
}

// MARK: - Add Feed Sheet

struct AddFeedSheet: View {
    @Environment(\.dismiss) private var dismiss
    @State private var feedUrl = ""
    let onCreate: (String, Int64?) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Feed URL", text: $feedUrl)
                        .keyboardType(.URL)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                        .textInputAutocapitalization(.never)
                } header: {
                    Text("RSS Feed URL")
                } footer: {
                    Text("Enter the URL of an RSS or Atom feed")
                }
            }
            .navigationTitle("Add Feed")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add") {
                        onCreate(feedUrl, nil)
                        dismiss()
                    }
                    .disabled(feedUrl.isEmpty)
                }
            }
        }
    }
}

// MARK: - Previews

#Preview {
    NavigationStack {
        NewsFeedsView()
    }
    .environmentObject(ThemeManager())
}
