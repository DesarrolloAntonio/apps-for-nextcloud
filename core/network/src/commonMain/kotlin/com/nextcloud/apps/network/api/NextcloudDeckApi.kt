package com.nextcloud.apps.network.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.network.dto.deck.*
import com.nextcloud.apps.network.mapper.*
import com.nextcloud.apps.network.model.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class NextcloudDeckApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) {
    private val logger = Logger.withTag("NextcloudDeckApi")
    
    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.0"
        private const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.0"
    }
    
    @OptIn(ExperimentalEncodingApi::class)
    private fun HttpRequestBuilder.deckHeaders(
        username: String,
        appPassword: String,
        includeOcsHeader: Boolean = false
    ) {
        headers {
            append(HttpHeaders.Authorization, 
                "Basic " + Base64.encode("$username:$appPassword".encodeToByteArray()))
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            if (includeOcsHeader) {
                append("OCS-APIRequest", "true")
            }
        }
    }
    
    // ============ BOARDS ============
    
    suspend fun getBoards(
        serverUrl: String,
        username: String,
        appPassword: String,
        details: Boolean = false,
        modifiedSince: String? = null
    ): List<Board> {
        val url = "$serverUrl$API_BASE_PATH/boards"
        logger.d { "Getting boards from: $url" }
        
        val dtoList: List<BoardDto> = httpClient.get(url) {
            deckHeaders(username, appPassword)
            if (details) {
                parameter("details", true)
            }
            modifiedSince?.let {
                headers {
                    append("If-Modified-Since", it)
                }
            }
        }.body()
        
        return dtoList.map { it.toDomain() }
    }
    
    suspend fun createBoard(
        serverUrl: String,
        username: String,
        appPassword: String,
        request: CreateBoardRequest
    ): Board {
        val url = "$serverUrl$API_BASE_PATH/boards"
        logger.d { "Creating board: ${request.title}" }
        
        val dto: BoardDto = httpClient.post(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun getBoard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long
    ): Board {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId"
        logger.d { "Getting board: $boardId" }
        
        val dto: BoardDto = httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun updateBoard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        request: UpdateBoardRequest
    ): Board {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId"
        logger.d { "Updating board: $boardId" }
        
        val dto: BoardDto = httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun deleteBoard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId"
        logger.d { "Deleting board: $boardId" }
        
        return httpClient.delete(url) {
            deckHeaders(username, appPassword)
        }
    }
    
    suspend fun cloneBoard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        request: CloneBoardRequest
    ): Board {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/clone"
        logger.d { "Cloning board: $boardId" }
        
        val dto: BoardDto = httpClient.post(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    // ============ STACKS ============
    
    suspend fun getStacks(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        modifiedSince: String? = null
    ): List<Stack> {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks"
        logger.d { "Getting stacks for board: $boardId" }
        
        val dtoList: List<StackDto> = httpClient.get(url) {
            deckHeaders(username, appPassword)
            modifiedSince?.let {
                headers {
                    append("If-Modified-Since", it)
                }
            }
        }.body()
        
        return dtoList.map { it.toDomain() }
    }
    
    suspend fun getArchivedStacks(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long
    ): List<Stack> {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/archived"
        logger.d { "Getting archived stacks for board: $boardId" }
        
        val dtoList: List<StackDto> = httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dtoList.map { it.toDomain() }
    }
    
    suspend fun getStack(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long
    ): Stack {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "Getting stack: $stackId" }
        
        val dto: StackDto = httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun createStack(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        request: CreateStackRequest
    ): Stack {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks"
        logger.d { "Creating stack: ${request.title}" }
        
        val dto: StackDto = httpClient.post(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun updateStack(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        request: UpdateStackRequest
    ): Stack {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "Updating stack: $stackId" }
        
        val dto: StackDto = httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun deleteStack(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId"
        logger.d { "Deleting stack: $stackId" }
        
        return httpClient.delete(url) {
            deckHeaders(username, appPassword)
        }
    }
    
    // ============ CARDS ============
    
    suspend fun getCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long
    ): Card {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "Getting card: $cardId" }
        
        val dto: CardDto = httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun createCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        request: CreateCardRequest
    ): Card {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards"
        logger.d { "Creating card: ${request.title}" }
        
        val dto: CardDto = httpClient.post(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun updateCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        request: UpdateCardRequest
    ): Card {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "Updating card: $cardId" }
        
        val dto: CardDto = httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun deleteCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId"
        logger.d { "Deleting card: $cardId" }
        
        return httpClient.delete(url) {
            deckHeaders(username, appPassword)
        }
    }
    
    suspend fun archiveCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/archive"
        logger.d { "Archiving card: $cardId" }
        
        return httpClient.put(url) {
            deckHeaders(username, appPassword)
        }
    }
    
    suspend fun unarchiveCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/unarchive"
        logger.d { "Unarchiving card: $cardId" }
        
        return httpClient.put(url) {
            deckHeaders(username, appPassword)
        }
    }
    
    suspend fun reorderCard(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        request: ReorderCardRequest
    ): Card {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/reorder"
        logger.d { "Reordering card: $cardId to position ${request.order}" }
        
        val dto: CardDto = httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun assignLabel(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        labelId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/assignLabel"
        logger.d { "Assigning label $labelId to card $cardId" }
        
        return httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(AssignLabelRequestDto(labelId))
        }
    }
    
    suspend fun removeLabel(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        labelId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/removeLabel"
        logger.d { "Removing label $labelId from card $cardId" }
        
        return httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(AssignLabelRequestDto(labelId))
        }
    }
    
    suspend fun assignUser(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        userId: String
    ): AssignedUser {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/assignUser"
        logger.d { "Assigning user $userId to card $cardId" }
        
        val dto: AssignedUserDto = httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(AssignUserRequestDto(userId))
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun unassignUser(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        stackId: Long,
        cardId: Long,
        userId: String
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/stacks/$stackId/cards/$cardId/unassignUser"
        logger.d { "Unassigning user $userId from card $cardId" }
        
        return httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(AssignUserRequestDto(userId))
        }
    }
    
    // ============ LABELS ============
    
    suspend fun getLabel(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        labelId: Long
    ): Label {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "Getting label: $labelId" }
        
        val dto: LabelDto = httpClient.get(url) {
            deckHeaders(username, appPassword)
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun createLabel(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        request: CreateLabelRequest
    ): Label {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/labels"
        logger.d { "Creating label: ${request.title}" }
        
        val dto: LabelDto = httpClient.post(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun updateLabel(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        labelId: Long,
        request: UpdateLabelRequest
    ): Label {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "Updating label: $labelId" }
        
        val dto: LabelDto = httpClient.put(url) {
            deckHeaders(username, appPassword)
            setBody(request.toDto())
        }.body()
        
        return dto.toDomain()
    }
    
    suspend fun deleteLabel(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        labelId: Long
    ): HttpResponse {
        val url = "$serverUrl$API_BASE_PATH/boards/$boardId/labels/$labelId"
        logger.d { "Deleting label: $labelId" }
        
        return httpClient.delete(url) {
            deckHeaders(username, appPassword)
        }
    }
}
