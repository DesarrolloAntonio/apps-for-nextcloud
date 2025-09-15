package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

data class BookmarksUiState(
    val bookmarks: List<Bookmark> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val tags: List<String> = emptyList(),
    val selectedFolder: Folder? = null,
    val selectedTags: Set<String> = emptySet(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val showArchived: Boolean = false,
    val showUnavailable: Boolean = false,
    val sortBy: BookmarkSortBy = BookmarkSortBy.LAST_MODIFIED,
    val viewMode: BookmarkViewMode = BookmarkViewMode.GRID
)

enum class BookmarkSortBy {
    LAST_MODIFIED,
    TITLE,
    URL,
    CLICK_COUNT,
    ADDED
}

enum class BookmarkViewMode {
    GRID,
    LIST
}

sealed class BookmarkAction {
    data class Details(val bookmark: Bookmark) : BookmarkAction()
    data class Edit(val bookmark: Bookmark) : BookmarkAction()
    data class Delete(val bookmark: Bookmark) : BookmarkAction()
    data class Archive(val bookmark: Bookmark) : BookmarkAction()
    data class Unarchive(val bookmark: Bookmark) : BookmarkAction()
    data class Share(val bookmark: Bookmark) : BookmarkAction()
    data class CopyUrl(val bookmark: Bookmark) : BookmarkAction()
    data class OpenInBrowser(val bookmark: Bookmark) : BookmarkAction()
}
