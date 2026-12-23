package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageSharesUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText

/**
 * The dialog to share a folder: with whom it is shared and its public link. What the server answers is only drawn if
 * the dialog is still on the folder it was asked for.
 */
internal class FolderSharing(
    private val screen: BookmarksScreen,
    private val manageShares: ManageSharesUseCase
) {
    fun open(folder: Folder) {
        screen.update {
            it.copy(
                sharingFolder = folder, folderShares = emptyList(), folderPublicLink = null, isLoadingShares = true
            )
        }
        loadShares(folder.id)
        loadPublicLink(folder.id)
    }

    fun close() = screen.update {
        it.copy(sharingFolder = null, folderShares = emptyList(), folderPublicLink = null, isLoadingShares = false)
    }

    private fun loadShares(folderId: Int) = screen.launch { account ->
        val shares = manageShares.getFolderShares(account, folderId)
        updateIfOpen(folderId) {
            it.copy(folderShares = shares.getOrDefault(it.folderShares), isLoadingShares = false)
        }
    }

    private fun loadPublicLink(folderId: Int) = screen.launch { account ->
        val url = manageShares.getPublicLink(account, folderId).getOrNull()
        updateIfOpen(folderId) { it.copy(folderPublicLink = url) }
    }

    private fun updateIfOpen(folderId: Int, change: (BookmarksUiState) -> BookmarksUiState) =
        screen.update { if (it.sharingFolder?.id == folderId) change(it) else it }

    fun shareWith(username: String, canWrite: Boolean, canShare: Boolean) {
        val folderId = screen.state.sharingFolder?.id ?: return
        screen.launch { account ->
            manageShares.shareWithUser(account, folderId, username, canWrite, canShare)
                .onSuccess {
                    loadShares(folderId)
                    screen.tell(UiMessage.FOLDER_SHARED.text(username))
                }
                .onFailure { screen.tell(it.uiText(UiMessage.FOLDER_NOT_SHARED)) }
        }
    }

    fun updatePermissions(shareId: Int, canWrite: Boolean, canShare: Boolean) = screen.launch { account ->
        manageShares.updateSharePermissions(account, shareId, canWrite, canShare)
            .onSuccess { share ->
                screen.update { state ->
                    state.copy(folderShares = state.folderShares.map { if (it.id == shareId) share else it })
                }
            }
            .onFailure { screen.tell(it.uiText(UiMessage.FOLDER_PERMISSIONS_NOT_UPDATED)) }
    }

    fun delete(shareId: Int) {
        val folderId = screen.state.sharingFolder?.id ?: return
        screen.launch { account ->
            manageShares.deleteShare(account, shareId)
                .onSuccess {
                    loadShares(folderId)
                    screen.tell(UiMessage.FOLDER_SHARE_REMOVED)
                }
                .onFailure { screen.tell(it.uiText(UiMessage.FOLDER_SHARE_NOT_REMOVED)) }
        }
    }

    fun togglePublicLink() {
        val folderId = screen.state.sharingFolder?.id ?: return
        val creates = screen.state.folderPublicLink == null
        screen.launch { account ->
            val url = if (creates) {
                manageShares.createPublicLink(account, folderId)
            } else {
                manageShares.deletePublicLink(account, folderId).map { null }
            }
            url.onSuccess { link ->
                updateIfOpen(folderId) { it.copy(folderPublicLink = link) }
                screen.tell(if (creates) UiMessage.PUBLIC_LINK_CREATED else UiMessage.PUBLIC_LINK_REMOVED)
            }.onFailure { screen.tell(it.uiText(UiMessage.PUBLIC_LINK_NOT_CHANGED)) }
        }
    }
}
