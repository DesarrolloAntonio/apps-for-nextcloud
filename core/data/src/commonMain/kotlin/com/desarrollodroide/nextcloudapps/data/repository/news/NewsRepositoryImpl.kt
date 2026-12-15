package com.desarrollodroide.nextcloudapps.data.repository.news

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex

class NewsRepositoryImpl(
    private val newsApi: NewsApi,
    private val newsItemDao: NewsItemDao,
    private val newsFeedDao: NewsFeedDao,
    private val newsFolderDao: NewsFolderDao
) : NewsRepository {

    private val logger = Logger.withTag("NewsRepositoryImpl")

    private val olderItemsMutex = Mutex()

    // ==================== Flow operations: Room is the source of truth ====================

    override fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>> {
        return newsFolderDao.observeFolders(account.id).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>> {
        return newsFeedDao.observeFeeds(account.id).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeItems(
        account: NextcloudAccount,
        type: NewsItemType,
        id: Long
    ): Flow<List<NewsItem>> {
        return when (type) {
            NewsItemType.ALL -> newsItemDao.observeAllItems(account.id)
            NewsItemType.STARRED -> newsItemDao.observeStarredItems(account.id)
            NewsItemType.FEED -> newsItemDao.observeItemsByFeed(account.id, id)
            NewsItemType.FOLDER -> newsItemDao.observeItemsByFolder(account.id, id)
        }.map { entities -> entities.map { it.toDomain() } }
    }

    override fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>> {
        return newsItemDao.observeUnreadItems(account.id).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeStarredCount(account: NextcloudAccount): Flow<Int> {
        return newsItemDao.observeStarredCount(account.id)
    }

    // ==================== Sync operations ====================

    override suspend fun performInitialSync(
        account: NextcloudAccount,
        onProgress: ((itemsSynced: Int) -> Unit)?
    ): Result<Unit> {
        return try {
            logger.d { "Performing initial sync for account ${account.id}" }

            // 1. Fetch folders and feeds first (small payloads, populates sidebar immediately)
            val foldersResponse = newsApi.getFolders()
            val folderEntities = foldersResponse.folders.map { it.toEntity(account.id) }
            newsFolderDao.upsertFolders(folderEntities)
            newsFolderDao.deleteRemovedFolders(account.id, folderEntities.map { it.id })

            val feedsResponse = newsApi.getFeeds()
            val feedEntities = feedsResponse.feeds.map { it.toEntity(account.id) }
            newsFeedDao.upsertFeeds(feedEntities)
            newsFeedDao.deleteRemovedFeeds(account.id, feedEntities.map { it.id })

            logger.d { "Initial sync: ${folderEntities.size} folders, ${feedEntities.size} feeds persisted" }

            // 2. Fetch items in paginated batches to avoid OOM
            val batchSize = 200
            var totalItemsSynced = 0
            var offset = 0L
            var hasMore = true

            onProgress?.invoke(0)

            while (hasMore) {
                val response = newsApi.getItems(
                    batchSize = batchSize,
                    offset = offset,
                    getRead = true
                )
                val items = response.items
                if (items.isNotEmpty()) {
                    newsItemDao.upsertItems(items.map { it.toEntity(account.id) })
                    totalItemsSynced += items.size
                    // Next page: offset = oldest item ID in this batch
                    offset = items.minOf { it.id }
                    onProgress?.invoke(totalItemsSynced)
                    logger.d { "Initial sync batch: ${items.size} items (total: $totalItemsSynced)" }
                }
                hasMore = items.size >= batchSize
            }

            logger.d {
                "Initial sync complete: ${folderEntities.size} folders, " +
                    "${feedEntities.size} feeds, $totalItemsSynced items"
            }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Initial sync failed" }
            Result.failure(e)
        }
    }

    override suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> {
        // Every return to News asks for it, and a page can take a minute on a slow server.
        if (!olderItemsMutex.tryLock()) return Result.success(0)
        return try {
            // With no articles, start from the newest one (offset 0). The initial sync is only repeated if
            // there are NO feeds either, so it would not cover one interrupted between feeds and articles.
            var offset = newsItemDao.getMinItemId(account.id) ?: 0L
            val batchSize = 200
            var total = 0
            while (true) {
                val items = newsApi.getItems(batchSize = batchSize, offset = offset, getRead = true).items
                if (items.isNotEmpty()) {
                    // Everything is older than what is stored, so none of this has pending local changes to
                    // overwrite.
                    newsItemDao.upsertItems(items.map { it.toEntity(account.id) })
                    total += items.size
                    offset = items.minOf { it.id }
                }
                if (items.size < batchSize) break
            }
            if (total > 0) logger.d { "fetchOlderItems: completed $total older articles" }
            Result.success(total)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "fetchOlderItems failed; retrying on the next sync" }
            Result.failure(e)
        } finally {
            olderItemsMutex.unlock()
        }
    }

    // ==================== Item state: optimistic update in Room ====================

    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsItemDao.updateReadStatus(itemId, unread = false, NewsReadSyncStatus.PENDING_READ)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsItemDao.updateReadStatus(itemId, unread = true, NewsReadSyncStatus.PENDING_UNREAD)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return try {
            newsItemDao.updateMultipleReadStatus(itemIds, unread = false, NewsReadSyncStatus.PENDING_READ)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return try {
            newsItemDao.updateMultipleReadStatus(itemIds, unread = true, NewsReadSyncStatus.PENDING_UNREAD)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsItemDao.updateStarredStatus(itemId, starred = true, NewsStarSyncStatus.PENDING_STAR)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsItemDao.updateStarredStatus(itemId, starred = false, NewsStarSyncStatus.PENDING_UNSTAR)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit> {
        return try {
            // Optimistic local update — Room Flow updates UI immediately
            newsItemDao.markAllAsRead(account.id, newestItemId, NewsReadSyncStatus.PENDING_READ)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem? =
        newsItemDao.getItemById(itemId, account.id)?.toDomain()

    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        if (itemIds.isEmpty()) return Result.success(Unit)
        return try {
            // Same as the rest: optimistic in Room, and the PENDING_READ queue already drains by itself.
            // In chunks because SQLite has a limit on variables per statement (999 by default).
            itemIds.chunked(500).forEach { batch ->
                newsItemDao.markPendingRead(account.id, batch, NewsReadSyncStatus.PENDING_READ)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ==================== Folder CRUD: direct to API ====================

    override suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder> {
        return try {
            val response = newsApi.createFolder(name)
            val folderDto = response.folders.firstOrNull()
                ?: return Result.failure(IllegalStateException("Failed to create folder"))
            newsFolderDao.upsertFolders(listOf(folderDto.toEntity(account.id)))
            Result.success(NewsFolder(id = folderDto.id, name = folderDto.name))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> {
        return try {
            newsApi.deleteFolder(folderId)
            // The server leaves the folder's feeds at the root, it does not delete them. If the same is not
            // done here, they keep pointing at a folder that no longer exists and are not shown anywhere
            // until the next full sync.
            newsFeedDao.moveFeedsToRoot(account.id, folderId)
            val remaining = newsFolderDao.getFolders(account.id).filter { it.id != folderId }
            newsFolderDao.deleteRemovedFolders(account.id, remaining.map { it.id })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit> {
        return try {
            newsApi.renameFolder(folderId, name)
            // Refresh from server
            val foldersResponse = newsApi.getFolders()
            newsFolderDao.upsertFolders(foldersResponse.folders.map { it.toEntity(account.id) })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markFolderRead(
        account: NextcloudAccount,
        folderId: Long,
        newestItemId: Long
    ): Result<Unit> {
        return try {
            // Optimistic local update — Room Flow updates UI immediately
            newsItemDao.markFolderAsRead(account.id, folderId, newestItemId, NewsReadSyncStatus.PENDING_READ)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ==================== Feed CRUD: direct to API ====================

    override suspend fun createFeed(
        account: NextcloudAccount,
        url: String,
        folderId: Long?
    ): Result<NewsFeed> {
        return try {
            val response = newsApi.createFeed(url, folderId)
            val feedDto = response.feeds.firstOrNull()
                ?: return Result.failure(IllegalStateException("Failed to create feed"))
            newsFeedDao.upsertFeeds(listOf(feedDto.toEntity(account.id)))
            Result.success(feedDto.let {
                NewsFeed(
                    id = it.id, url = it.url, title = it.title, faviconLink = it.faviconLink,
                    added = it.added, folderId = it.folderId, unreadCount = it.unreadCount,
                    ordering = it.ordering, link = it.link, pinned = it.pinned,
                    updateErrorCount = it.updateErrorCount, lastUpdateError = it.lastUpdateError
                )
            })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit> {
        return try {
            newsApi.deleteFeed(feedId)
            val remaining = newsFeedDao.getFeeds(account.id).filter { it.id != feedId }
            newsFeedDao.deleteRemovedFeeds(account.id, remaining.map { it.id })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit> {
        return try {
            newsApi.moveFeed(feedId, folderId)
            val feedsResponse = newsApi.getFeeds()
            newsFeedDao.upsertFeeds(feedsResponse.feeds.map { it.toEntity(account.id) })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit> {
        return try {
            newsApi.renameFeed(feedId, feedTitle)
            val feedsResponse = newsApi.getFeeds()
            newsFeedDao.upsertFeeds(feedsResponse.feeds.map { it.toEntity(account.id) })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markFeedRead(
        account: NextcloudAccount,
        feedId: Long,
        newestItemId: Long
    ): Result<Unit> {
        return try {
            // Optimistic local update — Room Flow updates UI immediately
            newsItemDao.markFeedAsRead(account.id, feedId, newestItemId, NewsReadSyncStatus.PENDING_READ)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ==================== Cache management ====================

    override suspend fun clearLocalCache() {
        logger.d { "Clearing all News local cache" }
        newsItemDao.deleteAll()
        newsFeedDao.deleteAll()
        newsFolderDao.deleteAll()
        logger.d { "All News tables cleared" }
    }

}
