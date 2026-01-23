import SwiftUI
import ComposeApp

/// Swipe action options for articles (Swift side - for UI display)
enum SwiftNewsSwipeAction: String, CaseIterable, Identifiable {
    case markRead = "MARK_READ"
    case star = "STAR"
    case share = "SHARE"
    case none = "NONE"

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

    /// Convert to Kotlin enum
    var kotlinValue: KotlinSwipeAction {
        switch self {
        case .markRead: return .markRead
        case .star: return .star
        case .share: return .share
        case .none: return .none
        }
    }

    /// Create from Kotlin enum
    static func from(_ kotlin: KotlinSwipeAction) -> SwiftNewsSwipeAction {
        switch kotlin {
        case .markRead: return .markRead
        case .star: return .star
        case .share: return .share
        case .none: return .none
        default: return .markRead
        }
    }
}

/// Image position in article row
enum ArticleImagePosition: String, CaseIterable, Identifiable {
    case right = "RIGHT"
    case left = "LEFT"
    case hidden = "HIDDEN"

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

    /// Convert to Kotlin enum
    var kotlinValue: KotlinImagePosition {
        switch self {
        case .right: return .right
        case .left: return .left
        case .hidden: return .right // No hidden in Kotlin, default to right
        }
    }

    /// Create from Kotlin enum
    static func from(_ kotlin: KotlinImagePosition) -> ArticleImagePosition {
        switch kotlin {
        case .right: return .right
        case .left: return .left
        default: return .right
        }
    }
}

/// Image size in article row
enum ArticleImageSize: String, CaseIterable, Identifiable {
    case compact = "COMPACT"
    case large = "LARGE"
    case square = "SQUARE"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .compact: return "Compact"
        case .large: return "Large Rectangular"
        case .square: return "Large Square"
        }
    }

    var description: String {
        switch self {
        case .compact: return "Small thumbnail"
        case .large: return "Full height image"
        case .square: return "Square thumbnail"
        }
    }

    /// Convert to Kotlin enum
    var kotlinValue: KotlinImageSize {
        switch self {
        case .compact: return .compact
        case .large: return .large
        case .square: return .square
        }
    }

    /// Create from Kotlin enum
    static func from(_ kotlin: KotlinImageSize) -> ArticleImageSize {
        switch kotlin {
        case .compact: return .compact
        case .large: return .large
        case .square: return .square
        default: return .compact
        }
    }
}

/// Folder tap behavior options
enum FolderTapBehavior: String, CaseIterable, Identifiable {
    case chevronOnly = "CHEVRON_ONLY"
    case entireRow = "ENTIRE_ROW"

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

    /// Convert to Kotlin enum
    var kotlinValue: KotlinFolderTapBehavior {
        switch self {
        case .chevronOnly: return .chevronOnly
        case .entireRow: return .entireRow
        }
    }

    /// Create from Kotlin enum
    static func from(_ kotlin: KotlinFolderTapBehavior) -> FolderTapBehavior {
        switch kotlin {
        case .chevronOnly: return .chevronOnly
        case .entireRow: return .entireRow
        default: return .entireRow
        }
    }
}

