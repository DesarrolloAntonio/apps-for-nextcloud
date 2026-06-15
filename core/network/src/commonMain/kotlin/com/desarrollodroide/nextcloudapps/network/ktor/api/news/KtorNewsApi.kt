package com.desarrollodroide.nextcloudapps.network.ktor.api.news

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.news.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal class KtorNewsApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : NewsApi {

    private val logger = Logger.withTag("KtorNewsApi")

    companion object {
        private const val API_BASE_PATH = "/index.php/apps/news/api/v1-3"
    }

    // Folder operations
    override suspend fun getFolders(): NewsFolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folders"
        logger.d { "API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch folders: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        logger.d { "API Response - Fetched folders" }
        return json.decodeFromString(responseText)
    }

    override suspend fun createFolder(name: String): NewsFolderResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folders"
        logger.d { "API Request - POST $requestUrl" }

        val request = CreateNewsFolderRequestDTO(name = name)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateNewsFolderRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create folder: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }

    override suspend fun deleteFolder(folderId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folders/$folderId"
        logger.d { "API Request - DELETE $requestUrl" }

        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete folder: ${response.status}"
            )
        }
    }

    override suspend fun renameFolder(folderId: Long, name: String) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folders/$folderId"
        logger.d { "API Request - PUT $requestUrl" }

        val request = RenameNewsFolderRequestDTO(name = name)
        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RenameNewsFolderRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to rename folder: ${response.status}"
            )
        }
    }

    override suspend fun markFolderRead(folderId: Long, newestItemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/folders/$folderId/read"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkFeedReadRequestDTO(newestItemId = newestItemId)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkFeedReadRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark folder read: ${response.status}"
            )
        }
    }

    // Feed operations
    override suspend fun getFeeds(): NewsFeedResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/feeds"
        logger.d { "API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch feeds: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        logger.d { "API Response - Fetched feeds" }
        return json.decodeFromString(responseText)
    }

    override suspend fun createFeed(url: String, folderId: Long?): NewsFeedResponseDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/feeds"
        logger.d { "API Request - POST $requestUrl" }

        val request = CreateNewsFeedRequestDTO(url = url, folderId = folderId)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateNewsFeedRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create feed: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }

    override suspend fun deleteFeed(feedId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/feeds/$feedId"
        logger.d { "API Request - DELETE $requestUrl" }

        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete feed: ${response.status}"
            )
        }
    }

    override suspend fun moveFeed(feedId: Long, folderId: Long?) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/feeds/$feedId/move"
        logger.d { "API Request - POST $requestUrl" }

        val request = MoveNewsFeedRequestDTO(folderId = folderId)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MoveNewsFeedRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to move feed: ${response.status}"
            )
        }
    }

    override suspend fun renameFeed(feedId: Long, feedTitle: String) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/feeds/$feedId/rename"
        logger.d { "API Request - POST $requestUrl" }

        val request = RenameNewsFeedRequestDTO(feedTitle = feedTitle)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RenameNewsFeedRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to rename feed: ${response.status}"
            )
        }
    }

    override suspend fun markFeedRead(feedId: Long, newestItemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/feeds/$feedId/read"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkFeedReadRequestDTO(newestItemId = newestItemId)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkFeedReadRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark feed read: ${response.status}"
            )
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
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items"
        logger.d { "API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            parameter("batchSize", batchSize)
            parameter("offset", offset)
            parameter("type", type)
            parameter("id", id)
            parameter("getRead", getRead)
            parameter("oldestFirst", oldestFirst)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch items: ${response.status}"
            )
        }

        // Item payloads carry full article bodies: decode via ContentNegotiation
        // (same DI Json instance) so the body streams from the network buffer
        // instead of materializing one giant String first; Dispatchers.Default
        // keeps the decode off the main thread.
        logger.d { "API Response - Fetched items" }
        response.body()
    }

    override suspend fun getUpdatedItems(
        lastModified: Long,
        type: Int,
        id: Long
    ): NewsItemResponseDTO = withContext(Dispatchers.Default) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/updated"
        logger.d { "API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
            parameter("lastModified", lastModified)
            parameter("type", type)
            parameter("id", id)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch updated items: ${response.status}"
            )
        }

        // CRITICAL: /items/updated is UNBOUNDED — after days without syncing the
        // delta can be tens of MB. bodyAsText() materialized it as one String
        // (~2x in UTF-16) on the MAIN thread and OOM-crashed the app in a loop.
        // ContentNegotiation decodes the same DI Json streaming from the network
        // buffer, and Dispatchers.Default keeps it off the main thread.
        response.body()
    }

    override suspend fun markItemRead(itemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/$itemId/read"
        logger.d { "API Request - POST $requestUrl" }

        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark item read: ${response.status}"
            )
        }
    }

    override suspend fun markItemUnread(itemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/$itemId/unread"
        logger.d { "API Request - POST $requestUrl" }

        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark item unread: ${response.status}"
            )
        }
    }

    override suspend fun markMultipleItemsRead(itemIds: List<Long>) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/read/multiple"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkMultipleItemsRequestDTO(itemIds = itemIds)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkMultipleItemsRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark multiple items read: ${response.status}"
            )
        }
    }

    override suspend fun markMultipleItemsUnread(itemIds: List<Long>) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/unread/multiple"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkMultipleItemsRequestDTO(itemIds = itemIds)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkMultipleItemsRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark multiple items unread: ${response.status}"
            )
        }
    }

    override suspend fun markItemStarred(itemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/$itemId/star"
        logger.d { "API Request - POST $requestUrl" }

        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to star item: ${response.status}"
            )
        }
    }

    override suspend fun markItemUnstarred(itemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/$itemId/unstar"
        logger.d { "API Request - POST $requestUrl" }

        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to unstar item: ${response.status}"
            )
        }
    }

    override suspend fun markMultipleItemsStarred(itemIds: List<Long>) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/star/multiple"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkMultipleItemsRequestDTO(itemIds = itemIds)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkMultipleItemsRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to star multiple items: ${response.status}"
            )
        }
    }

    override suspend fun markMultipleItemsUnstarred(itemIds: List<Long>) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/unstar/multiple"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkMultipleItemsRequestDTO(itemIds = itemIds)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkMultipleItemsRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to unstar multiple items: ${response.status}"
            )
        }
    }

    override suspend fun markAllItemsRead(newestItemId: Long) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/items/read"
        logger.d { "API Request - POST $requestUrl" }

        val request = MarkAllReadRequestDTO(newestItemId = newestItemId)
        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(MarkAllReadRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to mark all items read: ${response.status}"
            )
        }
    }

    // Status operations
    override suspend fun getVersion(): NewsVersionDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/version"
        logger.d { "API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch version: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }

    override suspend fun getStatus(): NewsStatusDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/status"
        logger.d { "API Request - GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch status: ${response.status}"
            )
        }

        val responseText = response.bodyAsText()
        return json.decodeFromString(responseText)
    }
}
