package com.nextcloud.apps.network.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.network.model.*
import com.nextcloud.apps.network.dto.deck.*
import com.nextcloud.apps.network.mapper.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class NextcloudDeckConfigApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) {
    private val logger = Logger.withTag("NextcloudDeckConfigApi")
    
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
    
    suspend fun getConfig(
        serverUrl: String,
        username: String,
        appPassword: String
    ): OcsResponse<ConfigResponse> {
        val url = "$serverUrl$OCS_API_PATH/config"
        logger.d { "Getting config" }
        
        val dto: OcsResponseDto<ConfigResponseDto> = httpClient.get(url) {
            ocsHeaders(username, appPassword)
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
    
    suspend fun setConfig(
        serverUrl: String,
        username: String,
        appPassword: String,
        key: String,
        value: String,
        boardId: Long? = null
    ): OcsResponse<String> {
        val configKey = if (boardId != null) "board:$boardId:$key" else key
        val url = "$serverUrl$OCS_API_PATH/config/$configKey"
        logger.d { "Setting config: $configKey = $value" }
        
        return httpClient.post(url) {
            ocsHeaders(username, appPassword)
            setBody(SetConfigRequest(value).toDto())
        }.body()
    }
}
