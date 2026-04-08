package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

data class BookmarksUiState(
    val bookmarks: List<Bookmark> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val tags: List<String> = emptyList(),
    val selectedFolder: Folder? = null,
    val folderStack: List<Folder> = emptyList(),
    val currentFolderChildren: List<Folder> = emptyList(),
    val selectedTags: Set<String> = emptySet(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val activeFilter: BookmarkFilter = BookmarkFilter.ALL,
    val sortBy: BookmarkSortBy = BookmarkSortBy.LAST_MODIFIED,
    val viewMode: BookmarkViewMode = BookmarkViewMode.LIST,
    val snackbarMessage: String? = null,
    // Folder management
    val showCreateFolderDialog: Boolean = false,
    val editingFolder: Folder? = null,
    val folderToDelete: Folder? = null,
    val showMoveFolderPicker: Boolean = false,
    val movingFolder: Folder? = null,
    // Counts
    val totalBookmarkCount: Int = 0,
    val folderCounts: Map<Int, Int> = emptyMap(),
    // Tag management
    val tagCounts: Map<String, Int> = emptyMap(),
    val editingTag: String? = null,
    val showCreateTagDialog: Boolean = false,
    // Bookmark detail
    val selectedBookmark: Bookmark? = null,
    // Bulk operations
    val selectedBookmarks: Set<Int> = emptySet(),
    val isBulkMode: Boolean = false,
    // Folder details
    val folderToShowDetails: Folder? = null,
    // Folder selection (bulk)
    val selectedFolders: Set<Int> = emptySet(),
    val isFolderSelectionMode: Boolean = false,
    // Folder sharing
    val sharingFolder: Folder? = null,
    val folderShares: List<com.desarrollodroide.nextcloudapps.model.bookmarks.Share> = emptyList(),
    val folderPublicLink: String? = null,
    val isLoadingShares: Boolean = false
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

enum class BookmarkFilter {
    ALL,
    RECENT,
    FREQUENTLY_CLICKED,
    SHARED_WITH_YOU,
    DUPLICATED,
    BROKEN_LINKS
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
    data class MoveToFolder(val bookmark: Bookmark) : BookmarkAction()
}
