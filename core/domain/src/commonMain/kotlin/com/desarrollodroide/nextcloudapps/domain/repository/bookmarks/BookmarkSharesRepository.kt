package com.desarrollodroide.nextcloudapps.domain.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share

/** With whom each folder is shared, and its public link. */
interface BookmarkSharesRepository {
    suspend fun getFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String>
    

    suspend fun createFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String>
    

    suspend fun deleteFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit>
    

    suspend fun getFolderShares(
        account: NextcloudAccount,
        folderId: Int
    ): Result<List<Share>>
    

    suspend fun createShare(
        account: NextcloudAccount,
        folderId: Int,
        participant: String,
        type: Int,
        canWrite: Boolean = false,
        canShare: Boolean = false
    ): Result<Share>

    suspend fun updateShare(
        account: NextcloudAccount,
        shareId: Int,
        canWrite: Boolean,
        canShare: Boolean
    ): Result<Share>
    

    suspend fun deleteShare(
        account: NextcloudAccount,
        shareId: Int
    ): Result<Unit>
    
}
