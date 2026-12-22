package com.desarrollodroide.nextcloudapps.domain.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import kotlinx.coroutines.flow.Flow

/** The folder tree of Bookmarks, own and shared. */
interface BookmarkFoldersRepository {
    suspend fun getFolderHierarchy(
        account: NextcloudAccount,
        root: Int = -1,
        layers: Int? = null
    ): Result<List<Folder>>

    suspend fun createFolder(
        account: NextcloudAccount,
        title: String,
        parentFolder: Int = -1
    ): Result<Folder>
    

    suspend fun updateFolder(
        account: NextcloudAccount,
        folderId: Int,
        request: UpdateFolderRequest
    ): Result<Folder>
    

    suspend fun deleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit>

    suspend fun getFolderHash(
        account: NextcloudAccount,
        folderId: Int,
        fields: List<String> = listOf("title", "url")
    ): Result<String>

    /**
     * The root-folder hash saved after the last successful FULL sync (change detection), or null if none.
     * Persisted per account so the baseline survives ViewModel recreation.
     */
    suspend fun getPersistedRootHash(account: NextcloudAccount): String?

    /** Persist the root-folder hash after a successful full sync. */
    suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String)

    fun observeFolders(
        account: NextcloudAccount
    ): Flow<List<Folder>>
    

    /**
     * Only the **ids** of the folders shared with me.
     *
     * [getSharedWithMeFolders] also fetches the detail of each one, which is one more request per folder. To
     * decide permissions the detail is not needed: the id is enough to ask for its sharing. See
     * `WritableFolders`.
     */
    suspend fun getSharedWithMeFolderIds(account: NextcloudAccount): Result<List<Int>>

    /**
     * Returns the folders that other users have shared with the current user.
     * Calls `GET /folder/shared` to get the folder IDs and then resolves each via `GET /folder/{id}`.
     */
    suspend fun getSharedWithMeFolders(
        account: NextcloudAccount
    ): Result<List<Folder>>

    // Trash ---------------------------------------------------------------
}
