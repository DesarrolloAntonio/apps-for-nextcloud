package com.desarrollodroide.nextcloudapps.network.ktor.api

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.deck.ConfigResponse
import com.desarrollodroide.nextcloudapps.model.deck.SetConfigRequest
import com.desarrollodroide.nextcloudapps.network.api.ConfigOcsMeta
import com.desarrollodroide.nextcloudapps.network.api.ConfigOcsResponse
import com.desarrollodroide.nextcloudapps.network.api.ConfigOcsWrapper
import com.desarrollodroide.nextcloudapps.network.api.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.ConfigResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.OcsResponseDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class KtorDeckConfigApi(
    private val httpClient: HttpClient
) : DeckConfigApi {
    
    private val logger = Logger.withTag("KtorNextcloudDeckConfigApi")
    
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
    
    override suspend fun getConfig(
        serverUrl: String,
        username: String,
        appPassword: String
    ): ConfigOcsResponse<ConfigResponse> {
        val url = "$serverUrl$OCS_API_PATH/config"
        logger.d { "Getting config" }
        
        val dto: OcsResponseDTO<ConfigResponseDTO> = httpClient.get(url) {
            ocsHeaders(
                username = username,
                appPassword = appPassword
            )
        }.body()
        
        return ConfigOcsResponse(
            ocs = ConfigOcsWrapper(
                meta = ConfigOcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data.toDomain()
            )
        )
    }

    override suspend fun setConfig(
        serverUrl: String,
        username: String,
        appPassword: String,
        key: String,
        value: String,
        boardId: Long?
    ): ConfigOcsResponse<String> {
        val url = if (boardId != null) {
            "$serverUrl$OCS_API_PATH/config/$boardId/$key"
        } else {
            "$serverUrl$OCS_API_PATH/config/$key"
        }

        logger.d { "Setting config: $key = $value" + (boardId?.let { " for board $it" } ?: "") }

        val request = SetConfigRequest(value = value)
        val dto: OcsResponseDTO<String> = httpClient.post(url) {
            ocsHeaders(
                username = username,
                appPassword = appPassword
            )
            setBody(request.toDTO())
        }.body()

        return ConfigOcsResponse(
            ocs = ConfigOcsWrapper(
                meta = ConfigOcsMeta(
                    status = dto.ocs.meta.status,
                    statuscode = dto.ocs.meta.statuscode,
                    message = dto.ocs.meta.message
                ),
                data = dto.ocs.data
            )
        )
    }
}
