import SwiftUI

// MARK: - App Dimensions

/// Centralized dimensions for consistent UI across the app
enum AppDimensions {
    // MARK: Spacing
    static let spacingLarge: CGFloat = 16

    // MARK: Icon Sizes
    static let iconSizeMedium: CGFloat = 24

    // MARK: Loading Indicator
    static let loadingIndicatorScale: CGFloat = 1.2
}

// MARK: - App Colors

/// Centralized color definitions for consistent theming
enum AppColors {
    // MARK: Nextcloud Brand Colors
    static let nextcloudBlue = Color(hex: "0082c9")

    // MARK: Accent Color Options
    static let accentColorOptions = [
        "0082c9", "317CBA", "4169E1", "9C27B0",
        "E91E63", "F44336", "FF9800", "FFEB3B",
        "4CAF50", "009688", "795548", "607D8B"
    ]
}

// MARK: - App Strings

/// Centralized strings for future localization
enum AppStrings {
    // MARK: Loading Messages
    static let loadingBoards = "Loading boards..."
    static let loadingBookmarks = "Loading bookmarks..."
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
