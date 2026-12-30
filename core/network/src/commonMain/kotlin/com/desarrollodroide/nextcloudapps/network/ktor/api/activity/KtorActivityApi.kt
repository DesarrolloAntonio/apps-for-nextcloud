package com.desarrollodroide.nextcloudapps.network.ktor.api.activity

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityOcsResponseDTO
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.Json

/**
 * Ktor implementation of the Activity API
 * Uses the Nextcloud OCS Activity API to fetch activity for Deck boards and cards
 */
internal class KtorActivityApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
    private val json: Json
) : ActivityApi {

    private val logger = Logger.withTag("KtorActivityApi")

    private val requests = NextcloudRequests(httpClient, sessionProvider, API_BASE_PATH, logger, isOcs = true)

    private companion object {
        const val API_BASE_PATH = "/ocs/v2.php/apps/activity/api/v2/activity"
    }

    override suspend fun getBoardActivity(boardId: Int): List<ActivityDTO> = getActivity("deck_board", boardId)

    override suspend fun getCardActivity(cardId: Int): List<ActivityDTO> = getActivity("deck_card", cardId)

    private suspend fun getActivity(objectType: String, objectId: Int): List<ActivityDTO> {
        val response = requests.send("fetch activity", HttpMethod.Get, "/filter", saysWhy = true) {
            parameter("format", "json")
            parameter("app", "deck")
            parameter("object_type", objectType)
            parameter("object_id", objectId)
        }
        val text = response.bodyAsText()
        return try {
            json.decodeFromString<ActivityOcsResponseDTO>(text).ocs.data
        } catch (e: Exception) {
            logger.e(e) { "Failed to parse activity response" }
            emptyList()
        }
    }
}
