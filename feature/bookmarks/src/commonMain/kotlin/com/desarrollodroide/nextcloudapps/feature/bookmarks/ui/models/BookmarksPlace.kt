package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

/** Where one is in Bookmarks, in things that fit in the saved state of a screen. By default, in all the bookmarks. */
data class BookmarksPlace(
    /** The view, or the one the open folder was entered from. */
    val filter: BookmarkFilter = BookmarkFilter.ALL,
    /** The open folder, behind the ones above it. */
    val folderIds: List<Int> = emptyList(),
    val tags: Set<String> = emptySet()
)

val BookmarksUiState.place: BookmarksPlace
    get() = BookmarksPlace(
        filter = folderEntryFilter ?: activeFilter,
        folderIds = (folderStack + listOfNotNull(selectedFolder)).map { it.id },
        tags = selectedTags
    )

/** Has what is needed to open [place] arrived? The views of the server need the account; a folder, the tree. */
fun BookmarksUiState.canOpen(place: BookmarksPlace): Boolean =
    currentUserId != null && (place.folderIds.isEmpty() || folders.isNotEmpty())
