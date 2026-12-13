package com.desarrollodroide.nextcloudapps.domain.repository.bookmarks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import kotlinx.coroutines.flow.Flow

interface BookmarksRepository {
    // Bookmark operations
    suspend fun getBookmarks(
        account: NextcloudAccount,
        tags: List<String> = emptyList(),
        folder: Int = -1,
        url: String? = null,
        page: Int = 0,
        limit: Int = 10,
        sortBy: String = "lastmodified",
        search: List<String> = emptyList(),
        conjunction: String = "or",
        unavailable: Boolean? = null,
        archived: Boolean? = null,
        untagged: Boolean? = null,
        duplicated: Boolean? = null,
        /** When true, request ONLY root ("No folder") bookmarks via an explicit `folder=-1` query. */
        rootOnly: Boolean = false
    ): Result<List<Bookmark>>

    /**
     * Prunes the local cache after a COMPLETE full sync: deletes SYNCED bookmarks whose id is not in
     * [serverIds] (i.e. removed on the server / another device). Offline-pending rows are never
     * touched. Callers MUST pass the id set from a full, successful paged fetch — never a partial one,
     * or live bookmarks would be wrongly deleted.
     */
    suspend fun pruneBookmarksNotIn(
        account: NextcloudAccount,
        serverIds: List<Int>
    ): Result<Unit>

    suspend fun createBookmark(
        account: NextcloudAccount,
        url: String,
        title: String? = null,
        description: String? = null,
        tags: List<String> = emptyList(),
        folders: List<Int> = emptyList()
    ): Result<Bookmark>
    
    suspend fun getBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Bookmark>
    
    suspend fun updateBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        request: UpdateBookmarkRequest
    ): Result<Bookmark>
    
    suspend fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Unit>
    
    suspend fun getBookmarkImage(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<ByteArray>
    
    suspend fun getBookmarkFavicon(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<ByteArray>
    
    suspend fun exportBookmarks(
        account: NextcloudAccount
    ): Result<String>
    
    suspend fun clickBookmark(
        account: NextcloudAccount,
        url: String
    ): Result<Unit>
    
    // Folder operations
    suspend fun getFolderHierarchy(
        account: NextcloudAccount,
        root: Int = -1,
        layers: Int? = null
    ): Result<List<Folder>>
    
    suspend fun getFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Folder>
    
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
    
    suspend fun getFolderContents(
        account: NextcloudAccount,
        folderId: Int,
        layers: Int = 0
    ): Result<List<FolderWithContents>>
    
    suspend fun getFolderBookmarkCount(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Int>
    
    suspend fun getFolderChildOrder(
        account: NextcloudAccount,
        folderId: Int,
        layers: Int = 0
    ): Result<List<FolderChildOrder>>
    
    suspend fun setFolderChildOrder(
        account: NextcloudAccount,
        folderId: Int,
        order: List<FolderChildOrder>
    ): Result<Unit>
    
    suspend fun addBookmarkToFolder(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit>
    
    suspend fun removeBookmarkFromFolder(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit>
    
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
    
    suspend fun getFolderHash(
        account: NextcloudAccount,
        folderId: Int,
        fields: List<String> = listOf("title", "url")
    ): Result<String>

    /**
     * The root-folder hash saved after the last successful FULL sync (Option A change-detection),
     * or null if none. Persisted per account so the baseline survives ViewModel recreation.
     */
    suspend fun getPersistedRootHash(account: NextcloudAccount): String?

    /** Persist the root-folder hash after a successful full sync. */
    suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String)

    // Tag operations
    suspend fun getTags(
        account: NextcloudAccount
    ): Result<List<String>>
    
    suspend fun deleteTag(
        account: NextcloudAccount,
        tag: String
    ): Result<Unit>
    
    suspend fun renameTag(
        account: NextcloudAccount,
        oldTag: String,
        newTag: String
    ): Result<Unit>
    
    // Share operations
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
    
    suspend fun getShare(
        account: NextcloudAccount,
        shareId: Int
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
    
    // Flow operations for reactive UI
    fun observeBookmarks(
        account: NextcloudAccount,
        folder: Int = -1
    ): Flow<List<Bookmark>>
    
    fun observeFolders(
        account: NextcloudAccount
    ): Flow<List<Folder>>
    
    fun observeTags(
        account: NextcloudAccount
    ): Flow<List<String>>
    
    // Search operations
    suspend fun searchBookmarks(
        account: NextcloudAccount,
        query: String,
        tags: List<String> = emptyList(),
        folder: Int = -1
    ): Result<List<Bookmark>>
    
    // Quick bookmark creation (from share intent)
    suspend fun quickCreateBookmark(
        account: NextcloudAccount,
        url: String,
        title: String? = null
    ): Result<Bookmark>

    // Offline cache operations
    suspend fun performInitialSync(account: NextcloudAccount): Result<Unit>
    suspend fun clearLocalCache()

    /**
     * Returns the folders that other users have shared with the current user.
     * Calls `GET /folder/shared` to get the folder IDs and then resolves each via `GET /folder/{id}`.
     */
    /**
     * Sólo los **ids** de las carpetas compartidas conmigo.
     *
     * [getSharedWithMeFolders] trae además el detalle de cada una, y eso son N peticiones en serie
     * (~1,4 s cada una en el emulador). Para decidir permisos no hace falta el detalle: basta el
     * id para preguntar por su compartición. Ver `BookmarksViewModel.loadSharedFolderPermissions`.
     */
    suspend fun getSharedWithMeFolderIds(account: NextcloudAccount): Result<List<Int>>

    suspend fun getSharedWithMeFolders(
        account: NextcloudAccount
    ): Result<List<Folder>>

    // Trash ---------------------------------------------------------------

    /** List soft-deleted bookmarks currently in the user's trash. */
    suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>>

    /** List soft-deleted folders currently in the user's trash. */
    suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>>

    /** Restore a soft-deleted bookmark to the folder it belonged to. */
    suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit>

    /** Restore a soft-deleted folder to its original parent. */
    suspend fun restoreFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit>

    /**
     * Empties the whole trash in a single server-side call (`DELETE /folder/deleted`), the same way
     * the Nextcloud Bookmarks web client does it.
     *
     * Preferred over looping [permanentlyDeleteBookmark] / [permanentlyDeleteFolder] over a list
     * built on the client: the server decides what is in the trash, so the purge can't be aimed at
     * anything else, and it isn't limited to whatever the UI happens to have loaded.
     */
    suspend fun emptyTrash(account: NextcloudAccount): Result<Unit>

    /** Permanently delete a bookmark that is already in trash. */
    suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit>

    /** Permanently delete a folder that is already in trash. */
    suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit>
}
