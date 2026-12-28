package com.desarrollodroide.nextcloudapps.data.repository.news

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.NewsSyncManager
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
    ): Result<Unit> = suspendRunCatching {
        logger.d { "Performing initial sync for account ${account.id}" }
        val session = memory.signOutGuard.begin()

        // Folders and feeds first: they are small and fill the sidebar.
        newsApi.refreshSubscriptions(account.id, newsFolderDao, newsFeedDao, session)
        onProgress?.invoke(0)
        val total = downloadOlderItems(account.id, session, isFirst = true, onProgress)
        logger.d { "Initial sync complete: $total articles" }
    }.onFailure { e -> logger.e(e) { "Initial sync failed" } }

    override suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> {
        // Every return to News asks for it, and a page can take a minute on a slow server.
        if (!olderItemsMutex.tryLock()) return Result.success(0)
        return try {
            val total = downloadOlderItems(account.id, memory.signOutGuard.begin())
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
     *
     * @param isFirst there is nothing here yet: the starred ones go right behind the first page.
     */
    private suspend fun downloadOlderItems(
        accountId: String,
        session: SignOutGuard.Session,
        isFirst: Boolean = false,
        onProgress: ((Int) -> Unit)? = null
    ): Int {
        // It is not worked out from the oldest one stored: that one can have come on its own, for having changed.
        if (!newsItemDao.hasItems(accountId)) memory.forgetDownload()
        var total = 0
        while (!session.isOver && !memory.hasAllArticles) {
            val downTo = memory.downloadedDownTo
            val items = newsApi.getItems(batchSize = pageSize, offset = downTo ?: 0L, getRead = true).items
            val oldest = items.minOfOrNull { it.id }
            // A server that sends again what has already come has nothing else to give, and it would go on for ever.
            val isNew = oldest != null && (downTo == null || oldest < downTo)
            val isSaved = session.saveIfOpen {
                if (isNew) {
                    newsItemDao.saveMissing(accountId, items.map { it.toEntity(accountId) })
                    memory.downloadedDownTo = oldest
                }
                if (!isNew || items.size < pageSize) memory.hasAllArticles = true
            }
            // Somebody has signed out while the page was coming: it is of no use, and the next one would be of the
            // account that has signed in.
            if (!isSaved) return total
            if (isNew) {
                total += items.size
                onProgress?.invoke(total)
            }
            if (isFirst && downTo == null) downloadStarred(accountId, session)
        }
        return total
    }

    /**
     * What somebody stars is usually old, and with thousands of articles its page can take an hour to come. Until then
     * "Starred" would be empty, as if there were none.
     */
    private suspend fun downloadStarred(accountId: String, session: SignOutGuard.Session) {
        val starred = try {
            newsApi.getItems(batchSize = -1, type = NewsSyncManager.STARRED_ITEMS_TYPE, getRead = true).items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "The starred articles will come with their pages" }
            return
        }
        session.saveIfOpen { newsItemDao.saveMissing(accountId, starred.map { it.toEntity(accountId) }) }
    }

    // ==================== Item state: optimistic update in Room ====================

    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit> = suspendRunCatching {
        newsItemDao.updateReadStatus(itemId, unread = false, NewsReadSyncStatus.PENDING_READ)
    }

    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit> = suspendRunCatching {
        newsItemDao.updateReadStatus(itemId, unread = true, NewsReadSyncStatus.PENDING_UNREAD)
    }

    override suspend fun markMultipleItemsRead(
        account: NextcloudAccount,
        itemIds: List<Long>
    ): Result<Unit> = suspendRunCatching {
        newsItemDao.updateMultipleReadStatus(itemIds, unread = false, NewsReadSyncStatus.PENDING_READ)
    }

    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit> = suspendRunCatching {
        newsItemDao.updateStarredStatus(itemId, starred = true, NewsStarSyncStatus.PENDING_STAR)
    }

    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit> = suspendRunCatching {
        newsItemDao.updateStarredStatus(itemId, starred = false, NewsStarSyncStatus.PENDING_UNSTAR)
    }

    override suspend fun markAllItemsRead(
        account: NextcloudAccount,
        newestItemId: Long
    ): Result<Unit> = suspendRunCatching {
        // Optimistic local update — Room Flow updates UI immediately
        newsItemDao.markAllAsRead(account.id, newestItemId, NewsReadSyncStatus.PENDING_READ)
    }

    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long): NewsItem? =
        newsItemDao.getItemById(itemId, account.id)?.toDomain()

    // In chunks because SQLite has a limit on variables per statement (999 by default).
    override suspend fun getStoredIds(account: NextcloudAccount, itemIds: List<Long>): Set<Long> =
        itemIds.chunked(500).flatMap { newsItemDao.getStoredIds(account.id, it) }.toSet()

    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        if (itemIds.isEmpty()) return Result.success(Unit)
        return suspendRunCatching {
            // Same as the rest: optimistic in Room, and the PENDING_READ queue already drains by itself.
            // In chunks because SQLite has a limit on variables per statement (999 by default).
            itemIds.chunked(500).forEach { batch ->
                newsItemDao.markPendingRead(account.id, batch, NewsReadSyncStatus.PENDING_READ)
            }
        }
    }

    // ==================== Folder CRUD: direct to API ====================

    override suspend fun createFolder(
        account: NextcloudAccount,
        name: String
    ): Result<NewsFolder> = suspendRunCatching {
        val session = memory.signOutGuard.begin()
        val folderDto = newsApi.createFolder(name).folders.firstOrNull() ?: error("Failed to create folder")
        session.saveIfOpen { newsFolderDao.upsertFolders(listOf(folderDto.toEntity(account.id))) }
        NewsFolder(id = folderDto.id, name = folderDto.name)
    }

    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> = arranging.withLock {
        val session = memory.signOutGuard.begin()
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Some of its feeds may have left already.
            try {
                newsApi.refreshSubscriptions(account.id, newsFolderDao, newsFeedDao, session)
            } catch (again: Exception) {
                logger.w(again) { "The folder is shown as it was until the next sync" }
            }
            Result.failure(e)
        }
    }

    private suspend fun feedsInFolder(folderId: Long) = newsApi.getFeeds().feeds.filter { it.folderId == folderId }

    override suspend fun renameFolder(
        account: NextcloudAccount,
        folderId: Long,
        name: String
    ): Result<Unit> = suspendRunCatching {
        val session = memory.signOutGuard.begin()
        newsApi.renameFolder(folderId, name)
        // Refresh from server
        val foldersResponse = newsApi.getFolders()
        session.saveIfOpen { newsFolderDao.upsertFolders(foldersResponse.folders.map { it.toEntity(account.id) }) }
    }

    override suspend fun markFolderRead(
        account: NextcloudAccount,
        folderId: Long,
        newestItemId: Long
    ): Result<Unit> = suspendRunCatching {
        // Optimistic local update — Room Flow updates UI immediately
        newsItemDao.markFolderAsRead(account.id, folderId, newestItemId, NewsReadSyncStatus.PENDING_READ)
    }

    // ==================== Feed CRUD: direct to API ====================

    override suspend fun createFeed(
        account: NextcloudAccount,
        url: String,
        folderId: Long?
    ): Result<NewsFeed> = arranging.withLock {
        suspendRunCatching {
            val session = memory.signOutGuard.begin()
            requireFolder(account.id, folderId, session)
            val feed = newsApi.createFeed(url, folderId).feeds.firstOrNull() ?: error("Failed to create feed")
            saveFeeds(account.id, listOf(feed), session)
            NewsFeed(
                id = feed.id, url = feed.url, title = feed.title, faviconLink = feed.faviconLink,
                added = feed.added, folderId = feed.folderId, unreadCount = feed.unreadCount,
                ordering = feed.ordering, link = feed.link, pinned = feed.pinned,
                updateErrorCount = feed.updateErrorCount, lastUpdateError = feed.lastUpdateError
            )
        }
    }

    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit> = suspendRunCatching {
        unlessAlreadyGone { newsApi.deleteFeed(feedId) }
        val remaining = newsFeedDao.getFeeds(account.id).filter { it.id != feedId }
        newsFeedDao.deleteRemovedFeeds(account.id, remaining.map { it.id })
    }

    override suspend fun moveFeed(
        account: NextcloudAccount,
        feedId: Long,
        folderId: Long?
    ): Result<Unit> = arranging.withLock {
        suspendRunCatching {
            val session = memory.signOutGuard.begin()
            requireFolder(account.id, folderId, session)
            newsApi.moveFeed(feedId, folderId)
            saveFeeds(account.id, newsApi.getFeeds().feeds, session)
        }
    }

    override suspend fun renameFeed(
        account: NextcloudAccount,
        feedId: Long,
        feedTitle: String
    ): Result<Unit> = suspendRunCatching {
        val session = memory.signOutGuard.begin()
        newsApi.renameFeed(feedId, feedTitle)
        saveFeeds(account.id, newsApi.getFeeds().feeds, session)
    }

    /** A feed can be in a folder that has been created on the web and is not here until the next sync. */
    private suspend fun saveFeeds(accountId: String, feeds: List<NewsFeedDTO>, session: SignOutGuard.Session) {
        session.saveIfOpen {
            val folderIds = newsFolderDao.getFolders(accountId).map { it.id }
            newsFeedDao.upsertFeeds(feeds.map { it.toEntity(accountId) }.inFolders(folderIds))
        }
    }

    /**
     * A folder deleted on the web still takes feeds until the server purges it, and then they are deleted with it. If
     * [folderId] is one of those, nothing is put in it and it is no longer offered here.
     */
    private suspend fun requireFolder(accountId: String, folderId: Long?, session: SignOutGuard.Session) {
        if (folderId == null || folderId == 0L) return
        if (newsApi.getFolders().folders.any { it.id == folderId }) return
        newsApi.refreshSubscriptions(accountId, newsFolderDao, newsFeedDao, session)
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
    ): Result<Unit> = suspendRunCatching {
        // Optimistic local update — Room Flow updates UI immediately
        newsItemDao.markFeedAsRead(account.id, feedId, newestItemId, NewsReadSyncStatus.PENDING_READ)
    }

    // ==================== Cache management ====================

    override suspend fun clearLocalCache() {
        logger.d { "Clearing all News local cache" }
        memory.signOutGuard.clear {
            newsItemDao.deleteAll()
            newsFeedDao.deleteAll()
            newsFolderDao.deleteAll()
            memory.clear()
        }
        logger.d { "All News tables cleared" }
    }

}
