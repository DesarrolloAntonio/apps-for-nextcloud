package com.desarrollodroide.nextcloudapps.data.repository.news

import com.desarrollodroide.nextcloudapps.data.database.dao.FeedUnreadCount
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemMarks
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** The three News tables in memory, with their foreign keys: they refuse the same rows as the real database. */
class FakeNewsRoom {
    val folders = MutableStateFlow(emptyMap<Long, NewsFolderEntity>())
    val feeds = MutableStateFlow(emptyMap<Long, NewsFeedEntity>())
    val items = MutableStateFlow(emptyMap<Long, NewsItemEntity>())

    /** Runs when somebody has just read what is pending: between one statement and the next the user can do things. */
    var afterReadingPending: suspend () -> Unit = {}

    val folderDao: NewsFolderDao = Folders()
    val feedDao: NewsFeedDao = Feeds()
    val itemDao: NewsItemDao = Items()

    private fun refuse(): Nothing = throw IllegalStateException("FOREIGN KEY constraint failed")

    private inner class Folders : NewsFolderDao {
        override fun observeFolders(accountId: String) = folders.map { it.values.toList() }
        override suspend fun getFolders(accountId: String) = folders.value.values.toList()
        override suspend fun upsertFolders(folders: List<NewsFolderEntity>) {
            this@FakeNewsRoom.folders.value += folders.associateBy { it.id }
        }

        override suspend fun deleteRemovedFolders(accountId: String, serverIds: List<Long>) {
            folders.value = folders.value.filterKeys { it in serverIds }
            feeds.value = feeds.value.mapValues { (_, feed) ->
                if (feed.folderId in folders.value) feed else feed.copy(folderId = null)
            }
        }

        override suspend fun deleteAll() = deleteRemovedFolders("", emptyList())
    }

    private inner class Feeds : NewsFeedDao {
        override fun observeFeeds(accountId: String) = feeds.map { it.values.toList() }
        override suspend fun getFeeds(accountId: String) = feeds.value.values.toList()
        override suspend fun upsertFeeds(feeds: List<NewsFeedEntity>) {
            if (feeds.any { it.folderId != null && it.folderId !in folders.value }) refuse()
            this@FakeNewsRoom.feeds.value += feeds.associateBy { it.id }
        }

        override suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>) {
            feeds.value = feeds.value.filterKeys { it in serverIds }
            items.value = items.value.filterValues { it.feedId in feeds.value }
        }

        override suspend fun moveFeedsToRoot(accountId: String, folderId: Long) {
            feeds.value = feeds.value.mapValues { (_, feed) ->
                if (feed.folderId == folderId) feed.copy(folderId = null) else feed
            }
        }

