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
    /** True only during a pull-to-refresh — drives the pull spinner reliably
     *  from the VM, separate from [isLoading] (full-screen loader). */
    val isRefreshing: Boolean = false,
    val error: String? = null,
    /** Number of bookmark mutations queued offline and waiting to sync (drives the sync badge). */
    val pendingSyncCount: Int = 0,
    /** Bookmarks that have not been uploaded yet; their card says "Pending". */
    val pendingBookmarkIds: Set<Int> = emptySet(),
    val activeFilter: BookmarkFilter = BookmarkFilter.ALL,
    /**
     * Filter active when the user entered the current folder from the sidebar/home.
     * Used to restore the original filter when navigating back out of a folder
     * whose entry point was a non-ALL filter (e.g. "Shared with you" → Downloads → back
     * should return to "Shared with you", not to "All bookmarks").
     * Null when we are not inside any folder.
     */
    val folderEntryFilter: BookmarkFilter? = null,
    /**
     * Monotonic counter used as a one-shot event to ask the list UI to scroll back to
     * the first position. Incremented by the ViewModel after actions that insert an item
     * at the top (e.g. create bookmark). The UI observes changes and scrolls accordingly.
     */
    val scrollToTopEvent: Int = 0,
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
    val isLoadingShares: Boolean = false,
    // Current account's username, to tell own folders from ones shared WITH me
    // (folder.userId == currentUserId → mine; different → foreign).
    val currentUserId: String? = null,
    // Folders owned by others on which the server DOES grant write permission, plus their descendants.
    //
    // Being the owner is not the same as being able to change a folder: Nextcloud shares each folder
    // with its own `canWrite` (`GET /folder/{id}/shares`), and the web lets you rename, move and
    // delete inside a shared folder with write access. Comparing names alone ("not the owner means
    // Details only") would leave those folders dead. See [BookmarksViewModel.canManageFolder].
    val writableSharedFolders: Set<Int> = emptySet()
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
    /** Bookmarks in the root ("No folder") — not filed under any folder. */
    ROOT,
    RECENT,
    FREQUENTLY_CLICKED,
    SHARED_WITH_YOU,
    /** Bookmarks whose web page has an archived snapshot ("Archivos" in the web UI). */
    ARCHIVED,
    DUPLICATED,
    BROKEN_LINKS,
    /**
     * Bookmarks without any tag: the web's "Untagged" view.
     */
    UNTAGGED,
    TRASH;

    /**
     * Does this view honour the sort selector?
     *
     * *Recent* and *Frequently clicked* have a fixed order by definition (date and clicks), and the
     * views that come straight from the server (shared, duplicates, broken links, trash) are shown
     * as they arrive. In all of them the sort menu would open and the checkmark would move, but the
     * list would not change. So the control is not offered where it does nothing.
     */
    val supportsSorting: Boolean
        get() = this == ALL || this == ROOT || this == ARCHIVED || this == UNTAGGED
}

sealed class BookmarkAction {
    data class Details(val bookmark: Bookmark) : BookmarkAction()
    data class Edit(val bookmark: Bookmark) : BookmarkAction()
    data class Delete(val bookmark: Bookmark) : BookmarkAction()
    data class Share(val bookmark: Bookmark) : BookmarkAction()
    data class CopyUrl(val bookmark: Bookmark) : BookmarkAction()
    data class OpenInBrowser(val bookmark: Bookmark) : BookmarkAction()
    data class MoveToFolder(val bookmark: Bookmark) : BookmarkAction()
    /** Only shown when the bookmark is already in trash. */
    data class Restore(val bookmark: Bookmark) : BookmarkAction()
    /** Only shown when the bookmark is already in trash. Irreversible. */
    data class DeletePermanently(val bookmark: Bookmark) : BookmarkAction()
}
