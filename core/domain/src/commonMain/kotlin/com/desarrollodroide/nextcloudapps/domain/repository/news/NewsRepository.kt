package com.desarrollodroide.nextcloudapps.domain.repository.news

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.*
import kotlinx.coroutines.flow.Flow

interface NewsRepository {

    // Folder operations
    suspend fun getFolders(account: NextcloudAccount): Result<List<NewsFolder>>

    suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder>

    suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit>

    suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit>

    suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long): Result<Unit>

    // Feed operations
    suspend fun getFeeds(account: NextcloudAccount): Result<List<NewsFeed>>

    suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long? = null): Result<NewsFeed>

    suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit>

    suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit>

    suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit>

    suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long): Result<Unit>

    // Item operations
    suspend fun getItems(
        account: NextcloudAccount,
        batchSize: Int = -1,
        offset: Long = 0,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0,
        getRead: Boolean = true,
        oldestFirst: Boolean = false
    ): Result<List<NewsItem>>

    suspend fun getUnreadItems(account: NextcloudAccount): Result<List<NewsItem>>

    suspend fun getStarredItems(account: NextcloudAccount): Result<List<NewsItem>>

    suspend fun getUpdatedItems(
        account: NextcloudAccount,
        lastModified: Long,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0
    ): Result<List<NewsItem>>

    suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit>

    /** Marks as read exactly [itemIds]: the scope is the list, not a cut by id. */
    suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    /**
     * A **whole** article (with its untrimmed body) from Room.
     *
     * The account-wide lists carry a trimmed body so as not to put 50 MB in memory; the detail needs
     * the full text, and asks for it by id.
     */
    suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem?

    /**
     * Downloads the articles **older** than the oldest one already in Room, page by page, until a
     * short page. Returns how many it saved.
     *
     * If the first sync was cut short (no network, app closed), the feeds were already stored, so it
     * never repeated, and the delta pull only brings what was modified after the newest article: the
     * account stayed forever with whatever arrived (400 of 4,653 articles, measured). With the full
     * download, the first page comes back empty: one request per sync.
     */
    suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> = Result.success(0)

    // Status operations
    suspend fun getVersion(account: NextcloudAccount): Result<String>

    suspend fun getStatus(account: NextcloudAccount): Result<NewsStatus>

    // Flow operations for reactive UI
    fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>>

    fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>>

    fun observeItems(
        account: NextcloudAccount,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0
    ): Flow<List<NewsItem>>

    fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>>

    fun observeStarredItems(account: NextcloudAccount): Flow<List<NewsItem>>

    fun observeStarredCount(account: NextcloudAccount): Flow<Int>

    // Initial sync
    suspend fun performInitialSync(
        account: NextcloudAccount,
        onProgress: ((itemsSynced: Int) -> Unit)? = null
    ): Result<Unit>

    // Regular sync
    suspend fun syncItems(account: NextcloudAccount, lastModified: Long): Result<Unit>

    // Cache management
    suspend fun clearLocalCache()
}
