package com.desarrollodroide.nextcloudapps.network.ktor.api.maps

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.maps.MapsApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.maps.*
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.Json

internal class KtorMapsApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json
) : MapsApi {

    private val logger = Logger.withTag("KtorMapsApi")

    companion object {
        private const val API_BASE_PATH = "/index.php/apps/maps"
    }

    // region Favorites

    override suspend fun getFavorites(): List<FavoriteDTO> {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/api/1.0/favorites"
        logger.d { "🌐 GET $requestUrl" }

        val response = httpClient.get(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to fetch favorites: ${response.status}")
        }

        val responseText = response.bodyAsText()
        logger.d { "📦 Fetched favorites" }
        return json.decodeFromString(responseText)
    }

    override suspend fun addFavorite(request: CreateFavoriteRequestDTO): FavoriteDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/api/1.0/favorites"
        logger.d { "🌐 POST $requestUrl" }

        val response = httpClient.post(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CreateFavoriteRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to add favorite: ${response.status}")
        }

        val responseText = response.bodyAsText()
        logger.d { "📦 Added favorite" }
        return json.decodeFromString(responseText)
    }

    override suspend fun editFavorite(id: Int, request: UpdateFavoriteRequestDTO): FavoriteDTO {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/api/1.0/favorites/$id"
        logger.d { "🌐 PUT $requestUrl" }

        val response = httpClient.put(requestUrl) {
            nextcloudHeaders(session)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateFavoriteRequestDTO.serializer(), request))
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to edit favorite: ${response.status}")
        }

        val responseText = response.bodyAsText()
        logger.d { "📦 Edited favorite $id" }
        return json.decodeFromString(responseText)
    }

    override suspend fun deleteFavorite(id: Int) {
        val session = sessionProvider()
        val requestUrl = "${session.baseUrl}$API_BASE_PATH/api/1.0/favorites/$id"
        logger.d { "🌐 DELETE $requestUrl" }

        val response = httpClient.delete(requestUrl) {
            nextcloudHeaders(session)
        }

        if (!response.status.isSuccess()) {
            throw HttpException(response.status.value, "Failed to delete favorite: ${response.status}")
        }

        logger.d { "📦 Deleted favorite $id" }
    }

    // endregion
}
