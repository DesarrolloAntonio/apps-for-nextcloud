package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/** The Bookmarks root folder ("No folder"). Temporary ids are other negative numbers. */
internal const val ROOT_FOLDER_ID = -1

/**
 * Views whose list is derived from Room (the source of truth); the network only refreshes it in the background.
 * All the others are computed by the server.
 */
internal val BookmarkFilter.comesFromRoom: Boolean
    get() = when (this) {
        BookmarkFilter.ALL, BookmarkFilter.ROOT, BookmarkFilter.RECENT, BookmarkFilter.FREQUENTLY_CLICKED -> true
        else -> false
    }

/**
 * The bookmarks the current view shows: folder, tags, search and sort are all applied here, never on the server.
 *
 * The views that come from Room start from [all]; the others, from what the server [answered], so a Room emission
 * never puts live bookmarks in, say, the trash.
 */
internal fun BookmarksUiState.visibleBookmarks(all: List<Bookmark>, answered: List<Bookmark>): List<Bookmark> {
    if (!activeFilter.comesFromRoom) {
        val found = answered.filter { it.matches(searchQuery) }
        return if (activeFilter.supportsSorting) found.sorted(sortBy) else found
    }
    val folder = selectedFolder
    val found = all.filter { bookmark ->
        val inFolder = when {
            folder != null -> folder.id in bookmark.folders
            // Bookmarks in the root carry `folders: [-1]` per the Bookmarks API.
            activeFilter == BookmarkFilter.ROOT -> ROOT_FOLDER_ID in bookmark.folders
            else -> true
        }
        inFolder && selectedTags.all { it in bookmark.tags } && bookmark.matches(searchQuery)
    }
    // Recent and Frequently clicked have a fixed order; the rest honour the sort picker.
    return when (activeFilter) {
        BookmarkFilter.RECENT -> found.sorted(BookmarkSortBy.ADDED)
        BookmarkFilter.FREQUENTLY_CLICKED -> found.sorted(BookmarkSortBy.CLICK_COUNT)
        else -> found.sorted(sortBy)
    }
}

/** The numbers of the sidebar: how many bookmarks there are, and how many with each tag and in each folder. */
internal fun BookmarksUiState.withCountsOf(bookmarks: List<Bookmark>): BookmarksUiState = copy(
    totalBookmarkCount = bookmarks.size,
    tagCounts = bookmarks.flatMap { it.tags }.groupingBy { it }.eachCount(),
    folderCounts = bookmarks.flatMap { it.folders }.groupingBy { it }.eachCount()
)

private fun Bookmark.matches(query: String) =
    title.contains(query, ignoreCase = true) || url.contains(query, ignoreCase = true)

private fun List<Bookmark>.sorted(by: BookmarkSortBy): List<Bookmark> = when (by) {
    BookmarkSortBy.LAST_MODIFIED -> sortedByDescending { it.lastmodified ?: it.added }
    BookmarkSortBy.TITLE -> sortedBy { it.title.lowercase() }
    BookmarkSortBy.URL -> sortedBy { it.url.lowercase() }
    BookmarkSortBy.CLICK_COUNT -> sortedByDescending { it.clickcount }
    BookmarkSortBy.ADDED -> sortedByDescending { it.added }
}
