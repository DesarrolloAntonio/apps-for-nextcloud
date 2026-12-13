package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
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
    
    /**
     * Lee el enlace público EXISTENTE de una carpeta. Nunca crea uno.
     *
     * COMMON-10: antes, cualquier fallo al consultar el token —un timeout, un 500, un 401, no solo
     * el 404 de "no hay enlace"— caía en `createPublicLink` y **publicaba la carpeta**. Y el único
     * llamador es `loadPublicLink`, que se dispara al ABRIR el diálogo de compartir: bastaba un
     * hipo de red mientras mirabas los permisos de una carpeta para dejarla accesible por URL.
     *
     * Crear un enlace es una acción destructiva de privacidad y tiene que ser explícita: eso ya lo
     * hace [createPublicLink], que es lo que invoca el usuario desde el toggle.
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
