package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.TransferBoardOwnerRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AddAclRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignUserRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CloneBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CloneCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateStackRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ReorderCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateAclRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateBoardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCardRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.toRequestJson
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateLabelRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateStackRequestDTO
import kotlinx.serialization.json.Json

internal class KtorDeckApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : DeckApi {
    
    private val logger = Logger.withTag("KtorDeckApi")
    
    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
        private const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.1"
    }

    private fun HttpRequestBuilder.ocsHeaders(session: SessionInfo) {
        headers {
            append(HttpHeaders.Authorization, session.authHeader)
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            append("OCS-APIRequest", "true")
        }
        contentType(ContentType.Application.Json)
    }
    
    override suspend fun getBoards(
        details: Boolean,
        modifiedSince: String?,
        ifNoneMatch: String?
    ): BoardsResponse {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards"

        logger.d { "🌐 API Request - GET $url (details=$details)" }

        val etagToUse = ifNoneMatch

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

        val responseText = response.body<String>()
        val boards = json.decodeFromString<List<BoardDTO>>(responseText)
        logger.d { "📦 API Response - Fetched ${boards.size} boards" }

        val etag = response.headers["ETag"]?.trim()
        if (etag != null) {
            logger.d { "💾 Received ETag from headers: $etag" }
        }

        return BoardsResponse(
            boards = boards,
            etag = etag
        )
    }
    
    override suspend fun createBoard(
        title: String,
        color: String
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating board: $title" }
        
        val requestBody = CreateBoardRequestDTO(
            title = title,
            color = color
        )
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
        boardId: Int,
        ifNoneMatch: String?
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId"
        logger.d { "🌐 API Request - GET $url" }

        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            ifNoneMatch?.let { etag ->
                val normalizedEtag = normalizeEtag(etag)
                headers {
                    logger.d { "📤 Sending If-None-Match for board $boardId: $normalizedEtag" }
                    append("If-None-Match", normalizedEtag)
                }
            }
        }

        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 Board $boardId not modified (304)" }
            throw NotModifiedException("Board $boardId not modified")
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

    private fun normalizeEtag(etag: String): String {
        val trimmed = etag.trim()
        if (trimmed.isEmpty()) return trimmed

        val isWeak = trimmed.startsWith("W/", ignoreCase = true)
        val value = if (isWeak) trimmed.substring(2) else trimmed
        val cleaned = value.trim().trim('"')
        val quoted = "\"$cleaned\""
        return if (isWeak) "W/$quoted" else quoted
    }
    
    override suspend fun updateBoard(
        boardId: Int,
        title: String?,
        color: String?,
        archived: Boolean?
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = UpdateBoardRequestDTO(
            title = title,
            color = color,
            archived = archived
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
    
    
    override suspend fun deleteBoard(boardId: Int) {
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
    
    override suspend fun undoDeleteBoard(boardId: Int): BoardDTO {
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
        boardId: Int,
        type: Int,
        participant: String,
        permissionEdit: Boolean,
        permissionShare: Boolean,
        permissionManage: Boolean
    ): AclRuleDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/acl"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Adding ACL rule for participant: $participant" }

        val requestBody = AddAclRequestDTO(
            type = type,
            participant = participant,
            permissionEdit = permissionEdit,
            permissionShare = permissionShare,
            permissionManage = permissionManage
        )

        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to add ACL rule with status: ${response.status}"
            )
        }

        val responseText = response.body<String>()
        return json.decodeFromString<AclRuleDTO>(responseText)
    }
    
    override suspend fun updateAcl(
        boardId: Int,
        aclId: Int,
        permissionEdit: Boolean?,
        permissionShare: Boolean?,
        permissionManage: Boolean?
    ): AclRuleDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/acl/$aclId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = UpdateAclRequestDTO(
            permissionEdit = permissionEdit,
            permissionShare = permissionShare,
            permissionManage = permissionManage
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
    
    override suspend fun deleteAcl(boardId: Int, aclId: Int) {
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
        boardId: Int,
        modifiedSince: String?,
        ifNoneMatch: String?
    ): StacksResponse {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
            ifNoneMatch?.let { etag ->
                val normalizedEtag = normalizeEtag(etag)
                headers {
                    logger.d { "📤 Sending If-None-Match for stacks of board $boardId: $normalizedEtag" }
                    append("If-None-Match", normalizedEtag)
                }
            }
        }
        
        if (response.status == HttpStatusCode.NotModified) {
            logger.d { "📦 Stacks for board $boardId not modified (304)" }
            throw NotModifiedException("Stacks for board $boardId not modified")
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
        
        val etag = response.headers["ETag"]?.trim()
        if (etag != null) {
            logger.d { "💾 Received stacks ETag for board $boardId: $etag" }
        }

        return StacksResponse(
            stacks = stacks,
            etag = etag
        )
    }
    
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> {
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
        boardId: Int,
        stackId: Int,
        ifNoneMatch: String?
    ): StackDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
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
        boardId: Int,
        title: String,
        order: Int?
    ): StackDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating stack: $title" }
        
        val requestBody = CreateStackRequestDTO(
            title = title,
            order = order ?: 999
        )
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
        boardId: Int,
        stackId: Int,
        title: String?,
        order: Int?
    ): StackDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = UpdateStackRequestDTO(
            title = title,
            order = order
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
    
    override suspend fun deleteStack(boardId: Int, stackId: Int) {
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
        boardId: Int,
        stackId: Int,
        cardId: Int,
        ifNoneMatch: String?
    ): CardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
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
        boardId: Int,
        stackId: Int,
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
        
        val requestBody = CreateCardRequestDTO(
            title = title,
            type = type,
            order = order ?: 999,
            description = description,
            duedate = duedate
        )
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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

    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/cards/$cardId/clone"
        logger.d { "🌐 API Request - POST $url (targetStackId=$targetStackId)" }

        val response = httpClient.post(url) {
            ocsHeaders(session)
            setBody(CloneCardRequestDTO(targetStackId = targetStackId))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to clone card $cardId with status: ${response.status}"
            )
        }

        // The clone endpoint returns a BARE CardDTO (not OCS-wrapped) — the web client
        // reads response.data directly, not response.data.ocs.data.
        val responseText = response.body<String>()
        return json.decodeFromString<CardDTO>(responseText)
    }

    override suspend fun updateCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        title: String?,
        description: String?,
        type: String?,
        owner: String?,
        order: Int?,
        duedate: String?,
        archived: Boolean?,
        done: String?,
        color: String?,
        startdate: String?
    ): CardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = UpdateCardRequestDTO(
            title = title,
            description = description,
            type = type,
            owner = owner,
            order = order,
            duedate = duedate,
            archived = archived,
            done = done,
            color = color,
            startdate = startdate
        )
        
        logger.d { "📤 Request body: $requestBody" }

        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            // Con `color` explícito aunque sea null: ver `toRequestJson` (autopass 2026-10-07).
            setBody(requestBody.toRequestJson(json))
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
        boardId: Int,
        stackId: Int,
        cardId: Int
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
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int?
    ): List<CardDTO> {
        val session = sessionProvider()
        val targetStackId = newStackId ?: stackId
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$targetStackId/cards/$cardId/reorder"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Reordering card $cardId to position $order in stack $targetStackId" }
        
        val requestBody = ReorderCardRequestDTO(
            order = order,
            stackId = targetStackId
        )
        
        logger.d { "📤 Request body: $requestBody" }
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
        }
        
        val responseText = response.body<String>()
        logger.d { "📦 API Response (${response.status}): $responseText" }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to reorder card with status: ${response.status}. Response: $responseText"
            )
        }
        
        // Decode straight into CardDTO. The reorder endpoint returns `owner` as a plain string
        // instead of an object, which `OwnerDTOSerializer` already handles transparently — so a
        // separate response DTO is unnecessary, and keeping one only invited field drift: the
        // duplicate silently dropped `color` (and would have dropped `startDate` next), nulling
        // it for every card in the response when the repository wrote them back to Room.
        return json.decodeFromString<List<CardDTO>>(responseText)
    }
    
    override suspend fun assignUser(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): AssignedUserDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/assignUser"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Assigning user $userId to card $cardId" }
        
        val requestBody = AssignUserRequestDTO(
            userId = userId
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/unassignUser"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Unassigning user $userId from card $cardId" }
        
        val requestBody = AssignUserRequestDTO(
            userId = userId
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to unassign user with status: ${response.status}"
            )
        }
    }
    
    override suspend fun assignLabel(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/assignLabel"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Assigning label $labelId to card $cardId" }
        
        val requestBody = AssignLabelRequestDTO(
            labelId = labelId
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to assign label with status: ${response.status}"
            )
        }
    }
    
    override suspend fun removeLabel(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/removeLabel"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Removing label $labelId from card $cardId" }
        
        val requestBody = AssignLabelRequestDTO(
            labelId = labelId
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to remove label with status: ${response.status}"
            )
        }
    }
    
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO {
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
        boardId: Int,
        title: String,
        color: String
    ): LabelDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating label: $title" }
        
        val requestBody = CreateLabelRequestDTO(
            title = title,
            color = color
        )

        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
        boardId: Int,
        labelId: Int,
        title: String?,
        color: String?
    ): LabelDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "🌐 API Request - PUT $url" }
        
        val requestBody = UpdateLabelRequestDTO(
            title = title,
            color = color
        )
        
        val response = httpClient.put(url) {
            nextcloudHeaders(session)
            setBody(requestBody)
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
    
    override suspend fun deleteLabel(boardId: Int, labelId: Int) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "🌐 API Request - DELETE $url (boardId=$boardId, labelId=$labelId)" }

        val response = httpClient.delete(url) {
            nextcloudHeaders(session)
        }

        logger.d { "🌐 API Response - DELETE label status: ${response.status}" }

        if (!response.status.isSuccess()) {
            val errorBody = try { response.body<String>() } catch (e: Exception) { "No body" }
            logger.e { "🌐 DELETE label failed: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to delete label with status: ${response.status}"
            )
        }
    }
    
    override suspend fun cloneBoard(
        boardId: Int,
        withCards: Boolean,
        withAssignments: Boolean,
        withLabels: Boolean,
        withDueDate: Boolean,
        moveCardsToLeftStack: Boolean,
        restoreArchivedCards: Boolean
    ): BoardDTO {
        val session = sessionProvider()
        // Clone endpoint is NOT under /api/v1.x - it's directly under /apps/deck/boards
        val url = "${session.baseUrl}/index.php/apps/deck/boards/$boardId/clone"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Cloning board $boardId with options:" }
        logger.d { "  - withCards: $withCards" }
        logger.d { "  - withAssignments: $withAssignments" }
        logger.d { "  - withLabels: $withLabels" }
        logger.d { "  - withDueDate: $withDueDate" }
        logger.d { "  - moveCardsToLeftStack: $moveCardsToLeftStack" }
        logger.d { "  - restoreArchivedCards: $restoreArchivedCards" }
        
        val requestBody = CloneBoardRequestDTO(
            withCards = withCards,
            withAssignments = withAssignments,
            withLabels = withLabels,
            withDueDate = withDueDate,
            moveCardsToLeftStack = moveCardsToLeftStack,
            restoreArchivedCards = restoreArchivedCards
        )
        
        logger.d { "📤 Request body: $requestBody" }

        val response = httpClient.post(url) {
            // Clone endpoint requires OCS header to bypass CSRF check
            nextcloudHeaders(session, includeOcsHeader = true)
            setBody(requestBody)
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

    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) {
        val session = sessionProvider()
        // Ruta web, igual que el clonado: no está bajo /api/v1.x.
        val url = "${session.baseUrl}/index.php/apps/deck/boards/$boardId/transferOwner"
        logger.d { "🌐 API Request - PUT $url (newOwner=$newOwner)" }

        val response = httpClient.put(url) {
            // Como el clonado: la cabecera OCS es la que salta el CSRF de la ruta web.
            nextcloudHeaders(session, includeOcsHeader = true)
            setBody(TransferBoardOwnerRequestDTO(newOwner = newOwner))
        }

        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to transfer board owner. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                // El 401 aquí no es «tu sesión ha caducado», es «no eres el propietario».
                if (response.status.value == 401) {
                    "Only the board owner can transfer ownership"
                } else {
                    "Failed to transfer board ownership with status: ${response.status}. Error: $errorBody"
                }
            )
        }

        logger.d { "✅ Board $boardId transferred to $newOwner" }
    }

}
