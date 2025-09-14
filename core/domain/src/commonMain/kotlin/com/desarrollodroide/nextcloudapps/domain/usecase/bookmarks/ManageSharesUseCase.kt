package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share

class ManageSharesUseCase(
    private val bookmarksRepository: BookmarksRepository
) {
    
    companion object {
        const val SHARE_TYPE_USER = 0
        const val SHARE_TYPE_GROUP = 1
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
            return Result.failure(IllegalArgumentException("Username cannot be empty"))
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
    
    suspend fun shareWithGroup(
        account: NextcloudAccount,
        folderId: Int,
        groupName: String,
        canWrite: Boolean = false,
        canShare: Boolean = false
    ): Result<Share> {
        if (groupName.isBlank()) {
            return Result.failure(IllegalArgumentException("Group name cannot be empty"))
        }
        
        return bookmarksRepository.createShare(
            account = account,
            folderId = folderId,
            participant = groupName,
            type = SHARE_TYPE_GROUP,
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
    
    suspend fun getPublicLink(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> {
        return try {
            // Try to get existing token first
            val result = bookmarksRepository.getFolderPublicToken(account, folderId)
            if (result.isSuccess) {
                val token = result.getOrNull()!!
                Result.success(buildPublicUrl(account, token))
            } else {
                // If no token exists, create one
                createPublicLink(account, folderId)
            }
        } catch (e: Exception) {
            // If getting token fails (404), create a new one
            createPublicLink(account, folderId)
        }
    }
    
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
    
    suspend fun isPubliclyShared(
        account: NextcloudAccount,
        folderId: Int
    ): Boolean {
        return try {
            bookmarksRepository.getFolderPublicToken(account, folderId).isSuccess
        } catch (e: Exception) {
            false
        }
    }
}
