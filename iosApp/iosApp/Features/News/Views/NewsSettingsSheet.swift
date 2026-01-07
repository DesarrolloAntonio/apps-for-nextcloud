import SwiftUI
import ComposeApp

/// Swipe action options for articles
enum NewsSwipeAction: String, CaseIterable, Identifiable {
    case markRead = "markRead"
    case star = "star"
    case share = "share"
    case none = "none"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .markRead: return "Mark as read"
        case .star: return "Star"
        case .share: return "Share"
        case .none: return "None"
        }
    }

    var icon: String {
        switch self {
        case .markRead: return "checkmark.circle"
        case .star: return "star"
        case .share: return "square.and.arrow.up"
        case .none: return "minus.circle"
        }
    }
}

/// Settings sheet for News app configuration
/// Based on NEWS_SETTINGS_ANALYSIS.md - MVP features
struct NewsSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var themeManager: ThemeManager

    // MARK: - Display Settings (MVP)
    @AppStorage("news_show_thumbnails") private var showThumbnails = true
    @AppStorage("news_dim_read_articles") private var dimReadArticles = false // v1.1 but easy to add

    // MARK: - Reading Settings (MVP)
    @AppStorage("news_mark_read_on_open") private var markReadOnOpen = true
    @AppStorage("news_open_in_safari") private var openInSafari = false

    // MARK: - Sync Settings (MVP)
    @AppStorage("news_refresh_on_open") private var refreshOnOpen = true
    @AppStorage("news_refresh_interval") private var refreshInterval = 30 // minutes

    // MARK: - Article Settings (MVP)
    @AppStorage("news_sort_newest_first") private var sortNewestFirst = true
    @AppStorage("news_swipe_left") private var swipeLeftAction = NewsSwipeAction.star.rawValue
    @AppStorage("news_swipe_right") private var swipeRightAction = NewsSwipeAction.markRead.rawValue

    var body: some View {
        NavigationStack {
            Form {
                // MARK: - Display Section
                displaySection

                // MARK: - Reading Section
                readingSection

                // MARK: - Sync Section
                syncSection

                // MARK: - Articles Section
                articlesSection

                // MARK: - Actions Section
                actionsSection

                // MARK: - About Section
                aboutSection
            }
            .navigationTitle("News Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        dismiss()
                    }
                    .foregroundStyle(themeManager.accentColor)
                }
            }
        }
    }

    // MARK: - Sections

    private var displaySection: some View {
        Section {
            Toggle("Show thumbnails", isOn: $showThumbnails)

            Toggle("Dim read articles", isOn: $dimReadArticles)
        } header: {
            Label("Display", systemImage: "eye")
        } footer: {
            Text("Customize how articles appear in the list")
        }
    }

    private var readingSection: some View {
        Section {
            Toggle("Mark as read when opened", isOn: $markReadOnOpen)

            Toggle("Open links in Safari", isOn: $openInSafari)
        } header: {
            Label("Reading", systemImage: "book")
        } footer: {
            Text(openInSafari
                 ? "Links will open in Safari"
                 : "Links will open in the in-app browser")
        }
    }

    private var syncSection: some View {
        Section {
            Toggle("Refresh on app open", isOn: $refreshOnOpen)

            Picker("Auto refresh interval", selection: $refreshInterval) {
                Text("15 minutes").tag(15)
                Text("30 minutes").tag(30)
                Text("1 hour").tag(60)
                Text("2 hours").tag(120)
            }
        } header: {
            Label("Sync", systemImage: "arrow.triangle.2.circlepath")
        } footer: {
            Text("Syncs with your Nextcloud News server")
        }
    }

    private var articlesSection: some View {
        Section {
            Picker("Sort order", selection: $sortNewestFirst) {
                Text("Newest first").tag(true)
                Text("Oldest first").tag(false)
            }

            // Swipe left action
            Picker(selection: Binding(
                get: { NewsSwipeAction(rawValue: swipeLeftAction) ?? .star },
                set: { swipeLeftAction = $0.rawValue }
            )) {
                ForEach(NewsSwipeAction.allCases) { action in
                    Label(action.displayName, systemImage: action.icon)
                        .tag(action)
                }
            } label: {
                HStack {
                    Image(systemName: "arrow.left")
                        .foregroundStyle(.secondary)
                    Text("Swipe left")
                }
            }

            // Swipe right action
            Picker(selection: Binding(
                get: { NewsSwipeAction(rawValue: swipeRightAction) ?? .markRead },
                set: { swipeRightAction = $0.rawValue }
            )) {
                ForEach(NewsSwipeAction.allCases) { action in
                    Label(action.displayName, systemImage: action.icon)
                        .tag(action)
                }
            } label: {
                HStack {
                    Image(systemName: "arrow.right")
                        .foregroundStyle(.secondary)
                    Text("Swipe right")
                }
            }
        } header: {
            Label("Articles", systemImage: "doc.text")
        }
    }

    private var actionsSection: some View {
        Section {
            Button(role: .destructive) {
                // TODO: Implement mark all as read via ViewModel
            } label: {
                Label("Mark all as read", systemImage: "checkmark.circle")
            }
        } header: {
            Label("Actions", systemImage: "bolt")
        }
    }

    private var aboutSection: some View {
        Section {
            HStack {
                Text("Version")
                Spacer()
                Text("1.0.0")
                    .foregroundStyle(.secondary)
            }

            Link(destination: URL(string: "https://apps.nextcloud.com/apps/news")!) {
                HStack {
                    Text("Nextcloud News")
                    Spacer()
                    Image(systemName: "arrow.up.right.square")
                        .foregroundStyle(.secondary)
                }
            }
            .foregroundStyle(.primary)
        } header: {
            Label("About", systemImage: "info.circle")
        }
    }
}

// MARK: - Previews

#Preview {
    NewsSettingsSheet()
        .environmentObject(ThemeManager())
}
