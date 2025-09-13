package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OcsResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.SessionDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class KtorDeckSessionApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : DeckSessionApi {
    
    private val logger = Logger.withTag("KtorDeckSessionApi")
    
    companion object {
        private const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.1"
    }
    
    @OptIn(ExperimentalEncodingApi::class)
    private fun HttpRequestBuilder.ocsHeaders(session: SessionInfo) {
        val credentials = "${session.username}:${session.appPassword}"
        val encodedCredentials = Base64.encode(credentials.encodeToByteArray())
        headers {
            append(HttpHeaders.Authorization, "Basic $encodedCredentials")
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            append("OCS-APIRequest", "true")
        }
        contentType(ContentType.Application.Json)
    }
    
    override suspend fun createSession(boardId: Int): SessionDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/session/create"
        logger.d { "🌐 API Request - PUT $url" }
        logger.d { "Creating session for board: $boardId" }
        
        val requestBody = buildJsonObject {
            put("boardId", boardId)
        }
        
        val response = httpClient.put(url) {
            ocsHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to create session. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to create session with status: ${response.status}. Error: $errorBody"
            )
        }
        
        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<SessionDTO>>(responseText)
        return ocsResponse.ocs.data
    }
    
    override suspend fun syncSession(
        boardId: Int,
        token: String
    ): List<Any> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/session/sync"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Syncing session for board: $boardId" }
        
        val requestBody = buildJsonObject {
            put("boardId", boardId)
            put("token", token)
        }
        
        val response = httpClient.post(url) {
            ocsHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to sync session with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<List<Any>>>(responseText)
        return ocsResponse.ocs.data
    }
    
    override suspend fun closeSession(
        boardId: Int,
        token: String
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/session/close"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Closing session for board: $boardId" }
        
        val requestBody = buildJsonObject {
            put("boardId", boardId)
            put("token", token)
        }
        
        val response = httpClient.post(url) {
            ocsHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to close session with status: ${response.status}"
            )
        }
        
        logger.d { "✅ Session closed successfully" }
    }
}
