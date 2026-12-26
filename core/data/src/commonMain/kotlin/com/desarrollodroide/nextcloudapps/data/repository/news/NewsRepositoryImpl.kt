package com.desarrollodroide.nextcloudapps.data.repository.news

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncMemory
import com.desarrollodroide.nextcloudapps.data.sync.inFolders
import com.desarrollodroide.nextcloudapps.data.sync.refreshSubscriptions
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedDTO
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NewsRepositoryImpl(
    private val newsApi: NewsApi,
    private val newsItemDao: NewsItemDao,
    private val newsFeedDao: NewsFeedDao,
    private val newsFolderDao: NewsFolderDao,
    private val memory: NewsSyncMemory,
    /** How many articles are asked for at a time. */
    private val pageSize: Int = 200
) : NewsRepository {

    private val logger = Logger.withTag("NewsRepositoryImpl")

    private val olderItemsMutex = Mutex()

    /** Between saving a page and deleting everything. It is never held while waiting for the server. */
    private val saving = Mutex()
    private var timesCleared = 0

    /** Nothing is put in a folder while it is being emptied to delete it. */
    private val arranging = Mutex()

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

            // Folders and feeds first: they are small and fill the sidebar.
            newsApi.refreshSubscriptions(account.id, newsFolderDao, newsFeedDao)
            onProgress?.invoke(0)
            val total = downloadOlderItems(account.id, onProgress)
            logger.d { "Initial sync complete: $total articles" }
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
            val total = downloadOlderItems(account.id)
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

    /**
     * Downloads all the articles, page by page and from the newest to the oldest one. If it is interrupted, the next
     * time it goes on where it was, and once it has finished it has nothing to do. Returns how many.
     */
    private suspend fun downloadOlderItems(accountId: String, onProgress: ((Int) -> Unit)? = null): Int {
        val timesClearedBefore = timesCleared
        // It is not worked out from the oldest one stored: that one can have come on its own, for having changed.
        if (!newsItemDao.hasItems(accountId)) memory.forgetDownload()
        var total = 0
        while (timesCleared == timesClearedBefore && !memory.hasAllArticles) {
            val downTo = memory.downloadedDownTo
            val items = newsApi.getItems(batchSize = pageSize, offset = downTo ?: 0L, getRead = true).items
            val oldest = items.minOfOrNull { it.id }
            // A server that sends again what has already come has nothing else to give, and it would go on for ever.
            val isNew = oldest != null && (downTo == null || oldest < downTo)
            saving.withLock {
                // Somebody has signed out while the page was coming: it is of no use, and the next one would be of the
                // account that has signed in.
                if (timesCleared != timesClearedBefore) return total
                if (isNew) {
                    newsItemDao.saveMissing(accountId, items.map { it.toEntity(accountId) })
                    memory.downloadedDownTo = oldest
                }
                if (!isNew || items.size < pageSize) memory.hasAllArticles = true
            }
            if (isNew) {
                total += items.size
                onProgress?.invoke(total)
            }
        }
        return total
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

    // In chunks because SQLite has a limit on variables per statement (999 by default).
    override suspend fun getStoredIds(account: NextcloudAccount, itemIds: List<Long>): Set<Long> =
        itemIds.chunked(500).flatMap { newsItemDao.getStoredIds(account.id, it) }.toSet()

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

    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> = arranging.withLock {
        try {
            // The server deletes a folder with its feeds and all their articles, and what is said here is that they are
            // kept. So they leave first, also the ones that are not known here yet, and it is only deleted when empty.
            val inside = feedsInFolder(folderId)
            inside.forEach { newsApi.moveFeed(it.id, null) }
            if (inside.isNotEmpty() && feedsInFolder(folderId).isNotEmpty()) {
                throw NotPossibleException(UiMessage.REASON_REFRESH)
            }
            unlessAlreadyGone { newsApi.deleteFolder(folderId) }
            newsFeedDao.moveFeedsToRoot(account.id, folderId)
            val remaining = newsFolderDao.getFolders(account.id).filter { it.id != folderId }
            newsFolderDao.deleteRemovedFolders(account.id, remaining.map { it.id })
            Result.success(Unit)
        } catch (e: Exception) {
            // Some of its feeds may have left already.
            try {
                newsApi.refreshSubscriptions(account.id, newsFolderDao, newsFeedDao)
            } catch (again: Exception) {
                logger.w(again) { "The folder is shown as it was until the next sync" }
            }
            Result.failure(e)
        }
    }

    private suspend fun feedsInFolder(folderId: Long) = newsApi.getFeeds().feeds.filter { it.folderId == folderId }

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
    ): Result<NewsFeed> = arranging.withLock {
        try {
            requireFolder(account.id, folderId)
            val response = newsApi.createFeed(url, folderId)
            val feedDto = response.feeds.firstOrNull()
                ?: throw IllegalStateException("Failed to create feed")
            saveFeeds(account.id, listOf(feedDto))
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
            unlessAlreadyGone { newsApi.deleteFeed(feedId) }
            val remaining = newsFeedDao.getFeeds(account.id).filter { it.id != feedId }
            newsFeedDao.deleteRemovedFeeds(account.id, remaining.map { it.id })
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun moveFeed(
        account: NextcloudAccount,
        feedId: Long,
        folderId: Long?
    ): Result<Unit> = arranging.withLock {
        try {
            requireFolder(account.id, folderId)
            newsApi.moveFeed(feedId, folderId)
            refreshFeeds(account.id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit> {
        return try {
            newsApi.renameFeed(feedId, feedTitle)
            refreshFeeds(account.id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun refreshFeeds(accountId: String) = saveFeeds(accountId, newsApi.getFeeds().feeds)

    /** A feed can be in a folder that has been created on the web and is not here until the next sync. */
    private suspend fun saveFeeds(accountId: String, feeds: List<NewsFeedDTO>) {
        val folderIds = newsFolderDao.getFolders(accountId).map { it.id }
        newsFeedDao.upsertFeeds(feeds.map { it.toEntity(accountId) }.inFolders(folderIds))
    }

    /**
     * A folder deleted on the web still takes feeds until the server purges it, and then they are deleted with it. If
     * [folderId] is one of those, nothing is put in it and it is no longer offered here.
     */
    private suspend fun requireFolder(accountId: String, folderId: Long?) {
        if (folderId == null || folderId == 0L) return
        if (newsApi.getFolders().folders.any { it.id == folderId }) return
        newsApi.refreshSubscriptions(accountId, newsFolderDao, newsFeedDao)
        throw NotPossibleException(UiMessage.REASON_PARENT_GONE)
    }

    /** What somebody else has already deleted is as deleted as was asked. */
    private suspend fun unlessAlreadyGone(delete: suspend () -> Unit) {
        try {
            delete()
        } catch (e: HttpException) {
            if (e.statusCode != 404) throw e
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
        saving.withLock {
            timesCleared++
            newsItemDao.deleteAll()
            newsFeedDao.deleteAll()
            newsFolderDao.deleteAll()
            memory.clear()
        }
        logger.d { "All News tables cleared" }
    }

}
