package com.nextcloud.apps.network.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.network.model.*
import com.nextcloud.apps.network.dto.deck.*
import com.nextcloud.apps.network.mapper.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class NextcloudDeckCommentsApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) {
    private val logger = Logger.withTag("NextcloudDeckCommentsApi")
    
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
    
    suspend fun getComments(
        serverUrl: String,
        username: String,
        appPassword: String,
        cardId: Long,
        limit: Int = 20,
        offset: Int = 0
    ): OcsResponse<List<Comment>> {
        val url = "$serverUrl$OCS_API_PATH/cards/$cardId/comments"
        logger.d { "Getting comments for card: $cardId" }
        
        val dto: OcsResponseDto<List<CommentDto>> = httpClient.get(url) {
            ocsHeaders(username, appPassword)
            parameter("limit", limit)
            parameter("offset", offset)
        }.body()
        
        return OcsResponse(
            ocs = OcsWrapper(
                meta = OcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data.map { it.toDomain() }
            )
        )
    }
    
    suspend fun createComment(
        serverUrl: String,
        username: String,
        appPassword: String,
        cardId: Long,
        request: CreateCommentRequest
    ): OcsResponse<Comment> {
        val url = "$serverUrl$OCS_API_PATH/cards/$cardId/comments"
        logger.d { "Creating comment for card: $cardId" }
        
        val dto: OcsResponseDto<CommentDto> = httpClient.post(url) {
            ocsHeaders(username, appPassword)
            setBody(request.toDto())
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
    
    suspend fun updateComment(
        serverUrl: String,
        username: String,
        appPassword: String,
        cardId: Long,
        commentId: Long,
        request: UpdateCommentRequest
    ): OcsResponse<Comment> {
        val url = "$serverUrl$OCS_API_PATH/cards/$cardId/comments/$commentId"
        logger.d { "Updating comment: $commentId" }
        
        val dto: OcsResponseDto<CommentDto> = httpClient.put(url) {
            ocsHeaders(username, appPassword)
            setBody(request.toDto())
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
    
    suspend fun deleteComment(
        serverUrl: String,
        username: String,
        appPassword: String,
        cardId: Long,
        commentId: Long
    ): OcsResponse<List<Comment>> {
        val url = "$serverUrl$OCS_API_PATH/cards/$cardId/comments/$commentId"
        logger.d { "Deleting comment: $commentId" }
        
        val dto: OcsResponseDto<List<CommentDto>> = httpClient.delete(url) {
            ocsHeaders(username, appPassword)
        }.body()
        
        return OcsResponse(
            ocs = OcsWrapper(
                meta = OcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data.map { it.toDomain() }
            )
        )
    }
}
