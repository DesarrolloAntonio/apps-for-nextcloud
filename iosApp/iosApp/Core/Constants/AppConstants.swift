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
    static let loadingBoards = String(localized: "Loading boards...")
    static let loadingBookmarks = String(localized: "Loading bookmarks...")
    static let loadingCards = String(localized: "Loading upcoming cards...")
    static let loadingBoard = String(localized: "Loading board...")
    static let loadingNotes = String(localized: "Loading notes...")

    // MARK: Empty State Titles
    static let noBoards = String(localized: "No Boards")
    static let noBookmarks = String(localized: "No Bookmarks")
    static let noFeeds = String(localized: "No Feeds")
    static let noStacks = String(localized: "No Lists")
    static let noUpcomingCards = String(localized: "No Upcoming Cards")
    static let noNotes = String(localized: "No Notes")

    // MARK: Empty State Descriptions
    static let createFirstBoard = String(localized: "Create your first board to get started organizing your tasks.")
    static let createFirstBookmark = String(localized: "Add your first bookmark to get started.")
    static let addFirstFeed = String(localized: "Add your first RSS feed to get started")
    static let createFirstStack = String(localized: "Create your first list to start adding cards.")
    static let noPermissionToAddStack = String(localized: "This board has no lists yet, and you don't have permission to add one.")
    static let noCardsWithDueDates = String(localized: "You don't have any cards with due dates.\nAdd due dates to your cards to see them here.")
    static let createFirstNote = String(localized: "Tap the pencil button to create your first note.")

    // MARK: Failed Loads
    static let couldNotLoad = String(localized: "Couldn't load")

    // MARK: Button Labels
    static let retry = String(localized: "Retry")
    static let createBoard = String(localized: "Create Board")
    static let addBookmark = String(localized: "Add Bookmark")
    static let addFeed = String(localized: "Add Feed")
    static let addStack = String(localized: "Add List")
    static let createNote = String(localized: "Create Note")
}
