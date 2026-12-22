package com.desarrollodroide.nextcloudapps.feature.news.ui.models

/** News app settings. */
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
    NONE
}

/**
 * Image position in article row
 */
enum class ImagePosition {
    RIGHT,
    LEFT
}

/**
 * Image size in article row
 */
enum class ImageSize {
    COMPACT,
    LARGE,
    SQUARE
}

/**
 * Folder tap behavior options
 */
enum class FolderTapBehavior {
    /** The arrow opens and closes the folder; the rest of the row shows its articles. */
    CHEVRON_ONLY,

    /** The whole row opens and closes the folder; holding it shows its articles. */
    ENTIRE_ROW
}

/**
 * Sort options for article list
 */
enum class NewsSortOption {
    NEWEST_FIRST,
    OLDEST_FIRST
}
