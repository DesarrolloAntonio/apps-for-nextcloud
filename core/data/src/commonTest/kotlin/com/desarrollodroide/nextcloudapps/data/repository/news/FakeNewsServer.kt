package com.desarrollodroide.nextcloudapps.data.repository.news

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFolderResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsItemDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsItemResponseDTO

/**
 * The News app of a server, in memory, with what version 29 really does:
 * - Deleting a folder through the API deletes its feeds and their articles too.
 * - Deleting a folder or a feed on the web hides it until the next [purgeHidden]. A hidden folder is no longer listed,
 *   but its feeds are, and they still point at it.
 * - The date of an article only moves when something of it really changes, and `items/updated` includes that second.
 * - A hidden folder still takes feeds, and takes them with it when it is purged.
 * - Marking an article that does not exist is not an error.
 */
class FakeNewsServer : NewsApi {

    data class Folder(val name: String, val hidden: Boolean = false)
    data class Feed(val url: String, val title: String, val folderId: Long?, val hidden: Boolean = false)
    data class Article(val feedId: Long, val unread: Boolean, val starred: Boolean, val changedAt: Long)

    val folders = mutableMapOf<Long, Folder>()
    val feeds = mutableMapOf<Long, Feed>()
    val articles = mutableMapOf<Long, Article>()

    /** In seconds, as the API gives it. */
    var now = 1_800_000_000L
    private var lastId = 0L

    /** Before the server does what it is asked: whatever it throws never happened there. */
    var before: suspend () -> Unit = {}

    /** The server has done it and its answer is on the way: whatever it throws loses only the answer. */
    var afterwards: suspend () -> Unit = {}

    /** So that whoever goes round in circles fails instead of hanging. */
    private var requestsLeft = 5_000

    private suspend fun <T> answer(work: () -> T): T {
        check(requestsLeft-- > 0) { "Too many requests" }
        before()
        val result = work()
        afterwards()
        return result
    }

    // ==================== What happens there without the app ====================

    fun addFolder(name: String): Long = (++lastId).also { folders[it] = Folder(name) }

    fun addFeed(url: String, folderId: Long?): Long = (++lastId).also { feeds[it] = Feed(url, url, folderId) }

    fun addArticle(feedId: Long): Long = (++lastId).also { articles[it] = Article(feedId, true, false, now) }

    fun visibleFeeds() = feeds.filterValues { !it.hidden }
    fun visibleFolders() = folders.filterValues { !it.hidden }
    fun visibleArticles() = articles.filterValues { feeds[it.feedId]?.hidden == false }

    fun change(id: Long, unread: Boolean? = null, starred: Boolean? = null) {
        val old = visibleArticles()[id] ?: return
        val new = old.copy(unread = unread ?: old.unread, starred = starred ?: old.starred)
        if (new != old) articles[id] = new.copy(changedAt = now)
    }

    /** What the background job of the server does with what was deleted on the web. */
    fun purgeHidden() {
        folders.filterValues { it.hidden }.keys.toList().forEach(::dropFolder)
        feeds.filterValues { it.hidden }.keys.toList().forEach(::dropFeed)
    }

    private fun dropFolder(id: Long) {
        folders.remove(id)
        feeds.filterValues { it.folderId == id }.keys.toList().forEach(::dropFeed)
    }

    private fun dropFeed(id: Long) {
        feeds.remove(id)
        articles.entries.removeAll { it.value.feedId == id }
    }

    // ==================== API ====================

    override suspend fun getFolders() = answer {
        NewsFolderResponseDTO(visibleFolders().map { NewsFolderDTO(it.key, it.value.name) })
    }

    override suspend fun createFolder(name: String) = answer {
        val id = addFolder(name)
        NewsFolderResponseDTO(listOf(NewsFolderDTO(id, name)))
    }

    override suspend fun deleteFolder(folderId: Long) = answer {
        visibleFolder(folderId)
        dropFolder(folderId)
    }

    override suspend fun renameFolder(folderId: Long, name: String) = answer {
        folders[folderId] = visibleFolder(folderId).copy(name = name)
    }

    override suspend fun getFeeds() = answer {
        NewsFeedResponseDTO(visibleFeeds().map { dto(it.key) }, visibleArticles().values.count { it.starred })
    }

    override suspend fun createFeed(url: String, folderId: Long?) = answer {
        if (feeds.values.any { it.url == url }) throw HttpException(409, "Feed already exists")
        if (folderId != null && folderId !in folders) throw HttpException(500, "No such folder")
        val id = addFeed(url, folderId)
        repeat(3) { addArticle(id) }
        NewsFeedResponseDTO(listOf(dto(id)))
    }

    override suspend fun deleteFeed(feedId: Long) = answer {
        visibleFeed(feedId)
        dropFeed(feedId)
    }

    override suspend fun moveFeed(feedId: Long, folderId: Long?) = answer {
        val feed = visibleFeed(feedId)
        if (folderId != null && folderId !in folders) throw HttpException(500, "No such folder")
        feeds[feedId] = feed.copy(folderId = folderId)
    }

    override suspend fun renameFeed(feedId: Long, feedTitle: String) = answer {
        feeds[feedId] = visibleFeed(feedId).copy(title = feedTitle)
    }

    override suspend fun getItems(
        batchSize: Int, offset: Long, type: Int, id: Long, getRead: Boolean, oldestFirst: Boolean
    ) = answer {
        var found = visibleArticles().entries.sortedBy { it.key }
        if (type == 0) found = found.filter { it.value.feedId == id }
        if (type == 2) found = found.filter { it.value.starred }
        if (!getRead) found = found.filter { it.value.unread }
        if (offset != 0L) found = found.filter { if (oldestFirst) it.key > offset else it.key < offset }
        if (!oldestFirst) found = found.reversed()
        if (batchSize >= 1) found = found.take(batchSize)
        NewsItemResponseDTO(found.map { dto(it.key, it.value) })
    }

    override suspend fun getUpdatedItems(lastModified: Long, type: Int, id: Long) = answer {
        val found = visibleArticles().filterValues { it.changedAt >= lastModified }
        NewsItemResponseDTO(found.map { dto(it.key, it.value) }.sortedByDescending { it.id })
    }

    override suspend fun markMultipleItemsRead(itemIds: List<Long>) = answer {
        itemIds.forEach { change(it, unread = false) }
    }

    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) = answer {
        itemIds.forEach { change(it, unread = true) }
    }

    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) = answer {
        itemIds.forEach { change(it, starred = true) }
    }

    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) = answer {
        itemIds.forEach { change(it, starred = false) }
    }

    private fun visibleFolder(id: Long) = visibleFolders()[id] ?: throw HttpException(404, "No such folder")
    private fun visibleFeed(id: Long) = visibleFeeds()[id] ?: throw HttpException(404, "No such feed")

    private fun dto(id: Long): NewsFeedDTO {
        val feed = feeds.getValue(id)
        val unread = articles.values.count { it.feedId == id && it.unread }
        return NewsFeedDTO(id, feed.url, feed.title, added = 0, folderId = feed.folderId, unreadCount = unread)
    }

    private fun dto(id: Long, article: Article) = NewsItemDTO(
        id = id, guid = "g$id", guidHash = "h$id", title = "Article $id", pubDate = id, feedId = article.feedId,
        unread = article.unread, starred = article.starred, lastModified = article.changedAt
    )
}