/// Settings sheet for News app configuration
/// Now uses shared ViewModel settings instead of @AppStorage
struct NewsSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var themeManager: ThemeManager
    @ObservedObject var viewModel: NewsViewModelWrapper

    // Convenience computed properties from shared settings
    private var settings: NewsSettings { viewModel.settings }

    /// Available image sizes - Large is hidden on iPhone (doesn't fit well)
    private var availableImageSizes: [ArticleImageSize] {
        if UIDevice.current.userInterfaceIdiom == .phone {
            return [.compact, .square]
        }
        return ArticleImageSize.allCases
    }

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
            Toggle("Show thumbnails", isOn: Binding(
                get: { settings.showThumbnails },
                set: { viewModel.updateShowThumbnails($0) }
            ))

            if settings.showThumbnails {
                // Image position picker
                Picker(selection: Binding(
                    get: { ArticleImagePosition.from(settings.imagePosition) },
                    set: { viewModel.updateImagePosition($0.kotlinValue) }
                )) {
                    ForEach(ArticleImagePosition.allCases.filter { $0 != .hidden }) { position in
                        Label(position.displayName, systemImage: position.icon)
                            .tag(position)
                    }
                } label: {
                    Label("Image position", systemImage: "arrow.left.arrow.right")
                }

                // Image size picker (Large hidden on iPhone - doesn't fit well)
                Picker(selection: Binding(
                    get: { ArticleImageSize.from(settings.imageSize) },
                    set: { viewModel.updateImageSize($0.kotlinValue) }
                )) {
                    ForEach(availableImageSizes) { size in
                        VStack(alignment: .leading) {
                            Text(size.displayName)
                        }
                        .tag(size)
                    }
                } label: {
                    Label("Image size", systemImage: "aspectratio")
                }
            }

            Toggle("Dim read articles", isOn: Binding(
                get: { settings.dimReadArticles },
                set: { viewModel.updateDimReadArticles($0) }
            ))

            Toggle("Hide empty folders", isOn: Binding(
                get: { settings.hideEmptyFolders },
                set: { viewModel.updateHideEmptyFolders($0) }
            ))
        } header: {
            Label("Display", systemImage: "eye")
        } footer: {
            Text("Customize how articles appear in the list")
        }
    }

    private var navigationSection: some View {
        Section {
            Picker(selection: Binding(
                get: { FolderTapBehavior.from(settings.folderTapBehavior) },
                set: { viewModel.updateFolderTapBehavior($0.kotlinValue) }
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
            Text(FolderTapBehavior.from(settings.folderTapBehavior).description)
        }
    }

    private var readingSection: some View {
        Section {
            Toggle("Mark as read when opened", isOn: Binding(
                get: { settings.markReadOnOpen },
                set: { viewModel.updateMarkReadOnOpen($0) }
            ))

            Toggle("Mark as read on scroll", isOn: Binding(
                get: { settings.markReadOnScroll },
                set: { viewModel.updateMarkReadOnScroll($0) }
            ))

            Toggle("Open links in Safari", isOn: Binding(
                get: { settings.openInExternalBrowser },
                set: { viewModel.updateOpenInExternalBrowser($0) }
            ))
        } header: {
            Label("Reading", systemImage: "book")
        } footer: {
            Text(settings.markReadOnScroll
                 ? "Articles will be marked as read when scrolling past them"
                 : settings.openInExternalBrowser
                 ? "Links will open in Safari"
                 : "Links will open in the in-app browser")
        }
    }

    private var syncSection: some View {
        Section {
            Toggle("Refresh on app open", isOn: Binding(
                get: { settings.refreshOnOpen },
                set: { viewModel.updateRefreshOnOpen($0) }
            ))

            Picker("Auto refresh interval", selection: Binding(
                get: { Int(settings.refreshIntervalMinutes) },
                set: { viewModel.updateRefreshIntervalMinutes(Int32($0)) }
            )) {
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
            Picker("Sort order", selection: Binding(
                get: { settings.sortNewestFirst },
                set: { viewModel.updateSortNewestFirst($0) }
            )) {
                Text("Newest first").tag(true)
                Text("Oldest first").tag(false)
            }

            // Swipe left action
            Picker(selection: Binding(
                get: { SwiftNewsSwipeAction.from(settings.swipeLeftAction) },
                set: { viewModel.updateSwipeLeftAction($0.kotlinValue) }
            )) {
                ForEach(SwiftNewsSwipeAction.allCases) { action in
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
                get: { SwiftNewsSwipeAction.from(settings.swipeRightAction) },
                set: { viewModel.updateSwipeRightAction($0.kotlinValue) }
            )) {
                ForEach(SwiftNewsSwipeAction.allCases) { action in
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
                viewModel.markAllRead()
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
    NewsSettingsSheet(viewModel: NewsViewModelWrapper())
        .environmentObject(ThemeManager())
}
