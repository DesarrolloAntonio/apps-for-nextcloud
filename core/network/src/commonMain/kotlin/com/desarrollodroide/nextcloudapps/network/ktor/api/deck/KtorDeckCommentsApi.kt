package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.decode
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CreateCommentRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OcsResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCommentRequestDTO
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.Json

internal class KtorDeckCommentsApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : DeckCommentsApi {

    private val requests = NextcloudRequests(
        httpClient, sessionProvider, API_BASE_PATH, Logger.withTag("KtorDeckCommentsApi"), isOcs = true
    )

    private companion object {
        const val API_BASE_PATH = "/ocs/v2.php/apps/deck/api/v1.1"
    }

    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<CommentDTO> =
        requests.send("fetch comments", HttpMethod.Get, "/cards/$cardId/comments") {
            parameter("limit", limit)
            parameter("offset", offset)
        }.decode<OcsResponseDTO<List<CommentDTO>>>(json).ocs.data

    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): CommentDTO =
        requests.send("create comment", HttpMethod.Post, "/cards/$cardId/comments", saysWhy = true) {
            setBody(CreateCommentRequestDTO(message = message, parentId = parentId))
        }.decode<OcsResponseDTO<CommentDTO>>(json).ocs.data

    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): CommentDTO =
        requests.send("update comment", HttpMethod.Put, "/cards/$cardId/comments/$commentId") {
            setBody(UpdateCommentRequestDTO(message = message))
        }.decode<OcsResponseDTO<CommentDTO>>(json).ocs.data

    override suspend fun deleteComment(cardId: Int, commentId: Int) {
        requests.send("delete comment", HttpMethod.Delete, "/cards/$cardId/comments/$commentId")
    }
}
