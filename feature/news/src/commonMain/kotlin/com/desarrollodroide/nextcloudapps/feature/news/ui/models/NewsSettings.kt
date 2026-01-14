package com.desarrollodroide.nextcloudapps.feature.news.ui.models

/**
 * News app settings model matching iOS implementation
 */
data class NewsSettings(
    // Display Settings
    val showThumbnails: Boolean = true,
    val dimReadArticles: Boolean = false,

    // Reading Settings
    val markReadOnOpen: Boolean = true,
    val openInExternalBrowser: Boolean = false,

    // Sync Settings
    val refreshOnOpen: Boolean = true,
    val refreshIntervalMinutes: Int = 30,

    // Article Settings
    val sortNewestFirst: Boolean = true,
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
 * Available refresh intervals in minutes
 */
enum class RefreshInterval(val minutes: Int, val displayName: String) {
    FIFTEEN(15, "15 minutes"),
    THIRTY(30, "30 minutes"),
    ONE_HOUR(60, "1 hour"),
    TWO_HOURS(120, "2 hours");

    companion object {
        fun fromMinutes(minutes: Int): RefreshInterval =
            entries.find { it.minutes == minutes } ?: THIRTY
    }
}
