package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ConfigDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OcsResponseDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class KtorDeckConfigApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : DeckConfigApi {
    
    private val logger = Logger.withTag("KtorDeckConfigApi")
    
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
    
    override suspend fun getConfig(): ConfigDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$OCS_API_PATH/config"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            ocsHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch config with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<ConfigDTO>>(responseText)
        return ocsResponse.ocs.data
    }

    override suspend fun setConfig(
        key: String,
        value: String,
        boardId: Int?
    ): String {
        val session = sessionProvider()
        val url = if (boardId != null) {
            "${session.baseUrl}$OCS_API_PATH/config/$boardId/$key"
        } else {
            "${session.baseUrl}$OCS_API_PATH/config/$key"
        }
        
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Setting config: $key = $value" + (boardId?.let { " for board $it" } ?: "") }

        val requestBody = buildJsonObject {
            put("value", value)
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
            logger.e { "Failed to set config. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to set config with status: ${response.status}. Error: $errorBody"
            )
        }

        val responseText = response.body<String>()
        val ocsResponse = json.decodeFromString<OcsResponseDTO<String>>(responseText)
        return ocsResponse.ocs.data
    }
}
