package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckImportApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.defaultJson
import com.desarrollodroide.nextcloudapps.network.ktor.nextcloudHeaders
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class KtorDeckImportApi(
    private val httpClient: HttpClient,
    private val sessionProvider: () -> SessionInfo,
    private val json: Json = defaultJson
) : DeckImportApi {
    
    private val logger = Logger.withTag("KtorDeckImportApi")
    
    companion object {
        private const val API_BASE_PATH = "/index.php/apps/deck/api/v1.1"
    }
    
    override suspend fun getImportSystems(): List<String> {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/import/getSystems"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch import systems with status: ${response.status}"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<List<String>>(responseText)
    }
    
    override suspend fun getImportConfig(system: String): String {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/import/config/system/$system"
        logger.d { "🌐 API Request - GET $url" }
        
        val response = httpClient.get(url) {
            nextcloudHeaders(session)
        }
        
        if (!response.status.isSuccess()) {
            throw HttpException(
                response.status.value,
                "Failed to fetch import config with status: ${response.status}"
            )
        }
        
        return response.body<String>()
    }
    
    override suspend fun importBoard(
        system: String,
        config: String,
        data: String
    ): BoardDTO {
        val session = sessionProvider()
        val url = "${session.baseUrl}$API_BASE_PATH/boards/import"
        logger.d { "🌐 API Request - POST $url" }
        logger.d { "Importing board from system: $system" }
        
        val requestBody = buildJsonObject {
            put("system", system)
            put("config", json.parseToJsonElement(config))
            put("data", json.parseToJsonElement(data))
        }
        
        val response = httpClient.post(url) {
            nextcloudHeaders(session)
            setBody(requestBody.toString())
        }
        
        if (!response.status.isSuccess()) {
            val errorBody = try {
                response.body<String>()
            } catch (_: Exception) {
                "Unable to read error body"
            }
            logger.e { "Failed to import board. Status: ${response.status}, Error: $errorBody" }
            throw HttpException(
                response.status.value,
                "Failed to import board with status: ${response.status}. Error: $errorBody"
            )
        }
        
        val responseText = response.body<String>()
        return json.decodeFromString<BoardDTO>(responseText)
    }
}
