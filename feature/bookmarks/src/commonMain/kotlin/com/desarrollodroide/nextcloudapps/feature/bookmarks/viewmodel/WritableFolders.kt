package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageSharesUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

/** Which of the folders shared WITH me I can write to. */
internal class WritableFolders(
    private val screen: BookmarksScreen,
    private val getBookmarks: GetBookmarksUseCase,
    private val manageShares: ManageSharesUseCase
) {
    private val logger = Logger.withTag("WritableFolders")

    /** The folders the permission was granted on. */
    private var roots: Set<Int> = emptySet()

    /**
     * `GET /folder/shared` gives the ids; `GET /folder/{id}/shares` gives, for each one, the share in which I am
     * the participant, with its `canWrite`. What cannot be read is left as it was: getting no answer is not the
     * same as getting a "no".
     */
    fun load() = screen.launch { account ->
        // Only the IDs: the detail of each folder is one more request per folder, and it is not needed here.
        val sharedIds = getBookmarks.getSharedWithMeFolderIds(account).getOrElse {
            logger.w(it) { "Could not read the folders shared with me" }
            return@launch
        }
        // In PARALLEL: it is one request per folder, and until they all finish the menus say "read only".
        roots = sharedIds.map { id ->
            screen.scope.async {
                val canWrite = manageShares.getFolderShares(account, id).fold(
                    onSuccess = { shares -> shares.any { it.participant == account.username && it.canWrite } },
                    onFailure = { id in roots }
                )
                id.takeIf { canWrite }
            }
        }.awaitAll().filterNotNull().toSet()

        logger.d { "Shared with ${account.username}: $sharedIds, writable: $roots" }
        screen.update { it.copy(writableSharedFolders = writableIn(it.folders)) }
    }

    /** The permission is granted on the root of what is shared, and the folders inside inherit it. */
    fun writableIn(folders: List<Folder>, inherited: Boolean = false): Set<Int> =
        folders.fold(if (inherited) emptySet() else roots) { writable, folder ->
            val canWrite = inherited || folder.id in roots
            val inside = writableIn(folder.children.orEmpty(), canWrite)
            if (canWrite) writable + inside + folder.id else writable + inside
        }
}

/**
 * Can this folder be **managed** (rename, move, delete, share)? The own ones, and the ones shared with write
 * access, as on the web.
 */
internal fun BookmarksUiState.canManage(folder: Folder): Boolean =
    folder.userId == null || folder.userId == currentUserId || folder.id in writableSharedFolders

/** Is the open folder [folderId], or inside it? */
internal fun BookmarksUiState.isInside(folderId: Int): Boolean =
    generateSequence(selectedFolder) { folders.find(it.parentFolder) }
        .take(MAX_FOLDER_DEPTH)
        .any { it.id == folderId }

/** The folder with that id, at any level of the tree. */
internal fun List<Folder>.find(folderId: Int): Folder? =
    firstNotNullOfOrNull { if (it.id == folderId) it else it.children.orEmpty().find(folderId) }

/** A guard against a cycle in the tree, not a limit anybody reaches. */
private const val MAX_FOLDER_DEPTH = 100
