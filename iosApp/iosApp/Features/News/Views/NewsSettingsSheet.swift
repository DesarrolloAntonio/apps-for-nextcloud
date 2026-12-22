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
        case .markRead: return String(localized: "Mark as read")
        case .star: return String(localized: "Star")
        case .share: return String(localized: "Share")
        case .none: return String(localized: "None")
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

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .right: return String(localized: "Right")
        case .left: return String(localized: "Left")
        }
    }

    var icon: String {
        switch self {
        case .right: return "rectangle.righthalf.inset.filled"
        case .left: return "rectangle.lefthalf.inset.filled"
        }
    }

    /// Convert to Kotlin enum
    var kotlinValue: KotlinImagePosition {
        switch self {
        case .right: return .right
        case .left: return .left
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
        case .compact: return String(localized: "Compact")
        case .large: return String(localized: "Large Rectangular")
        case .square: return String(localized: "Large Square")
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
        case .chevronOnly: return String(localized: "Chevron only")
        case .entireRow: return String(localized: "Entire row")
        }
    }

    var description: String {
        switch self {
        case .chevronOnly: return String(localized: "Tap the chevron arrow to expand/collapse the folder. Tap anywhere else on the row to view all articles in the folder.")
        case .entireRow: return String(localized: "Tap anywhere on the folder row to expand/collapse it. Long press (hold) the folder and choose Open articles to view all its articles.")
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
/// The settings live in the shared ViewModel, not in @AppStorage.
///
/// Styled with **Mist** like the app's Settings (`SettingsFullView`): glass groups with icon rows
/// instead of a `Form`. The bar and its "Done" are native.
struct NewsSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var colorScheme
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
            ScrollView {
                VStack(spacing: 26) {
                    displaySection
                    navigationSection
                    readingSection
                    syncSection
                    articlesSection
                    aboutSection
                }
                .padding(.top, 12)
                .padding(.bottom, 36)
            }
            .scrollIndicators(.hidden)
            .background(MistBackground())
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
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Display"))
            MistGroup {
                MistToggleRow(title: String(localized: "Show thumbnails"), systemImage: "photo", accent: .sky,
                              isOn: Binding(
                                  get: { settings.showThumbnails },
                                  set: { viewModel.updateShowThumbnails($0) }
                              ))

                if settings.showThumbnails {
                    MistRow(title: String(localized: "Image position"), systemImage: "arrow.left.arrow.right", accent: .sky) {
                        Picker("Image position", selection: Binding(
                            get: { ArticleImagePosition.from(settings.imagePosition) },
                            set: { viewModel.updateImagePosition($0.kotlinValue) }
                        )) {
                            ForEach(ArticleImagePosition.allCases) { position in
                                Label(position.displayName, systemImage: position.icon)
                                    .tag(position)
                            }
                        }
                        .pickerStyle(.menu)
                        .labelsHidden()
                        // Keep the value from wrapping onto two lines ("Mark / as read"): if space is
                        // short, the title gives way.
                        .fixedSize()
                    }

                    // Image size picker (Large hidden on iPhone - doesn't fit well)
                    MistRow(title: String(localized: "Image size"), systemImage: "aspectratio", accent: .sky) {
                        Picker("Image size", selection: Binding(
                            get: { ArticleImageSize.from(settings.imageSize) },
                            set: { viewModel.updateImageSize($0.kotlinValue) }
                        )) {
                            ForEach(availableImageSizes) { size in
                                Text(size.displayName).tag(size)
                            }
                        }
                        .pickerStyle(.menu)
                        .labelsHidden()
                        .fixedSize()
                    }
                }

                MistToggleRow(title: String(localized: "Dim read articles"), systemImage: "circle.lefthalf.filled", accent: .lilac,
                              isOn: Binding(
                                  get: { settings.dimReadArticles },
                                  set: { viewModel.updateDimReadArticles($0) }
                              ))

                MistToggleRow(title: String(localized: "Hide empty folders"), systemImage: "folder.badge.minus", accent: .gold,
                              isLast: true,
                              isOn: Binding(
                                  get: { settings.hideEmptyFolders },
                                  set: { viewModel.updateHideEmptyFolders($0) }
                              ))
            }
            MistGroupFooter(String(localized: "Customize how articles appear in the list"))
        }
    }

    private var navigationSection: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Navigation"))
            MistGroup {
                MistRow(title: String(localized: "Expand folder by tapping"), systemImage: "folder", accent: .gold, isLast: true) {
                    Picker("Expand folder by tapping", selection: Binding(
                        get: { FolderTapBehavior.from(settings.folderTapBehavior) },
                        set: { viewModel.updateFolderTapBehavior($0.kotlinValue) }
                    )) {
                        ForEach(FolderTapBehavior.allCases) { behavior in
                            Label(behavior.displayName, systemImage: behavior.icon)
                                .tag(behavior)
                        }
                    }
                    .pickerStyle(.menu)
                    .labelsHidden()
                    .fixedSize()
                }
            }
            MistGroupFooter(FolderTapBehavior.from(settings.folderTapBehavior).description)
        }
    }

    private var readingSection: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Reading"))
            MistGroup {
                MistToggleRow(title: String(localized: "Mark as read when opened"), systemImage: "envelope.open", accent: .sage,
                              isOn: Binding(
                                  get: { settings.markReadOnOpen },
                                  set: { viewModel.updateMarkReadOnOpen($0) }
                              ))

                MistToggleRow(title: String(localized: "Mark as read on scroll"), systemImage: "scroll", accent: .sage,
                              isOn: Binding(
                                  get: { settings.markReadOnScroll },
                                  set: { viewModel.updateMarkReadOnScroll($0) }
                              ))

                MistToggleRow(title: String(localized: "Open links in Safari"), systemImage: "safari", accent: .sky,
                              isLast: true,
                              isOn: Binding(
                                  get: { settings.openInExternalBrowser },
                                  set: { viewModel.updateOpenInExternalBrowser($0) }
                              ))
            }
            MistGroupFooter(settings.markReadOnScroll
                            ? String(localized: "Articles will be marked as read when scrolling past them")
                            : settings.openInExternalBrowser
                            ? String(localized: "Links will open in Safari")
                            : String(localized: "Links will open in the in-app browser"))
        }
    }

    private var syncSection: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Sync"))
            MistGroup {
                MistToggleRow(title: String(localized: "Refresh on app open"), systemImage: "arrow.triangle.2.circlepath",
                              accent: .lilac, isLast: true,
                              isOn: Binding(
                                  get: { settings.refreshOnOpen },
                                  set: { viewModel.updateRefreshOnOpen($0) }
                              ))
            }
            MistGroupFooter(String(localized: "Syncs with your Nextcloud News server"))
        }
    }

    private var articlesSection: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "Articles"))
            MistGroup {
                MistRow(title: String(localized: "Sort order"), systemImage: "arrow.up.arrow.down", accent: .coral) {
                    Picker("Sort order", selection: Binding(
                        get: { ArticleSortOption(settings.sortOption) },
                        set: { viewModel.updateSortOption($0.kotlinValue) }
                    )) {
                        ForEach(ArticleSortOption.allCases, id: \.self) { option in
                            Text(option.title).tag(option)
                        }
                    }
                    .pickerStyle(.menu)
                    .labelsHidden()
                    .fixedSize()
                }

                MistRow(title: String(localized: "Swipe left"), systemImage: "arrow.left", accent: .coral) {
                    swipePicker(String(localized: "Swipe left"), selection: Binding(
                        get: { SwiftNewsSwipeAction.from(settings.swipeLeftAction) },
                        set: { viewModel.updateSwipeLeftAction($0.kotlinValue) }
                    ))
                }

                MistRow(title: String(localized: "Swipe right"), systemImage: "arrow.right", accent: .coral, isLast: true) {
                    swipePicker(String(localized: "Swipe right"), selection: Binding(
                        get: { SwiftNewsSwipeAction.from(settings.swipeRightAction) },
                        set: { viewModel.updateSwipeRightAction($0.kotlinValue) }
                    ))
                }
            }
        }
    }

    private func swipePicker(_ title: String, selection: Binding<SwiftNewsSwipeAction>) -> some View {
        Picker(title, selection: selection) {
            ForEach(SwiftNewsSwipeAction.allCases) { action in
                Label(action.displayName, systemImage: action.icon)
                    .tag(action)
            }
        }
        .pickerStyle(.menu)
        .labelsHidden()
        .fixedSize()
    }

    private var aboutSection: some View {
        VStack(spacing: 0) {
            MistGroupLabel(String(localized: "About"))
            MistGroup {
                MistRow(title: String(localized: "Version"), systemImage: "info.circle.fill", accent: .gold) {
                    Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                        .font(.system(size: 15))
                        .foregroundStyle(MistScheme.current(colorScheme).secondary)
                }

                MistRow(title: String(localized: "Nextcloud News"), systemImage: "newspaper", accent: .coral, isLast: true,
                        action: { openURL(URL(string: "https://apps.nextcloud.com/apps/news")!) }) {
                    Image(systemName: "arrow.up.right.square")
                        .foregroundStyle(MistScheme.current(colorScheme).tertiary)
                }
            }
        }
    }
}

// MARK: - Previews

#Preview {
    NewsSettingsSheet(viewModel: NewsViewModelWrapper())
        .environmentObject(ThemeManager())
}
