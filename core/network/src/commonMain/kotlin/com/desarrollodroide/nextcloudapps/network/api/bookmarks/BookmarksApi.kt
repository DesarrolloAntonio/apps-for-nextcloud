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
        duplicated: Boolean? = null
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
