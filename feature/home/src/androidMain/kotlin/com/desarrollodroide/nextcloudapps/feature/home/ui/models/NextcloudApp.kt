package com.desarrollodroide.nextcloudapps.feature.home.ui.models

/** The apps that can be opened from the home screen. */
enum class NextcloudApp {
    DECK,
    BOOKMARKS,
    NEWS,
    NOTES,
    TRIPBOOK,
    TASKS,
    COSPEND;

    /**
     * Stable identifier for UI tests (`home_tile_deck`, `home_tile_bookmarks`, …). Selecting the tile by its text
     * hits the inner `Text`, which is not clickable.
     */
    val testTag: String get() = "home_tile_${name.lowercase()}"
}
