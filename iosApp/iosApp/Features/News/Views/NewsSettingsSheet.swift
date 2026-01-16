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

/// Image position in article row
enum ArticleImagePosition: String, CaseIterable, Identifiable {
    case right = "right"
    case left = "left"
    case hidden = "hidden"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .right: return "Right"
        case .left: return "Left"
        case .hidden: return "Hidden"
        }
    }

    var icon: String {
        switch self {
        case .right: return "rectangle.righthalf.inset.filled"
        case .left: return "rectangle.lefthalf.inset.filled"
        case .hidden: return "rectangle.slash"
        }
    }
}

/// Image size in article row
enum ArticleImageSize: String, CaseIterable, Identifiable {
    case compact = "compact"
    case large = "large"
    case square = "square"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .compact: return "Compact"
        case .large: return "Large"
        case .square: return "Square"
        }
    }

    var description: String {
        switch self {
        case .compact: return "Small thumbnail"
        case .large: return "Full height image"
        case .square: return "Square thumbnail"
        }
    }
}

/// Folder tap behavior options
enum FolderTapBehavior: String, CaseIterable, Identifiable {
    case chevronOnly = "chevronOnly"
    case entireRow = "entireRow"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .chevronOnly: return "Chevron only"
        case .entireRow: return "Entire row"
        }
    }

    var description: String {
        switch self {
        case .chevronOnly: return "Tap the chevron arrow to expand/collapse the folder. Tap anywhere else on the row to view all articles in the folder."
        case .entireRow: return "Tap anywhere on the folder row to expand/collapse it. Long press (hold) on the folder to view all its articles."
        }
    }

    var icon: String {
        switch self {
        case .chevronOnly: return "chevron.right"
        case .entireRow: return "hand.tap"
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
    @AppStorage("news_dim_read_articles") private var dimReadArticles = false
    @AppStorage("news_image_position") private var imagePosition = ArticleImagePosition.right.rawValue
    @AppStorage("news_image_size") private var imageSize = ArticleImageSize.compact.rawValue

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

    // MARK: - Navigation Settings
    @AppStorage("news_folder_tap_behavior") private var folderTapBehavior = FolderTapBehavior.entireRow.rawValue

    var body: some View {
        NavigationStack {
            Form {
                // MARK: - Display Section
                displaySection

                // MARK: - Navigation Section
                navigationSection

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

            if showThumbnails {
                // Image position picker
                Picker(selection: Binding(
                    get: { ArticleImagePosition(rawValue: imagePosition) ?? .right },
                    set: { imagePosition = $0.rawValue }
                )) {
                    ForEach(ArticleImagePosition.allCases.filter { $0 != .hidden }) { position in
                        Label(position.displayName, systemImage: position.icon)
                            .tag(position)
                    }
                } label: {
                    Label("Image position", systemImage: "arrow.left.arrow.right")
                }

                // Image size picker
                Picker(selection: Binding(
                    get: { ArticleImageSize(rawValue: imageSize) ?? .compact },
                    set: { imageSize = $0.rawValue }
                )) {
                    ForEach(ArticleImageSize.allCases) { size in
                        VStack(alignment: .leading) {
                            Text(size.displayName)
                        }
                        .tag(size)
                    }
                } label: {
                    Label("Image size", systemImage: "aspectratio")
                }
            }

            Toggle("Dim read articles", isOn: $dimReadArticles)
        } header: {
            Label("Display", systemImage: "eye")
        } footer: {
            Text("Customize how articles appear in the list")
        }
    }

    private var navigationSection: some View {
        Section {
            Picker(selection: Binding(
                get: { FolderTapBehavior(rawValue: folderTapBehavior) ?? .entireRow },
                set: { folderTapBehavior = $0.rawValue }
            )) {
                ForEach(FolderTapBehavior.allCases) { behavior in
                    Label(behavior.displayName, systemImage: behavior.icon)
                        .tag(behavior)
                }
            } label: {
                Label("Expand folder by tapping", systemImage: "folder")
            }
        } header: {
            Label("Navigation", systemImage: "hand.point.up.left")
        } footer: {
            let behavior = FolderTapBehavior(rawValue: folderTapBehavior) ?? .entireRow
            Text(behavior.description)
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
