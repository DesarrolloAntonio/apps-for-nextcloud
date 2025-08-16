package com.nextcloud.apps.network.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.network.model.*
import com.nextcloud.apps.network.dto.deck.*
import com.nextcloud.apps.network.mapper.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class NextcloudDeckSessionApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) {
    private val logger = Logger.withTag("NextcloudDeckSessionApi")
    
    companion object {
        private const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.0"
    }
    
    @OptIn(ExperimentalEncodingApi::class)
    private fun HttpRequestBuilder.ocsHeaders(
        username: String,
        appPassword: String
    ) {
        headers {
            append(HttpHeaders.Authorization, 
                "Basic " + Base64.encode("$username:$appPassword".encodeToByteArray()))
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            append("OCS-APIRequest", "true")
        }
    }
    
    suspend fun createSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long
    ): OcsResponse<SessionResponse> {
        val url = "$serverUrl$OCS_API_PATH/session/create"
        logger.d { "Creating session for board: $boardId" }
        
        val dto: OcsResponseDto<SessionResponseDto> = httpClient.put(url) {
            ocsHeaders(username, appPassword)
            setBody(CreateSessionRequest(boardId).toDto())
        }.body()
        
        return OcsResponse(
            ocs = OcsWrapper(
                meta = OcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data.toDomain()
            )
        )
    }
    
    suspend fun syncSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        token: String
    ): OcsResponse<List<Any>> {
        val url = "$serverUrl$OCS_API_PATH/session/sync"
        logger.d { "Syncing session for board: $boardId" }
        
        return httpClient.post(url) {
            ocsHeaders(username, appPassword)
            setBody(SyncSessionRequest(boardId, token).toDto())
        }.body()
    }
    
    suspend fun closeSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        token: String
    ): OcsResponse<List<Any>> {
        val url = "$serverUrl$OCS_API_PATH/session/close"
        logger.d { "Closing session for board: $boardId" }
        
        return httpClient.post(url) {
            ocsHeaders(username, appPassword)
            setBody(CloseSessionRequest(boardId, token).toDto())
        }.body()
    }
}
