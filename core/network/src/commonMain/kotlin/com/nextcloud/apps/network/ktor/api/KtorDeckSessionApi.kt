package com.nextcloud.apps.network.ktor.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.model.deck.CloseSessionRequest
import com.nextcloud.apps.model.deck.CreateSessionRequest
import com.nextcloud.apps.model.deck.SessionResponse
import com.nextcloud.apps.model.deck.SyncSessionRequest
import com.nextcloud.apps.network.api.DeckSessionApi
import com.nextcloud.apps.network.api.OcsMeta
import com.nextcloud.apps.network.api.OcsResponse
import com.nextcloud.apps.network.api.OcsWrapper
import com.nextcloud.apps.network.mapper.toDTO
import com.nextcloud.apps.network.mapper.toDomain
import com.nextcloud.apps.network.model.response.OcsResponseDTO
import com.nextcloud.apps.network.model.response.SessionResponseDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class KtorDeckSessionApi(
    private val httpClient: HttpClient
) : DeckSessionApi {
    
    private val logger = Logger.withTag("KtorNextcloudDeckSessionApi")
    
    companion object Companion {
        private const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.0"
    }
    
    @OptIn(ExperimentalEncodingApi::class)
    private fun io.ktor.client.request.HttpRequestBuilder.ocsHeaders(
        username: String,
        appPassword: String
    ) {
        headers {
            append(
                HttpHeaders.Authorization, 
                "Basic " + Base64.encode("$username:$appPassword".encodeToByteArray())
            )
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            append("OCS-APIRequest", "true")
        }
    }
    
    override suspend fun createSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long
    ): OcsResponse<SessionResponse> {
        val url = "$serverUrl$OCS_API_PATH/session/create"
        logger.d { "Creating session for board: $boardId" }
        
        val request = CreateSessionRequest(boardId = boardId)
        val dto: OcsResponseDTO<SessionResponseDTO> = httpClient.put(url) {
            ocsHeaders(
                username = username,
                appPassword = appPassword
            )
            setBody(request.toDTO())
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
    
    override suspend fun syncSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        token: String
    ): OcsResponse<List<Any>> {
        val url = "$serverUrl$OCS_API_PATH/session/sync"
        logger.d { "Syncing session for board: $boardId" }
        
        val request = SyncSessionRequest(
            boardId = boardId,
            token = token
        )
        val dto: OcsResponseDTO<List<Any>> = httpClient.post(url) {
            ocsHeaders(
                username = username,
                appPassword = appPassword
            )
            setBody(request.toDTO())
        }.body()
        
        return OcsResponse(
            ocs = OcsWrapper(
                meta = OcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data
            )
        )
    }
    
    override suspend fun closeSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        token: String
    ): OcsResponse<List<Any>> {
        val url = "$serverUrl$OCS_API_PATH/session/close"
        logger.d { "Closing session for board: $boardId" }
        
        val request = CloseSessionRequest(
            boardId = boardId,
            token = token
        )
        val dto: OcsResponseDTO<List<Any>> = httpClient.post(url) {
            ocsHeaders(
                username = username,
                appPassword = appPassword
            )
            setBody(request.toDTO())
        }.body()
        
        return OcsResponse(
            ocs = OcsWrapper(
                meta = OcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data
            )
        )
    }
}
