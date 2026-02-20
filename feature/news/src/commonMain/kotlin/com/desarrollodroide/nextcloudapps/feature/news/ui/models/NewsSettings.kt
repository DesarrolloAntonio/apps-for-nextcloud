package com.desarrollodroide.nextcloudapps.feature.news.ui.models

/**
 * News app settings model matching iOS implementation
 */
data class NewsSettings(
    // Display Settings
    val showThumbnails: Boolean = true,
    val dimReadArticles: Boolean = false,
    val imagePosition: ImagePosition = ImagePosition.RIGHT,
    val imageSize: ImageSize = ImageSize.COMPACT,
    val hideEmptyFolders: Boolean = false,

    // Navigation Settings
    val folderTapBehavior: FolderTapBehavior = FolderTapBehavior.ENTIRE_ROW,

    // Reading Settings
    val markReadOnOpen: Boolean = true,
    val markReadOnScroll: Boolean = false,
    val openInExternalBrowser: Boolean = false,

    // Sync Settings
    val refreshOnOpen: Boolean = true,

    // Article Settings
    val sortNewestFirst: Boolean = true,
    val sortOption: NewsSortOption = NewsSortOption.NEWEST_FIRST,
    val swipeLeftAction: NewsSwipeAction = NewsSwipeAction.STAR,
    val swipeRightAction: NewsSwipeAction = NewsSwipeAction.MARK_READ
)

/**
 * Available swipe actions for articles
 */
enum class NewsSwipeAction {
    MARK_READ,
    STAR,
    SHARE,
    NONE;

    val displayName: String
        get() = when (this) {
            MARK_READ -> "Mark as read"
            STAR -> "Star"
            SHARE -> "Share"
            NONE -> "None"
        }
}

/**
 * Image position in article row
 */
enum class ImagePosition(val displayName: String) {
    RIGHT("Right"),
    LEFT("Left");
}

/**
 * Image size in article row
 */
enum class ImageSize(val displayName: String, val description: String) {
    COMPACT("Compact", "Small"),
    LARGE("Large", "Rectangular"),
    SQUARE("Square", "Square");
}

/**
 * Folder tap behavior options
 */
enum class FolderTapBehavior(val displayName: String, val description: String) {
    CHEVRON_ONLY("Chevron only", "Tap the chevron arrow to expand/collapse the folder. Tap anywhere else on the row to view all articles in the folder."),
    ENTIRE_ROW("Entire row", "Tap anywhere on the folder row to expand/collapse it. Long press (hold) on the folder to view all its articles.");
}

/**
 * Sort options for article list
 */
enum class NewsSortOption(val displayName: String) {
    NEWEST_FIRST("Newest First"),
    OLDEST_FIRST("Oldest First"),
    UNREAD_FIRST("Unread First");
}
