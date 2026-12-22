package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.because
import com.desarrollodroide.nextcloudapps.model.text.count
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What can be done with what is in the trash. */
internal class BookmarkTrash(
    private val screen: BookmarksScreen,
    private val getBookmarks: GetBookmarksUseCase,
    private val manageBookmarks: ManageBookmarksUseCase,
    private val manageFolders: ManageFoldersUseCase,
    /** Loads the list and its folder cards again, and the folder tree if asked. */
    private val reload: (withFolderTree: Boolean) -> Unit,
    private val awaitList: suspend () -> Unit
) {
    private val logger = Logger.withTag("BookmarkTrash")

    private var refreshJob: Job? = null

    fun restore(bookmark: Bookmark) = screen.launch { account ->
        // `/folder/{folderId}/bookmarks/{bookmarkId}/undelete` needs a folder the bookmark was in. It is checked
        // against the live tree, so that a bookmark whose folder is in the trash too goes to the root and not to a
        // folder that does not exist. If the tree is not loaded yet, the first folder is used as is.
        val live = screen.state.folders.allIds()
        val folderId = bookmark.folders.firstOrNull { live.isEmpty() || it in live } ?: ROOT_FOLDER_ID
        manageBookmarks.restoreBookmark(account, folderId, bookmark.id)
            .onSuccess {
                refreshSoon()
                screen.tell(UiMessage.BOOKMARK_RESTORED)
            }
            .onFailure { screen.tell(UiMessage.BOOKMARK_NOT_RESTORED.because(it)) }
    }

    fun restore(folder: Folder) = screen.launch { account ->
        manageFolders.restoreFolder(account, folder.id)
            .onSuccess {
                refreshSoon(withFolderTree = true)
                screen.tell(UiMessage.FOLDER_RESTORED)
            }
            .onFailure { screen.tell(UiMessage.FOLDER_NOT_RESTORED.because(it)) }
    }

    /**
     * `DELETE /folder/{folderId}/bookmarks/{bookmarkId}?hardDelete=true` needs a folder the bookmark was in, and can
     * answer 404 for the wrong one. So all the known ones are tried, plus the root, until one works.
     */
    fun deleteForever(bookmark: Bookmark) = screen.launch { account ->
        val error = deleteFromAny((bookmark.folders + ROOT_FOLDER_ID).distinct(), bookmark.id, account)
        if (error == null) {
            refreshSoon()
            screen.tell(UiMessage.BOOKMARK_DELETED_FOREVER)
        } else {
            screen.tell(UiMessage.BOOKMARK_NOT_DELETED.because(error))
        }
    }

    /**
     * `null` as soon as one folder accepts, which is enough to purge the bookmark; otherwise, why the last one did not.
     *
     * A bookmark that is ALREADY in the trash usually fails: `GET /bookmark/deleted` does not return its `folders`, so
     * only the root is tried, and the server answers 400 because the bookmark is not there. `DELETE /bookmark/{id}` is
     * not a way out: it answers 200 but does NOT purge, so the failure would go unnoticed.
     */
    private suspend fun deleteFromAny(folderIds: List<Int>, bookmarkId: Int, account: NextcloudAccount): Throwable? {
        var lastError: Throwable? = null
        for (folderId in folderIds) {
            lastError = manageBookmarks.permanentlyDeleteBookmark(account, folderId, bookmarkId).exceptionOrNull()
                ?: return null
        }
        return lastError
    }

    fun deleteForever(folder: Folder) = screen.launch { account ->
        manageFolders.permanentlyDeleteFolder(account, folder.id)
            .onSuccess {
                refreshSoon(withFolderTree = true)
                screen.tell(UiMessage.FOLDER_DELETED_FOREVER)
            }
            .onFailure { screen.tell(UiMessage.FOLDER_NOT_DELETED.because(it)) }
    }

    /**
     * It is a single call to the server (`DELETE /folder/deleted`), the same one the web client uses, and NOT a loop
     * over what the UI has loaded: those lists are shared with the other views, so they could hold LIVE items, they may
     * not have the whole trash, and a trashed bookmark cannot be purged one by one (see [deleteFromAny]).
     *
     * It does not go through [refreshSoon]: the call has already finished, so there is nothing to wait for.
     */
    fun empty() {
        refreshJob?.cancel()
        screen.launch { account ->
            val error = manageBookmarks.emptyTrash(account)
                .onFailure { logger.w(it) { "emptyTrash failed" } }
                .exceptionOrNull()
            // Refresh in both cases: if the server failed halfway, the UI must reflect what really
            // remained in the trash, not what was there before trying.
            reload(true)

            if (error != null) {
                // Let the reload finish first: offline it fails too, and its notice would cover this one.
                awaitList()
                screen.tell(UiMessage.TRASH_NOT_EMPTIED.because(error))
                return@launch
            }

            // Do NOT trust the 200: the server can answer OK to `DELETE /folder/deleted` and purge
            // nothing, leaving the real deletion to its cron. Without this check the app would say "Trash
            // emptied" with everything still there.
            val leftovers = getBookmarks.getDeletedBookmarks(account).getOrNull().orEmpty().size +
                getBookmarks.getDeletedFolders(account).getOrNull().orEmpty().distinctBy { it.id }.size
            if (leftovers > 0) {
                screen.tell(UiMessage.TRASH_KEPT_ITEMS.count(leftovers))
            } else {
                screen.tell(UiMessage.TRASH_EMPTIED)
            }
        }
    }

    /**
     * Reloads after an action. A new one within [REFRESH_DELAY] replaces the pending refresh, so tapping Restore on
     * several items in a row does not multiply the requests.
     */
    private fun refreshSoon(withFolderTree: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = screen.scope.launch {
            delay(REFRESH_DELAY)
            reload(withFolderTree)
        }
    }

    private fun List<Folder>.allIds(): Set<Int> =
        flatMap { folder -> folder.children.orEmpty().allIds() + folder.id }.toSet()

    private companion object {
        /** Short enough to feel immediate, long enough to group several taps in a row. */
        val REFRESH_DELAY = 300.milliseconds
    }
}
