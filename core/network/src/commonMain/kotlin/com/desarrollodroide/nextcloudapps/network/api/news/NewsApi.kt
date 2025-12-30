package com.desarrollodroide.nextcloudapps.network.api.news

import com.desarrollodroide.nextcloudapps.network.model.response.news.*

interface NewsApi {

    // Folder operations
    suspend fun getFolders(): NewsFolderResponseDTO

    suspend fun createFolder(name: String): NewsFolderResponseDTO

    suspend fun deleteFolder(folderId: Long)

    suspend fun renameFolder(folderId: Long, name: String)

    suspend fun markFolderRead(folderId: Long, newestItemId: Long)

    // Feed operations
    suspend fun getFeeds(): NewsFeedResponseDTO

    suspend fun createFeed(url: String, folderId: Long? = null): NewsFeedResponseDTO

    suspend fun deleteFeed(feedId: Long)

    suspend fun moveFeed(feedId: Long, folderId: Long?)

    suspend fun renameFeed(feedId: Long, feedTitle: String)

    suspend fun markFeedRead(feedId: Long, newestItemId: Long)

    // Item operations
    suspend fun getItems(
        batchSize: Int = -1,
        offset: Long = 0,
        type: Int = 3,
        id: Long = 0,
        getRead: Boolean = true,
        oldestFirst: Boolean = false
    ): NewsItemResponseDTO

    suspend fun getUpdatedItems(
        lastModified: Long,
        type: Int = 3,
        id: Long = 0
    ): NewsItemResponseDTO

    suspend fun markItemRead(itemId: Long)

    suspend fun markItemUnread(itemId: Long)

    suspend fun markMultipleItemsRead(itemIds: List<Long>)

    suspend fun markMultipleItemsUnread(itemIds: List<Long>)

    suspend fun markItemStarred(itemId: Long)

    suspend fun markItemUnstarred(itemId: Long)

    suspend fun markMultipleItemsStarred(itemIds: List<Long>)

    suspend fun markMultipleItemsUnstarred(itemIds: List<Long>)

    suspend fun markAllItemsRead(newestItemId: Long)

    // Status operations
    suspend fun getVersion(): NewsVersionDTO

    suspend fun getStatus(): NewsStatusDTO
}
