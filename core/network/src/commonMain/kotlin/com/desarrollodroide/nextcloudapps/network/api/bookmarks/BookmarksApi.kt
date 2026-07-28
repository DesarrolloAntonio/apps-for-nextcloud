package com.desarrollodroide.nextcloudapps.network.api.bookmarks

import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.*

interface BookmarksApi {
    
    // Bookmark operations
    suspend fun getBookmarks(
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
        /**
         * When true, request ONLY bookmarks in the root ("No folder"), by sending
         * `folder=-1` explicitly to the server. Normally `folder == -1` means "no
         * filter → all bookmarks", so this flag distinguishes "root-only" from "all".
         */
        rootOnly: Boolean = false
    ): BookmarkResponseDTO
    
    suspend fun createBookmark(request: CreateBookmarkRequestDTO): BookmarkResponseDTO
    
    suspend fun getBookmark(id: Int): BookmarkResponseDTO
    
    suspend fun updateBookmark(id: Int, request: UpdateBookmarkRequestDTO): BookmarkResponseDTO
    
    suspend fun deleteBookmark(id: Int): BookmarkResponseDTO
    
    suspend fun getBookmarkImage(id: Int): ByteArray
    
    suspend fun getBookmarkFavicon(id: Int): ByteArray
    
    suspend fun exportBookmarks(): String
    
    suspend fun clickBookmark(url: String): BookmarkResponseDTO
    
    // Folder operations
    suspend fun getFolderHierarchy(
        root: Int = -1,
        layers: Int? = null
    ): FolderResponseDTO
    
    suspend fun getFolder(id: Int): FolderResponseDTO
    
    suspend fun createFolder(request: CreateFolderRequestDTO): FolderResponseDTO
    
    suspend fun updateFolder(id: Int, request: UpdateFolderRequestDTO): FolderResponseDTO
    
    suspend fun deleteFolder(id: Int): FolderResponseDTO
    
    suspend fun getFolderContents(
        folderId: Int,
        layers: Int = 0
    ): FolderContentsResponseDTO
    
    suspend fun getFolderCount(folderId: Int): FolderCountResponseDTO
    
    suspend fun getFolderChildOrder(
        folderId: Int,
        layers: Int = 0
    ): FolderChildOrderResponseDTO
    
    suspend fun setFolderChildOrder(
        folderId: Int,
        order: List<FolderChildOrderDTO>
    ): FolderChildOrderResponseDTO
    
    suspend fun addBookmarkToFolder(
        folderId: Int,
        bookmarkId: Int
    ): BookmarkResponseDTO
    
    suspend fun removeBookmarkFromFolder(
        folderId: Int,
        bookmarkId: Int
    ): BookmarkResponseDTO
    
    suspend fun getFolderPublicToken(folderId: Int): PublicTokenResponseDTO
    
    suspend fun createFolderPublicToken(folderId: Int): PublicTokenResponseDTO
    
    suspend fun deleteFolderPublicToken(folderId: Int): BookmarkResponseDTO
    
    suspend fun getFolderHash(
        folderId: Int,
        fields: List<String> = listOf("title", "url")
    ): FolderHashResponseDTO
    
    suspend fun importBookmarksToFolder(
        folderId: Int,
        htmlContent: String
    ): FolderContentsResponseDTO

    /**
     * Returns the IDs of folders that other users have shared with the current user.
     * Endpoint: GET /folder/shared
     */
    suspend fun getSharedFolders(): SharedFoldersResponseDTO

    // Trash / soft-delete operations ----------------------------------------

    /** GET /bookmark/deleted — bookmarks in the user's trash. */
    suspend fun getDeletedBookmarks(): BookmarkResponseDTO

    /** GET /folder/deleted — folders in the user's trash. */
    suspend fun getDeletedFolders(): FolderResponseDTO

    /**
     * POST /folder/{folderId}/bookmarks/{bookmarkId}/undelete — restore a bookmark from trash.
     * `folderId` is the id of the (soft-deleted) folder the bookmark belonged to when
     * it was deleted. For bookmarks deleted while in the user's root, use -1.
     */
    suspend fun undeleteBookmark(folderId: Int, bookmarkId: Int): BookmarkResponseDTO

    /** POST /folder/{folderId}/undelete — restore a folder from trash. */
    suspend fun undeleteFolder(folderId: Int): FolderResponseDTO

    /**
     * DELETE /folder/{folderId}/bookmarks/{bookmarkId}?hardDelete=true — permanent delete
     * of a trashed bookmark. Must be called from its parent folder context.
     */
    suspend fun hardDeleteBookmarkInFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO

    /**
     * Empties the WHOLE trash in one server-side call: `DELETE /folder/deleted`.
     *
     * This is what the Nextcloud Bookmarks web client does for "Empty trashbin"
     * (`src/store/actions.js`, action `EMPTY_TRASHBIN`). The server decides what is in the trash,
     * so there is no way for the client to aim the purge at anything else.
     *
     * It also sidesteps the fact that a soft-deleted bookmark can't be purged item by item:
     * `GET /bookmark/deleted` doesn't return its `folders`, so
     * `DELETE /folder/{id}/bookmarks/{id}?hardDelete=true` has no valid parent to address and the
     * server answers 400 (verified on device 2026-07-27).
     */
    suspend fun emptyTrash()

    /** DELETE /folder/{folderId}?hardDelete=true — permanent delete of a trashed folder. */
    suspend fun hardDeleteFolder(folderId: Int): FolderResponseDTO
    
    // Tag operations
    suspend fun getTags(): List<String>
    
    suspend fun deleteTag(tag: String): TagResponseDTO
    
    suspend fun renameTag(oldTag: String, request: RenameTagRequestDTO): TagResponseDTO
    
    // Share operations
    suspend fun getFolderShares(folderId: Int): ShareResponseDTO
    
    suspend fun createShare(folderId: Int, request: CreateShareRequestDTO): ShareResponseDTO
    
    suspend fun getShare(shareId: Int): ShareResponseDTO
    
    suspend fun updateShare(shareId: Int, request: UpdateShareRequestDTO): ShareResponseDTO
    
    suspend fun deleteShare(shareId: Int): ShareResponseDTO
}