        override suspend fun deleteAll() = deleteRemovedFeeds("", emptyList())
    }

    private inner class Items : NewsItemDao {
        private fun list(which: (NewsItemEntity) -> Boolean) =
            items.map { all -> all.values.filter(which).sortedByDescending { it.pubDate } }

        private fun change(which: (NewsItemEntity) -> Boolean, how: (NewsItemEntity) -> NewsItemEntity) {
            items.value = items.value.mapValues { (_, item) -> if (which(item)) how(item) else item }
        }

        private fun read(status: NewsReadSyncStatus, which: (NewsItemEntity) -> Boolean) =
            change({ it.unread && which(it) }) { it.copy(unread = false, readSyncStatus = status) }

        override fun observeAllItems(accountId: String) = list { true }
        override fun observeUnreadItems(accountId: String) = list { it.unread }
        override fun observeStarredItems(accountId: String) = list { it.starred }
        override fun observeItemsByFeed(accountId: String, feedId: Long) = list { it.feedId == feedId }
        override fun observeItemsByFolder(accountId: String, folderId: Long) =
            list { feeds.value[it.feedId]?.folderId == folderId }

        override suspend fun getItemById(itemId: Long, accountId: String) = items.value[itemId]
        override suspend fun getStoredIds(accountId: String, itemIds: List<Long>) = itemIds.filter { it in items.value }
        override suspend fun upsertItems(items: List<NewsItemEntity>) {
            if (items.any { it.feedId !in feeds.value }) refuse()
            this@FakeNewsRoom.items.value += items.associateBy { it.id }
        }

        override suspend fun saveUpdates(items: List<NewsItemEntity>) = transaction { super.saveUpdates(items) }

        override suspend fun saveMissing(accountId: String, page: List<NewsItemEntity>) =
            transaction { super.saveMissing(accountId, page) }

        /** Whoever wants to write in the middle waits for the end. */
        private suspend fun <T> transaction(work: suspend () -> T): T {
            val waiting = afterReadingPending
            afterReadingPending = {}
            val result = try { work() } finally { afterReadingPending = waiting }
            waiting()
            return result
        }

        override suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus) =
            change({ it.id == itemId }) { it.copy(unread = unread, readSyncStatus = syncStatus) }

        override suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus) =
            change({ it.id == itemId }) { it.copy(starred = starred, starSyncStatus = syncStatus) }

        override suspend fun updateMultipleReadStatus(
            itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus
        ) = change({ it.id in itemIds }) { it.copy(unread = unread, readSyncStatus = syncStatus) }

        override suspend fun markReadSyncedIfUnchanged(
            itemIds: List<Long>, expected: NewsReadSyncStatus, newStatus: NewsReadSyncStatus
        ) = change({ it.id in itemIds && it.readSyncStatus == expected }) { it.copy(readSyncStatus = newStatus) }

        override suspend fun markStarSyncedIfUnchanged(
            itemIds: List<Long>, expected: NewsStarSyncStatus, newStatus: NewsStarSyncStatus
        ) = change({ it.id in itemIds && it.starSyncStatus == expected }) { it.copy(starSyncStatus = newStatus) }

        override suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsReadSyncStatus) =
            read(syncStatus) { it.id <= newestItemId }

        override suspend fun markPendingRead(accountId: String, itemIds: List<Long>, syncStatus: NewsReadSyncStatus) =
            read(syncStatus) { it.id in itemIds }

        override suspend fun markFeedAsRead(
            accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus
        ) = read(syncStatus) { it.feedId == feedId && it.id <= newestItemId }

        override suspend fun markFolderAsRead(
            accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus
        ) = read(syncStatus) { feeds.value[it.feedId]?.folderId == folderId && it.id <= newestItemId }

        override suspend fun getMaxLastModified(accountId: String) =
            items.value.values.mapNotNull { it.lastModified }.maxOrNull()

        override suspend fun hasItems(accountId: String) = items.value.isNotEmpty()
        override suspend fun getPendingSyncItems(accountId: String) = pending { true }
        override suspend fun getPendingAmong(itemIds: List<Long>) = pending { it.id in itemIds }

        private suspend fun pending(which: (NewsItemEntity) -> Boolean): List<NewsItemMarks> {
            val marks = items.value.values.filter { isPending(it) && which(it) }
                .map { NewsItemMarks(it.id, it.unread, it.starred, it.readSyncStatus, it.starSyncStatus) }
            afterReadingPending()
            return marks
        }

        private fun isPending(item: NewsItemEntity) =
            item.readSyncStatus != NewsReadSyncStatus.SYNCED || item.starSyncStatus != NewsStarSyncStatus.SYNCED

        override fun observePendingSyncCount(accountId: String) = items.map { it.values.count(::isPending) }
        override fun observeStarredCount(accountId: String) = items.map { all -> all.values.count { it.starred } }

        override suspend fun getUnreadCountByFeed(accountId: String) = items.value.values
            .filter { it.unread && it.readSyncStatus == NewsReadSyncStatus.SYNCED }
            .groupingBy { it.feedId }.eachCount().map { FeedUnreadCount(it.key, it.value) }

        override suspend fun markFeedReadBefore(accountId: String, feedId: Long, oldestId: Long) = change({
            it.feedId == feedId && it.unread && it.readSyncStatus == NewsReadSyncStatus.SYNCED && it.id < oldestId
        }) { it.copy(unread = false) }

        override suspend fun getStarredSyncedItemIds(accountId: String) = items.value.values
            .filter { it.starred && it.starSyncStatus == NewsStarSyncStatus.SYNCED }
            .sortedBy { it.pubDate }.map { it.id }

        override suspend fun unstarItems(itemIds: List<Long>) =
            change({ it.id in itemIds && it.starSyncStatus == NewsStarSyncStatus.SYNCED }) { it.copy(starred = false) }

        override suspend fun deleteAll() { items.value = emptyMap() }
    }
}
