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
    /** F22: marcadores que aún no han subido; su tarjeta dice «Pending». */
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
    // Carpetas ajenas sobre las que el servidor SÍ da permiso de escritura, más sus descendientes.
    //
    // Ser el dueño no es lo mismo que poder tocarla: Nextcloud comparte cada carpeta con un
    // `canWrite` propio (`GET /folder/{id}/shares`), y la web deja renombrar, mover y borrar dentro
    // de una carpeta compartida con escritura. La app decidía «no eres el dueño ⇒ sólo Details»
    // comparando nombres, así que esas carpetas salían muertas. Ver [BookmarksViewModel.canManageFolder].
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
     * Marcadores sin ninguna etiqueta — el «Untagged» de la web.
     *
     * Toda la pila existía desde hacía tiempo (`BookmarksApi(untagged=…)` → repositorio →
     * `GetBookmarksUseCase.getUntaggedBookmarks()`) y **no la llamaba nadie**: el caso de uso
     * estaba escrito y muerto. Faltaba sólo la entrada en la barra lateral. Salió comparando con
     * la web, no leyendo el código — que es justo el punto ciego: el código enseña lo que la app
     * tiene, no lo que le falta.
     */
    UNTAGGED,
    TRASH;

    /**
     * ¿Esta vista hace caso al selector de orden?
     *
     * QA-A3-13: *Recent* y *Frequently clicked* tienen un orden fijo por definición (fecha y
     * clicks), y las vistas que vienen directas del servidor —compartidas, duplicados, enlaces
     * rotos, papelera— se pintan tal cual llegan. En todas ellas el menú de orden se abría, la
     * marca se movía de sitio… y la lista no cambiaba (medido en el emulador el 2026-09-12).
     * Ahora el control no se ofrece donde no hace nada.
     */
    val admiteOrden: Boolean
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
