package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.flattenFolders
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Bookmarks root folder: "no folder". */
const val ROOT_FOLDER_ID = -1

/** A folder in the list, indented by its depth in the tree. */
data class ShareFolderOption(val id: Int, val title: String, val depth: Int)

/** State of the "Save to Bookmarks" sheet. */
sealed interface ShareBookmarkState {
    data object Loading : ShareBookmarkState

    /** No session: nothing can be saved until the user signs in to the app. */
    data object NotSignedIn : ShareBookmarkState

    /** What was shared has no URL. */
    data object NoLink : ShareBookmarkState

    data class Ready(
        val url: String,
        val title: String,
        val folders: List<ShareFolderOption>,
        val selectedFolderId: Int,
        /**
         * The folders that already hold this link ("No folder" for the root), or `null` if it is not saved. Saving is
         * still allowed, e.g. to put it in another folder too, but with a warning: offline, the sync deduplication
         * can fail and create a duplicate.
         */
        val alreadySavedIn: List<UiText>? = null,
        val isSaving: Boolean = false,
        val error: UiText? = null
    ) : ShareBookmarkState

    /** Saved. `pending` = offline: it will be uploaded the next time the app syncs. */
    data class Saved(val folderId: Int, val folderTitle: String?, val pending: Boolean) : ShareBookmarkState
}

/**
 * Saves a link shared from another app (Chrome, for example) as a bookmark, letting the user pick the folder first.
 * Android only: iOS shares through its own extension, so this does not go in commonMain.
 *
 * It uses the same path as the app: the bookmark is created locally right away and, offline, it stays pending
 * and is uploaded on the next sync.
 *
 * @param lastFolderId folder chosen last time (or the Direct Share shortcut's), to leave it preselected
 * @param rememberFolder stores the chosen folder for next time.
 */
class ShareBookmarkViewModel(
    private val sharedLink: SharedLink?,
    private val sessionUseCase: SessionUseCase,
    private val manageBookmarks: ManageBookmarksUseCase,
    private val manageFolders: ManageFoldersUseCase,
    private val getBookmarks: GetBookmarksUseCase,
    private val lastFolderId: Int?,
    private val rememberFolder: (Int) -> Unit
) : ViewModel() {

    private val _state = MutableStateFlow<ShareBookmarkState>(ShareBookmarkState.Loading)
    val state: StateFlow<ShareBookmarkState> = _state.asStateFlow()

    private var account: NextcloudAccount? = null

    /** The user has picked a folder: from then on the last-used one does not override it. */
    private var folderPicked = false

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val link = sharedLink ?: run {
            _state.value = ShareBookmarkState.NoLink
            return
        }
        val session = sessionUseCase.getCurrentSession() ?: run {
            _state.value = ShareBookmarkState.NotSignedIn
            return
        }
        account = session

        // Cached folders are shown right away and the server refreshes them behind: the sheet has to
        // appear now, not when the network answers.
        viewModelScope.launch { manageFolders.getFolderHierarchy(session) }
        val existing = getBookmarks.observeBookmarks(session).firstOrNull()
            ?.firstOrNull { sameUrl(it.url, link.url) }

        manageFolders.observeFolders(session).collect { tree ->
            // Only own folders: in the ones shared with me the server may not allow writing, and finding
            // out which ones do means asking folder by folder.
            val folders = flattenFolders(tree, session.username, writableSharedFolders = emptySet())
                .map { ShareFolderOption(it.folder.id, it.folder.title, it.depth) }
            _state.update { current ->
                when (current) {
                    // Already saved: the emission that the new bookmark itself causes must not go back to Ready.
                    is ShareBookmarkState.Saved -> current
                    is ShareBookmarkState.Ready -> current.copy(
                        folders = folders,
                        // Until the user picks one, the last-used folder is tried again on each emission: with an empty
                        // cache, it only arrives with the server's answer.
                        selectedFolderId = (
                            if (folderPicked) current.selectedFolderId
                            else lastFolderId ?: current.selectedFolderId
                        )
                            .takeIf { id -> id == ROOT_FOLDER_ID || folders.any { it.id == id } }
                            ?: ROOT_FOLDER_ID
                    )
                    else -> ShareBookmarkState.Ready(
                        alreadySavedIn = existing?.folders?.map { id ->
                            if (id == ROOT_FOLDER_ID) {
                                UiMessage.NO_FOLDER.text()
                            } else {
                                folders.firstOrNull { it.id == id }?.let { UiText.Raw(it.title) }
                                    ?: UiMessage.A_FOLDER.text()
                            }
                        }?.distinct()?.ifEmpty { listOf(UiMessage.NO_FOLDER.text()) },
                        url = link.url,
                        title = link.title.orEmpty(),
                        folders = folders,
                        selectedFolderId = lastFolderId
                            ?.takeIf { id -> folders.any { it.id == id } }
                            ?: ROOT_FOLDER_ID
                    )
                }
            }
        }
    }

    fun onTitleChange(title: String) = updateReady { it.copy(title = title, error = null) }

    fun onFolderSelected(folderId: Int) {
        folderPicked = true
        updateReady { it.copy(selectedFolderId = folderId, error = null) }
    }

    fun save() {
        val ready = _state.value as? ShareBookmarkState.Ready ?: return
        val session = account ?: return
        if (ready.isSaving) return
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            manageBookmarks.createBookmark(
                account = session,
                url = ready.url,
                title = ready.title.trim().ifEmpty { null },
                folders = listOf(ready.selectedFolderId)
            ).onSuccess { bookmark ->
                rememberFolder(ready.selectedFolderId)
                _state.value = ShareBookmarkState.Saved(
                    folderId = ready.selectedFolderId,
                    folderTitle = ready.folders
                        .firstOrNull { it.id == ready.selectedFolderId }?.title,
                    // The repository creates the bookmark with a temporary negative id and swaps it for the
                    // server's when it uploads; if it is still negative, it stayed in the queue.
                    pending = bookmark.id < 0
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.uiText(UiMessage.BOOKMARK_NOT_SAVED)) }
            }
        }
    }

    /** The same address except for the trailing slash. */
    private fun sameUrl(a: String, b: String): Boolean =
        a.trim().trimEnd('/') == b.trim().trimEnd('/')

    private fun updateReady(block: (ShareBookmarkState.Ready) -> ShareBookmarkState.Ready) {
        _state.update { current -> if (current is ShareBookmarkState.Ready) block(current) else current }
    }
}
