package com.desarrollodroide.nextcloudapps.network.ktor.api

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.DeckApi
import com.desarrollodroide.nextcloudapps.network.cache.HttpCache
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.StackDTO
import com.desarrollodroide.nextcloudapps.network.model.response.ReorderCardResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.toCardDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class KtorDeckApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : DeckApi {
    
    private val logger = Logger.withTag("KtorDeckApi")
    private val cache = HttpCache()
    
    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
    }
    
    override suspend fun getBoards(
        details: Boolean,
        modifiedSince: String?,
        ifNoneMatch: String?
    ): List<BoardDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards"
        val cacheKey = "boards_${session.username}_$details"

        logger.d { "🌐 API Request - GET $url" }

        // Get cached ETag if not provided
        val etagToUse = ifNoneMatch ?: cache.getETag(cacheKey)

        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            headers {
                append("OCS-APIRequest", "true")
                modifiedSince?.let {
                    append("If-Modified-Since", it)
                }
                etagToUse?.let {
                    logger.d { "📤 Sending If-None-Match: $it" }
                    append("If-None-Match", it)
                }
            }
            if (details) {
                parameter("details", true)
            }
        }

        logger.d { "📥 Response Status: ${response.status}" }

        // Check for 304 Not Modified
        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 API Response - Not Modified (304)" }
            throw NotModifiedException("Boards have not been modified")
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch boards with status: ${response.status}"
            )
        }

        // Get ETag from response headers for next request
        response.headers["ETag"]?.let { etag ->
            cache.putETag(cacheKey, etag)
            logger.d { "💾 Saved ETag from headers: $etag" }
        }

        val responseText = response.body<String>()
        val boards = json.decodeFromString<List<BoardDTO>>(responseText)
        logger.d { "📦 API Response - Fetched ${boards.size} boards" }

        return boards
    }
    
    override suspend fun createBoard(
        title: String,
        color: String
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating board: $title" }
        
        val requestBody = buildJsonObject {
            put("title", title)
            put("color", color)
        }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to create board. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to create board with status: ${response.status}. Error: $errorBody"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<BoardDTO>(responseText)
    }
    
    override suspend fun getBoard(
        boardId: Long,
        ifNoneMatch: String?
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            ifNoneMatch?.let {
                headers {
                    append("If-None-Match", it)
                }
            }
        }
        
        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 API Response - Not Modified (304)" }
            throw HttpException(304, "Not Modified")
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch board with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<BoardDTO>(responseText)
    }
    
    override suspend fun updateBoard(
        boardId: Long,
        title: String?,
        color: String?,
        archived: Boolean?
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = buildJsonObject {
            title?.let { put("title", it) }
            color?.let { put("color", it) }
            archived?.let { put("archived", it) }
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update board with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<BoardDTO>(responseText)
    }
    
    
    override suspend fun deleteBoard(boardId: Long) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId"
        logger.d { "🌐 API Request - DELETE $url" }
        
        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete board with status: ${response.status}"
            )
        }
    }
    
    override suspend fun undoDeleteBoard(boardId: Long): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/undo_delete"
        logger.d { "🌐 API Request - POST $url" }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to restore board with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<BoardDTO>(responseText)
    }
    
    override suspend fun addAcl(
        boardId: Long,
        type: Int,
        participant: String,
        permissionEdit: Boolean,
        permissionShare: Boolean,
        permissionManage: Boolean
    ): List<AclRuleDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/acl"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Adding ACL rule for participant: $participant" }
        
        val requestBody = buildJsonObject {
            put("type", type)
            put("participant", participant)
            put("permissionEdit", permissionEdit)
            put("permissionShare", permissionShare)
            put("permissionManage", permissionManage)
        }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to add ACL rule with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<List<AclRuleDTO>>(responseText)
    }
    
    override suspend fun updateAcl(
        boardId: Long,
        aclId: Long,
        permissionEdit: Boolean?,
        permissionShare: Boolean?,
        permissionManage: Boolean?
    ): AclRuleDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/acl/$aclId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = buildJsonObject {
            permissionEdit?.let { put("permissionEdit", it) }
            permissionShare?.let { put("permissionShare", it) }
            permissionManage?.let { put("permissionManage", it) }
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update ACL rule with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<AclRuleDTO>(responseText)
    }
    
    override suspend fun deleteAcl(boardId: Long, aclId: Long) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/acl/$aclId"
        logger.d { "🌐 API Request - DELETE $url" }
        
        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete ACL rule with status: ${response.status}"
            )
        }
    }
    
    override suspend fun getStacks(
        boardId: Long,
        modifiedSince: String?,
        ifNoneMatch: String?
    ): List<StackDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            modifiedSince?.let {
                headers {
                    append("If-Modified-Since", it)
                }
            }
            ifNoneMatch?.let {
                headers {
                    append("If-None-Match", it)
                }
            }
        }
        
        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 API Response - Not Modified (304)" }
            return emptyList()
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch stacks with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        val stacks = json.decodeFromString<List<StackDTO>>(responseText)
        logger.d { "📦 API Response - Fetched ${stacks.size} stacks" }
        
        return stacks
    }
    
    override suspend fun getArchivedStacks(boardId: Long): List<StackDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/archived"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch archived stacks with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<List<StackDTO>>(responseText)
    }
    
    override suspend fun getStack(
        boardId: Long,
        stackId: Long,
        ifNoneMatch: String?
    ): StackDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            ifNoneMatch?.let {
                headers {
                    append("If-None-Match", it)
                }
            }
        }
        
        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 API Response - Not Modified (304)" }
            throw HttpException(304, "Not Modified")
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch stack with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<StackDTO>(responseText)
    }
    
    override suspend fun createStack(
        boardId: Long,
        title: String,
        order: Int?
    ): StackDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating stack: $title" }
        
        val requestBody = buildJsonObject {
            put("title", title)
            put("order", order ?: 999)
        }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create stack with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<StackDTO>(responseText)
    }
    
    override suspend fun updateStack(
        boardId: Long,
        stackId: Long,
        title: String?,
        order: Int?
    ): StackDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = buildJsonObject {
            title?.let { put("title", it) }
            order?.let { put("order", it) }
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update stack with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<StackDTO>(responseText)
    }
    
    override suspend fun deleteStack(boardId: Long, stackId: Long) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "🌐 API Request - DELETE $url" }
        
        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete stack with status: ${response.status}"
            )
        }
    }
    
    override suspend fun getCard(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        ifNoneMatch: String?
    ): CardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            ifNoneMatch?.let {
                headers {
                    append("If-None-Match", it)
                }
            }
        }
        
        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 API Response - Not Modified (304)" }
            throw HttpException(304, "Not Modified")
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch card with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<CardDTO>(responseText)
    }
    
    override suspend fun createCard(
        boardId: Long,
        stackId: Long,
        title: String,
        type: String,
        description: String?,
        order: Int?,
        duedate: String?
    ): CardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating card: $title" }
        
        val requestBody = buildJsonObject {
            put("title", title)
            put("type", type)
            description?.let { put("description", it) }
            put("order", order ?: 999)
            duedate?.let { put("duedate", it) }
        }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create card with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<CardDTO>(responseText)
    }
    
    override suspend fun updateCard(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        title: String?,
        description: String?,
        type: String?,
        order: Int?,
        duedate: String?,
        archived: Boolean?
    ): CardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = buildJsonObject {
            title?.let { put("title", it) }
            description?.let { put("description", it) }
            type?.let { put("type", it) }
            order?.let { put("order", it) }
            duedate?.let { put("duedate", it) }
            archived?.let { put("archived", it) }
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update card with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<CardDTO>(responseText)
    }
    
    override suspend fun deleteCard(
        boardId: Long,
        stackId: Long,
        cardId: Long
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "🌐 API Request - DELETE $url" }
        
        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete card with status: ${response.status}"
            )
        }
    }
    
    override suspend fun reorderCard(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        order: Int,
        newStackId: Long?
    ): CardDTO {
        val session = sessionProvider()
        
        // Use the web endpoint that actually works
        val url = "${session.baseUrl}/apps/deck/cards/$cardId/reorder"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Reordering card $cardId to position $order in stack ${newStackId ?: stackId}" }
        
        val requestBody = buildJsonObject {
            put("order", order)
            put("stackId", newStackId ?: stackId)
        }
        
        logger.d { "📤 Request body: $requestBody" }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        val responseText = response.body<String>()
        logger.d { "📦 API Response (${response.status}): $responseText" }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to reorder card with status: ${response.status}. Response: $responseText"
            )
        }
        
        // The API returns an array of affected cards
        val cards = json.decodeFromString<List<ReorderCardResponseDTO>>(responseText)
        
        // Find the card we just moved and convert to CardDTO
        val reorderedCard = cards.find { it.id == cardId } 
            ?: cards.firstOrNull() 
            ?: throw IllegalStateException("No card found in reorder response")
            
        return reorderedCard.toCardDTO()
    }
    
    override suspend fun assignUser(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        userId: String
    ): AssignedUserDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/assignUser"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Assigning user $userId to card $cardId" }
        
        val requestBody = buildJsonObject {
            put("userId", userId)
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to assign user with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<AssignedUserDTO>(responseText)
    }
    
    override suspend fun unassignUser(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        userId: String
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/unassignUser"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Unassigning user $userId from card $cardId" }
        
        val requestBody = buildJsonObject {
            put("userId", userId)
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to unassign user with status: ${response.status}"
            )
        }
    }
    
    override suspend fun assignLabel(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        labelId: Long
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/assignLabel"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Assigning label $labelId to card $cardId" }
        
        val requestBody = buildJsonObject {
            put("labelId", labelId)
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to assign label with status: ${response.status}"
            )
        }
    }
    
    override suspend fun removeLabel(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        labelId: Long
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/removeLabel"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Removing label $labelId from card $cardId" }
        
        val requestBody = buildJsonObject {
            put("labelId", labelId)
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to remove label with status: ${response.status}"
            )
        }
    }
    
    override suspend fun getLabel(boardId: Long, labelId: Long): LabelDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch label with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<LabelDTO>(responseText)
    }
    
    override suspend fun createLabel(
        boardId: Long,
        title: String,
        color: String
    ): LabelDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating label: $title" }
        
        val requestBody = buildJsonObject {
            put("title", title)
            put("color", color)
        }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to create label with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<LabelDTO>(responseText)
    }
    
    override suspend fun updateLabel(
        boardId: Long,
        labelId: Long,
        title: String?,
        color: String?
    ): LabelDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = buildJsonObject {
            title?.let { put("title", it) }
            color?.let { put("color", it) }
        }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update label with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<LabelDTO>(responseText)
    }
    
    override suspend fun deleteLabel(boardId: Long, labelId: Long) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "🌐 API Request - DELETE $url" }
        
        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete label with status: ${response.status}"
            )
        }
    }
    
    override suspend fun cloneBoard(
        boardId: Long,
        withCards: Boolean,
        withAssignments: Boolean,
        withLabels: Boolean,
        withDueDate: Boolean,
        moveCardsToLeftStack: Boolean,
        restoreArchivedCards: Boolean
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}/apps/deck/boards/$boardId/clone"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Cloning board $boardId with options:" }
        logger.d { "  - withCards: $withCards" }
        logger.d { "  - withAssignments: $withAssignments" }
        logger.d { "  - withLabels: $withLabels" }
        logger.d { "  - withDueDate: $withDueDate" }
        logger.d { "  - moveCardsToLeftStack: $moveCardsToLeftStack" }
        logger.d { "  - restoreArchivedCards: $restoreArchivedCards" }
        
        val requestBody = buildJsonObject {
            put("withCards", withCards)
            put("withAssignments", withAssignments)
            put("withLabels", withLabels)
            put("withDueDate", withDueDate)
            put("moveCardsToLeftStack", moveCardsToLeftStack)
            put("restoreArchivedCards", restoreArchivedCards)
        }
        
        logger.d { "📤 Request body: $requestBody" }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to clone board. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to clone board with status: ${response.status}. Error: $errorBody"
            )
        }
        
        val responseText = response.body<String>()
        logger.d { "📦 API Response: $responseText" }
        
        val clonedBoard = json.decodeFromString<BoardDTO>(responseText)
        logger.d { "✅ Board cloned successfully: ${clonedBoard.title} (ID: ${clonedBoard.id})" }
        
        return clonedBoard
    }
    
    override fun clearBoardsCache() {
        val session = sessionProvider()
        val cacheKey = "boards_${session.username}_true"
        val cacheKeyNoDetails = "boards_${session.username}_false"
        cache.clearKey(cacheKey)
        cache.clearKey(cacheKeyNoDetails)
        logger.d { "🧹 Cleared boards cache for user: ${session.username}" }
    }
}
