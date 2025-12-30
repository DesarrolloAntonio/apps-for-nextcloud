package com.desarrollodroide.nextcloudapps.data.repository.news

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class NewsRepositoryImpl(
    private val newsApi: NewsApi
) : NewsRepository {

    // Mappers
    private fun NewsFolderDTO.toDomain() = NewsFolder(
        id = id,
        name = name
    )

    private fun NewsFeedDTO.toDomain() = NewsFeed(
        id = id,
        url = url,
        title = title,
        faviconLink = faviconLink,
        added = added,
        folderId = folderId,
        unreadCount = unreadCount,
        ordering = ordering,
        link = link,
        pinned = pinned,
        updateErrorCount = updateErrorCount,
        lastUpdateError = lastUpdateError
    )

    private fun NewsItemDTO.toDomain() = NewsItem(
        id = id,
        guid = guid,
        guidHash = guidHash,
        url = url,
        title = title,
        author = author,
        pubDate = pubDate,
        body = body,
        enclosureMime = enclosureMime,
        enclosureLink = enclosureLink,
        mediaThumbnail = mediaThumbnail,
        mediaDescription = mediaDescription,
        feedId = feedId,
        unread = unread,
        starred = starred,
        lastModified = lastModified,
        fingerprint = fingerprint,
        rtl = rtl
    )

    private fun NewsWarningsDTO.toDomain() = NewsWarnings(
        improperlyConfiguredCron = improperlyConfiguredCron,
        incorrectDbCharset = incorrectDbCharset
    )

    private fun NewsStatusDTO.toDomain() = NewsStatus(
        version = version,
        warnings = warnings.toDomain()
    )

    // Folder operations
    override suspend fun getFolders(account: NextcloudAccount): Result<List<NewsFolder>> {
        return try {
            val response = newsApi.getFolders()
            Result.success(response.folders.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder> {
        return try {
            val response = newsApi.createFolder(name)
            response.folders.firstOrNull()?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to create folder"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> {
        return try {
            newsApi.deleteFolder(folderId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String): Result<Unit> {
        return try {
            newsApi.renameFolder(folderId, name)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long): Result<Unit> {
        return try {
            newsApi.markFolderRead(folderId, newestItemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Feed operations
    override suspend fun getFeeds(account: NextcloudAccount): Result<List<NewsFeed>> {
        return try {
            val response = newsApi.getFeeds()
            Result.success(response.feeds.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?): Result<NewsFeed> {
        return try {
            val response = newsApi.createFeed(url, folderId)
            response.feeds.firstOrNull()?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to create feed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long): Result<Unit> {
        return try {
            newsApi.deleteFeed(feedId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?): Result<Unit> {
        return try {
            newsApi.moveFeed(feedId, folderId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String): Result<Unit> {
        return try {
            newsApi.renameFeed(feedId, feedTitle)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long): Result<Unit> {
        return try {
            newsApi.markFeedRead(feedId, newestItemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Item operations
    override suspend fun getItems(
        account: NextcloudAccount,
        batchSize: Int,
        offset: Long,
        type: NewsItemType,
        id: Long,
        getRead: Boolean,
        oldestFirst: Boolean
    ): Result<List<NewsItem>> {
        return try {
            val response = newsApi.getItems(
                batchSize = batchSize,
                offset = offset,
                type = type.value,
                id = id,
                getRead = getRead,
                oldestFirst = oldestFirst
            )
            Result.success(response.items.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getUnreadItems(account: NextcloudAccount): Result<List<NewsItem>> {
        return getItems(
            account = account,
            type = NewsItemType.ALL,
            getRead = false,
            batchSize = -1
        )
    }

    override suspend fun getStarredItems(account: NextcloudAccount): Result<List<NewsItem>> {
        return getItems(
            account = account,
            type = NewsItemType.STARRED,
            getRead = true,
            batchSize = -1
        )
    }

    override suspend fun getUpdatedItems(
        account: NextcloudAccount,
        lastModified: Long,
        type: NewsItemType,
        id: Long
    ): Result<List<NewsItem>> {
        return try {
            val response = newsApi.getUpdatedItems(
                lastModified = lastModified,
                type = type.value,
                id = id
            )
            Result.success(response.items.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsApi.markItemRead(itemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsApi.markItemUnread(itemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return try {
            newsApi.markMultipleItemsRead(itemIds)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return try {
            newsApi.markMultipleItemsUnread(itemIds)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsApi.markItemStarred(itemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long): Result<Unit> {
        return try {
            newsApi.markItemUnstarred(itemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return try {
            newsApi.markMultipleItemsStarred(itemIds)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> {
        return try {
            newsApi.markMultipleItemsUnstarred(itemIds)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long): Result<Unit> {
        return try {
            newsApi.markAllItemsRead(newestItemId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Status operations
    override suspend fun getVersion(account: NextcloudAccount): Result<String> {
        return try {
            val response = newsApi.getVersion()
            Result.success(response.version)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getStatus(account: NextcloudAccount): Result<NewsStatus> {
        return try {
            val response = newsApi.getStatus()
            Result.success(response.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Flow operations
    override fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>> {
        return flow {
            getFolders(account).onSuccess { folders ->
                emit(folders)
            }.onFailure {
                emit(emptyList())
            }
        }
    }

    override fun observeFeeds(account: NextcloudAccount): Flow<List<NewsFeed>> {
        return flow {
            getFeeds(account).onSuccess { feeds ->
                emit(feeds)
            }.onFailure {
                emit(emptyList())
            }
        }
    }

    override fun observeItems(
        account: NextcloudAccount,
        type: NewsItemType,
        id: Long
    ): Flow<List<NewsItem>> {
        return flow {
            getItems(account = account, type = type, id = id).onSuccess { items ->
                emit(items)
            }.onFailure {
                emit(emptyList())
            }
        }
    }

    override fun observeUnreadItems(account: NextcloudAccount): Flow<List<NewsItem>> {
        return flow {
            getUnreadItems(account).onSuccess { items ->
                emit(items)
            }.onFailure {
                emit(emptyList())
            }
        }
    }

    override fun observeStarredItems(account: NextcloudAccount): Flow<List<NewsItem>> {
        return flow {
            getStarredItems(account).onSuccess { items ->
                emit(items)
            }.onFailure {
                emit(emptyList())
            }
        }
    }

    // Initial sync - fetches all necessary data for first time use
    override suspend fun performInitialSync(account: NextcloudAccount): Result<Unit> {
        return try {
            // Fetch unread articles
            getUnreadItems(account).getOrThrow()
            // Fetch starred articles
            getStarredItems(account).getOrThrow()
            // Fetch folders
            getFolders(account).getOrThrow()
            // Fetch feeds
            getFeeds(account).getOrThrow()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Regular sync - fetches only updated items
    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long): Result<Unit> {
        return try {
            getUpdatedItems(account, lastModified).getOrThrow()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
