import SwiftUI

// MARK: - App Dimensions

/// Centralized dimensions for consistent UI across the app
enum AppDimensions {
    // MARK: Corner Radius
    static let cornerRadiusSmall: CGFloat = 8
    static let cornerRadiusMedium: CGFloat = 12
    static let cornerRadiusLarge: CGFloat = 16

    // MARK: Padding
    static let paddingSmall: CGFloat = 4
    static let paddingMedium: CGFloat = 8
    static let paddingStandard: CGFloat = 12
    static let paddingLarge: CGFloat = 16
    static let paddingExtraLarge: CGFloat = 20

    // MARK: Spacing
    static let spacingSmall: CGFloat = 4
    static let spacingMedium: CGFloat = 8
    static let spacingStandard: CGFloat = 12
    static let spacingLarge: CGFloat = 16

    // MARK: Icon Sizes
    static let iconSizeSmall: CGFloat = 20
    static let iconSizeMedium: CGFloat = 24
    static let iconSizeLarge: CGFloat = 32
    static let iconSizeExtraLarge: CGFloat = 40

    // MARK: Column Widths (Kanban boards)
    static let columnWidthCompact: CGFloat = 280
    static let columnWidthRegular: CGFloat = 340

    // MARK: Avatar Sizes
    static let avatarSizeSmall: CGFloat = 22
    static let avatarSizeMedium: CGFloat = 28
    static let avatarSizeLarge: CGFloat = 50

    // MARK: Loading Indicator
    static let loadingIndicatorScale: CGFloat = 1.2

    // MARK: Filter Bar
    static let filterBarWidth: CGFloat = 220
    static let filterBarHeight: CGFloat = 44

    // MARK: Card Image
    static let cardImageHeight: CGFloat = 90
}

// MARK: - App Colors

/// Centralized color definitions for consistent theming
enum AppColors {
    // MARK: Background Colors (Dark Mode)
    static let backgroundDarkPrimary = Color(hex: "000000")
    static let backgroundDarkSecondary = Color(hex: "1C1C1E")
    static let backgroundDarkTertiary = Color(hex: "2C2C2E")
    static let backgroundDarkQuaternary = Color(hex: "3A3A3C")

    // MARK: Background Colors (Light Mode)
    static let backgroundLightPrimary = Color.white
    static let backgroundLightSecondary = Color(hex: "F3F6FF")
    static let backgroundLightTertiary = Color(hex: "E8EDFF")
    static let backgroundLightQuaternary = Color(hex: "F2F2F7")

    // MARK: Nextcloud Brand Colors
    static let nextcloudBlue = Color(hex: "0082c9")
    static let nextcloudBlueLight = Color(hex: "317CBA")
    static let nextcloudBlueDark = Color(hex: "4169E1")

    // MARK: Semantic Colors
    static let success = Color.green
    static let warning = Color.orange
    static let error = Color.red
    static let info = Color.blue

    // MARK: Avatar Colors (for user initials)
    static let avatarColors = [
        "0082c9", "317CBA", "4169E1", "9C27B0",
        "E91E63", "4CAF50", "FF9800", "795548"
    ]

    // MARK: Accent Color Options
    static let accentColorOptions = [
        "0082c9", "317CBA", "4169E1", "9C27B0",
        "E91E63", "F44336", "FF9800", "FFEB3B",
        "4CAF50", "009688", "795548", "607D8B"
    ]

    /// Get a deterministic color from a string (for avatars)
    static func colorForString(_ string: String) -> String {
        let hash = abs(string.hashValue) % avatarColors.count
        return avatarColors[hash]
    }
}

// MARK: - App Strings

/// Centralized strings for future localization
enum AppStrings {
    // MARK: Loading Messages
    static let loadingBoards = "Loading boards..."
    static let loadingArticles = "Loading articles..."
    static let loadingBookmarks = "Loading bookmarks..."
    static let loadingFeeds = "Loading feeds..."
    static let loadingCards = "Loading upcoming cards..."
    static let loadingBoard = "Loading board..."
    static let loadingNotes = "Loading notes..."

    // MARK: Empty State Titles
    static let noBoards = "No Boards"
    static let noArticles = "No Articles"
    static let noBookmarks = "No Bookmarks"
    static let noFeeds = "No Feeds"
    static let noStacks = "No Stacks"
    static let noUpcomingCards = "No Upcoming Cards"
    static let noNotes = "No Notes"

    // MARK: Empty State Descriptions
    static let createFirstBoard = "Create your first board to get started organizing your tasks."
    static let noArticlesInFeed = "No articles found in this feed"
    static let createFirstBookmark = "Add your first bookmark to get started."
    static let addFirstFeed = "Add your first RSS feed to get started"
    static let createFirstStack = "Create your first stack to start organizing cards."
    static let noCardsWithDueDates = "You don't have any cards with due dates.\nAdd due dates to your cards to see them here."
    static let createFirstNote = "Tap the pencil button to create your first note."

    // MARK: Button Labels
    static let createBoard = "Create Board"
    static let addBookmark = "Add Bookmark"
    static let addFeed = "Add Feed"
    static let addStack = "Add Stack"
    static let createNote = "Create Note"
}

// MARK: - Animation Durations

enum AppAnimations {
    static let fast: Double = 0.15
    static let standard: Double = 0.25
    static let slow: Double = 0.35
    static let spring = Animation.spring(response: 0.3)
}
