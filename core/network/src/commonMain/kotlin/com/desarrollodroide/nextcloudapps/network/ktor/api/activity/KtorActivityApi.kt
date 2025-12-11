package com.desarrollodroide.nextcloudapps.network.ktor.api.activity

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityOcsResponseDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json

/**
 * Ktor implementation of the Activity API
 * Uses the Nextcloud OCS Activity API to fetch activity for Deck boards and cards
 */
internal class KtorActivityApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : ActivityApi {

    private val logger = Logger.withTag("KtorActivityApi")

    companion object {
        private const val ACTIVITY_API_PATH = "/ocs/v2.php/apps/activity/api/v2/activity/filter"
        private const val APP_FILTER = "deck"
        private const val OBJECT_TYPE_BOARD = "deck_board"
        private const val OBJECT_TYPE_CARD = "deck_card"
    }

    override suspend fun getBoardActivity(boardId: Int): List<ActivityDTO> {
        return getActivity(objectType = OBJECT_TYPE_BOARD, objectId = boardId)
    }

    override suspend fun getCardActivity(cardId: Int): List<ActivityDTO> {
        return getActivity(objectType = OBJECT_TYPE_CARD, objectId = cardId)
    }

    private suspend fun getActivity(objectType: String, objectId: Int): List<ActivityDTO> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$ACTIVITY_API_PATH"

        logger.d { "🌐 API Request - GET $url (objectType=$objectType, objectId=$objectId)" }

        val response = httpClient.get(url) {
            nextcloudHeaders(session, includeOcsHeader = true)
            headers {
                append("OCS-APIRequest", "true")
            }
            parameter("format", "json")
            parameter("app", APP_FILTER)
            parameter("object_type", objectType)
            parameter("object_id", objectId)
        }

        logger.d { "📥 Response Status: ${response.status}" }

        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to fetch activity. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to fetch activity with status: ${response.status}"
            )
        }

        val responseText = response.body<String>()
        logger.d { "📦 API Response: ${responseText.take(500)}..." }

        return try {
            val ocsResponse = json.decodeFromString<ActivityOcsResponseDTO>(responseText)
            val activities = ocsResponse.ocs.data
            logger.d { "📦 Fetched ${activities.size} activities for $objectType $objectId" }
            activities
        } catch (e: Exception) {
            logger.e(e) { "Failed to parse activity response" }
            emptyList()
        }
    }
}
