package com.desarrollodroide.nextcloudapps.domain.repository.news

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.*
import kotlinx.coroutines.flow.Flow

interface NewsRepository {

    // Folder operations

    suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder>

    suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit>

    suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit>

    suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long): Result<Unit>

    // Feed operations

    suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long? = null): Result<NewsFeed>

    suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit>

    suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit>

    suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit>

    suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long): Result<Unit>

    // Item operations

    suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit>

    suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit>

    suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit>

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

    /** Which of these articles are still on the device: the ones of a deleted feed go with it. */
    suspend fun getStoredIds(account: NextcloudAccount, itemIds: List<Long>): Set<Long>

    /**
     * Downloads the articles **older** than the oldest one already in Room, page by page, until a short page.
     * Returns how many it saved.
     *
     * It completes a first sync that was cut short (no network, app closed): the feeds are already stored, so
     * the initial download does not repeat, and the delta pull only brings what is modified after the newest
     * article. Once everything is downloaded the first page comes back empty: one request per sync.
     */
    suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> = Result.success(0)

    // Status operations

    // Flow operations for reactive UI
    fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>>

    fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>>

    fun observeItems(
        account: NextcloudAccount,
        type: NewsItemType = NewsItemType.ALL,
        id: Long = 0
    ): Flow<List<NewsItem>>

    fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>>

    fun observeStarredCount(account: NextcloudAccount): Flow<Int>

    // Initial sync
    suspend fun performInitialSync(
        account: NextcloudAccount,
        onProgress: ((itemsSynced: Int) -> Unit)? = null
    ): Result<Unit>

    // Regular sync

    // Cache management
    suspend fun clearLocalCache()
}
