package com.desarrollodroide.nextcloudapps.network.ktor.api.news

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.model.response.news.CreateNewsFeedRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.CreateNewsFolderRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.MarkMultipleItemsRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.MoveNewsFeedRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFolderResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsItemResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.RenameNewsFeedRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.RenameNewsFolderRequestDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal class KtorNewsApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : NewsApi {

    private val requests = NextcloudRequests(httpClient, sessionProvider, API_BASE_PATH, Logger.withTag("KtorNewsApi"))

    private companion object {
        const val API_BASE_PATH = "/index.php/apps/news/api/v1-3"
        const val ARTICLES_REQUEST_TIMEOUT_MS = 120_000L
        const val ARTICLES_SOCKET_TIMEOUT_MS = 60_000L
    }

    /**
     * With thousands of articles, a small server can take over 20 s to send the first byte, whatever the batch
     * size. With the general timeouts the articles would never arrive.
     */
    private fun HttpRequestBuilder.articlesTimeout() = timeout {
        requestTimeoutMillis = ARTICLES_REQUEST_TIMEOUT_MS
        socketTimeoutMillis = ARTICLES_SOCKET_TIMEOUT_MS
    }

    // Folder operations
    override suspend fun getFolders(): NewsFolderResponseDTO =
        requests.send("fetch folders", HttpMethod.Get, "/folders").decode(json)

    override suspend fun createFolder(name: String): NewsFolderResponseDTO =
        requests.send("create folder", HttpMethod.Post, "/folders") {
            setBody(CreateNewsFolderRequestDTO(name = name))
        }.decode(json)

    override suspend fun deleteFolder(folderId: Long) {
        requests.send("delete folder", HttpMethod.Delete, "/folders/$folderId")
    }

    override suspend fun renameFolder(folderId: Long, name: String) {
        requests.send("rename folder", HttpMethod.Put, "/folders/$folderId") {
            setBody(RenameNewsFolderRequestDTO(name = name))
        }
    }

    // Feed operations
    override suspend fun getFeeds(): NewsFeedResponseDTO =
        requests.send("fetch feeds", HttpMethod.Get, "/feeds").decode(json)

    override suspend fun createFeed(url: String, folderId: Long?): NewsFeedResponseDTO =
        requests.send("create feed", HttpMethod.Post, "/feeds") {
            setBody(CreateNewsFeedRequestDTO(url = url, folderId = folderId))
        }.decode(json)

    override suspend fun deleteFeed(feedId: Long) {
        requests.send("delete feed", HttpMethod.Delete, "/feeds/$feedId")
    }

    override suspend fun moveFeed(feedId: Long, folderId: Long?) {
        requests.send("move feed", HttpMethod.Post, "/feeds/$feedId/move") {
            setBody(MoveNewsFeedRequestDTO(folderId = folderId))
        }
    }

    override suspend fun renameFeed(feedId: Long, feedTitle: String) {
        requests.send("rename feed", HttpMethod.Post, "/feeds/$feedId/rename") {
            setBody(RenameNewsFeedRequestDTO(feedTitle = feedTitle))
        }
    }

    // Item operations
    override suspend fun getItems(
        batchSize: Int,
        offset: Long,
        type: Int,
        id: Long,
        getRead: Boolean,
        oldestFirst: Boolean
    ): NewsItemResponseDTO = withContext(Dispatchers.Default) {
        // Item payloads carry full article bodies: decode via ContentNegotiation
        // (same DI Json instance) so the body streams from the network buffer
        // instead of materializing one giant String first; Dispatchers.Default
        // keeps the decode off the main thread.
        requests.send("fetch items", HttpMethod.Get, "/items") {
            articlesTimeout()
            parameter("batchSize", batchSize)
            parameter("offset", offset)
            parameter("type", type)
            parameter("id", id)
            parameter("getRead", getRead)
            parameter("oldestFirst", oldestFirst)
        }.body()
    }

    override suspend fun getUpdatedItems(
        lastModified: Long,
        type: Int,
        id: Long
    ): NewsItemResponseDTO = withContext(Dispatchers.Default) {
        // CRITICAL: /items/updated is UNBOUNDED — after days without syncing the delta can be tens of MB, and
        // bodyAsText() would materialize it as one String (~2x in UTF-16): an out-of-memory crash, repeated on
        // every launch. ContentNegotiation decodes the same DI Json streaming from the network buffer, and
        // Dispatchers.Default keeps it off the main thread.
        requests.send("fetch updated items", HttpMethod.Get, "/items/updated") {
            articlesTimeout()
            parameter("lastModified", lastModified)
            parameter("type", type)
            parameter("id", id)
        }.body()
    }

    override suspend fun markMultipleItemsRead(itemIds: List<Long>) =
        markMultipleItems("mark multiple items read", "/items/read/multiple", itemIds)

    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) =
        markMultipleItems("mark multiple items unread", "/items/unread/multiple", itemIds)

    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) =
        markMultipleItems("star multiple items", "/items/star/multiple", itemIds)

    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) =
        markMultipleItems("unstar multiple items", "/items/unstar/multiple", itemIds)

    private suspend fun markMultipleItems(what: String, path: String, itemIds: List<Long>) {
        requests.send(what, HttpMethod.Post, path) { setBody(MarkMultipleItemsRequestDTO(itemIds = itemIds)) }
    }
}
