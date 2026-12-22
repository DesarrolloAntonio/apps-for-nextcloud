package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

class ManageSharesUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    
    companion object {
        const val SHARE_TYPE_USER = 0
    }
    
    suspend fun getFolderShares(
        account: NextcloudAccount,
        folderId: Int
    ): Result<List<Share>> {
        return bookmarksRepository.getFolderShares(account, folderId)
    }
    
    suspend fun shareWithUser(
        account: NextcloudAccount,
        folderId: Int,
        username: String,
        canWrite: Boolean = false,
        canShare: Boolean = false
    ): Result<Share> {
        if (username.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.FOLDER_SHARE_USER_EMPTY))
        }
        
        return bookmarksRepository.createShare(
            account = account,
            folderId = folderId,
            participant = username,
            type = SHARE_TYPE_USER,
            canWrite = canWrite,
            canShare = canShare
        )
    }

    suspend fun updateSharePermissions(
        account: NextcloudAccount,
        shareId: Int,
        canWrite: Boolean,
        canShare: Boolean
    ): Result<Share> {
        return bookmarksRepository.updateShare(
            account = account,
            shareId = shareId,
            canWrite = canWrite,
            canShare = canShare
        )
    }
    
    suspend fun deleteShare(
        account: NextcloudAccount,
        shareId: Int
    ): Result<Unit> {
        return bookmarksRepository.deleteShare(account, shareId)
    }
    
    /**
     * Reads the EXISTING public link of a folder. It never creates one.
     *
     * A failure here must not fall back to [createPublicLink]: this is called when the share dialog is
     * **opened**, so a network hiccup while looking at a folder's permissions would leave it accessible by
     * URL. Publishing a folder is always the user's explicit choice, from the toggle.
     */
    suspend fun getPublicLink(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> =
        bookmarksRepository.getFolderPublicToken(account, folderId)
            .map { token -> buildPublicUrl(account, token) }
    
    suspend fun createPublicLink(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> {
        return bookmarksRepository.createFolderPublicToken(account, folderId)
            .map { token -> buildPublicUrl(account, token) }
    }
    
    suspend fun deletePublicLink(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        return bookmarksRepository.deleteFolderPublicToken(account, folderId)
    }
    
    private fun buildPublicUrl(account: NextcloudAccount, token: String): String {
        // Remove trailing slash from baseUrl if present
        val baseUrl = account.serverUrl.removeSuffix("/")
        return "$baseUrl/index.php/apps/bookmarks/public/$token"
    }
}
