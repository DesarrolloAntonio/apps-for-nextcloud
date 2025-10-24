package com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.OcsUserSearchResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json

internal class KtorNextcloudUserApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : NextcloudUserApi {
    
    private val logger = Logger.withTag("KtorNextcloudUserApi")
    
    companion object {
        private const val API_BASE_PATH = "/ocs/v2.php/core/autocomplete/get"
    }
    
    override suspend fun searchUsers(
        search: String,
        itemType: String,
        shareTypes: List<Int>,
        limit: Int
    ): OcsUserSearchResponse {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH"
        
        logger.d { "🔍 Searching users with query: '$search'" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session, includeOcsHeader = true)
            parameter("search", search)
            parameter("itemType", itemType)
            parameter("limit", limit)
            parameter("format", "json")
            shareTypes.forEachIndexed { index, type ->
                parameter("shareTypes[$index]", type)
            }
        }
        
        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to search users. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to search users with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        logger.d { "📦 Response: $responseText" }
        
        val result = json.decodeFromString<OcsUserSearchResponse>(responseText)
        val totalUsers = result.ocs.data.size
        logger.d { "✅ Found $totalUsers results" }
        
        return result
    }
}
