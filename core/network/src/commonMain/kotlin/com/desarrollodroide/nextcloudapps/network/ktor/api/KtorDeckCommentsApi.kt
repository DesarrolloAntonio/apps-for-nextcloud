package com.desarrollodroide.nextcloudapps.network.ktor.api

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.model.response.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.OcsResponseDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class KtorDeckCommentsApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : DeckCommentsApi {

    private val logger = Logger.withTag("KtorDeckCommentsApi")

    companion object {
        private const val OCS_API_PATH = "/ocs/v2.php/apps/deck/api/v1.0"
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun HttpRequestBuilder.ocsHeaders(session: SessionInfo) {
        val credentials = "${session.username}:${session.appPassword}"
        val encodedCredentials = Base64.encode(credentials.encodeToByteArray())
        // TODO import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders, comprobar si es mejor usar nextcloudHeaders
        headers {
            append(HttpHeaders.Authorization, "Basic $encodedCredentials")
            append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            append("OCS-APIRequest", "true")
        }
        contentType(ContentType.Application.Json)
    }

    override suspend fun getComments(
        cardId: Long,
        limit: Int,
        offset: Int
    ): List<CommentDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/cards/$cardId/comments"
        logger.d { "🌐 API Request - GET $url" }

        val response = httpClient.get(url) {
            ocsHeaders(session)
            parameter("limit", limit)
            parameter("offset", offset)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch comments with status: ${response.status}"
            )
        }

        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<List<CommentDTO>>>(responseText)
        logger.d { "📦 API Response - Fetched ${ocsResponse.ocs.data.size} comments" }

        return ocsResponse.ocs.data
    }

    override suspend fun createComment(
        cardId: Long,
        message: String,
        parentId: Long?
    ): CommentDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/cards/$cardId/comments"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Creating comment for card: $cardId" }

        val requestBody = buildJsonObject {
            put("message", message)
            parentId?.let { put("parentId", it) }
        }

        val response = httpClient.post(url) {
            ocsHeaders(session)
            setBody(requestBody.toString())
        }

        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to create comment. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to create comment with status: ${response.status}. Error: $errorBody"
            )
        }

        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<CommentDTO>>(responseText)
        return ocsResponse.ocs.data
    }

    override suspend fun updateComment(
        cardId: Long,
        commentId: Long,
        message: String
    ): CommentDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/cards/$cardId/comments/$commentId"
        logger.d { "🌐 API Request - PUT $url" }

        val requestBody = buildJsonObject {
            put("message", message)
        }

        val response = httpClient.put(url) {
            ocsHeaders(session)
            setBody(requestBody.toString())
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to update comment with status: ${response.status}"
            )
        }

        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<CommentDTO>>(responseText)
        return ocsResponse.ocs.data
    }

    override suspend fun deleteComment(
        cardId: Long,
        commentId: Long
    ) {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/cards/$cardId/comments/$commentId"
        logger.d { "🌐 API Request - DELETE $url" }

        val response = httpClient.delete(url) {
            ocsHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to delete comment with status: ${response.status}"
            )
        }

        logger.d { "✅ Comment $commentId deleted successfully" }
    }
}