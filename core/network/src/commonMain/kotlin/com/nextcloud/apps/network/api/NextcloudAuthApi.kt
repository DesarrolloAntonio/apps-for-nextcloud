package com.nextcloud.apps.network.api

import co.touchlab.kermit.Logger
import com.nextcloud.apps.model.AppPasswordResponse
import com.nextcloud.apps.model.LoginFlowResponse
import com.nextcloud.apps.model.PollResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class NextcloudAuthApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) {
    private val logger = Logger.withTag("NextcloudAuthApi")
    
    /**
     * Start Login Flow v2 for 2FA support
     */
    suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse {
        val url = "$serverUrl/index.php/login/v2"
        logger.d { "Starting login flow v2 at: $url" }
        
        val response: HttpResponse = httpClient.post(url) {
            headers {
                append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                append(HttpHeaders.UserAgent, "NextcloudApps/1.0")
            }
        }
        
        return response.body()
    }
    
    /**
     * Poll for login completion
     */
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse? {
        logger.d { "Polling login flow at: $pollEndpoint" }
        
        val response = httpClient.post(pollEndpoint) {
            setBody("token=$token")
            headers {
                append(HttpHeaders.ContentType, ContentType.Application.FormUrlEncoded.toString())
            }
        }
        
        return when (response.status) {
            HttpStatusCode.OK -> response.body<PollResponse>()
            HttpStatusCode.NotFound -> null // Still waiting for login
            else -> throw Exception("Poll failed with status: ${response.status}")
        }
    }
    
    /**
     * Try to get app password directly (works if no 2FA)
     */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun getAppPassword(
        serverUrl: String,
        username: String,
        password: String
    ): AppPasswordResponse? {
        val url = "$serverUrl/ocs/v2.php/core/getapppassword"
        logger.d { "Attempting direct login for user: $username" }
        
        return try {
            val response = httpClient.get(url) {
                headers {
                    append("OCS-APIRequest", "true")
                    append(HttpHeaders.Authorization, 
                        "Basic " + Base64.encode("$username:$password".encodeToByteArray()))
                    append(HttpHeaders.Accept, "application/json")
                }
                parameter("format", "json")
            }
            
            when (response.status) {
                HttpStatusCode.OK -> {
                    val jsonResponse = response.body<String>()
                    val jsonElement = json.parseToJsonElement(jsonResponse)
                    val appPassword = jsonElement.jsonObject["ocs"]
                        ?.jsonObject?.get("data")
                        ?.jsonObject?.get("apppassword")
                        ?.jsonPrimitive?.content
                    
                    if (appPassword != null) {
                        AppPasswordResponse(appPassword)
                    } else {
                        null
                    }
                }
                HttpStatusCode.Forbidden -> {
                    logger.w { "403 - User has 2FA enabled or already using app password" }
                    null
                }
                else -> {
                    logger.e { "Failed with status: ${response.status}" }
                    null
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Error getting app password" }
            null
        }
    }
    
    /**
     * Test server connection and verify it's Nextcloud
     */
    suspend fun verifyServer(serverUrl: String): Boolean {
        return try {
            val statusUrl = "$serverUrl/status.php"
            val response: HttpResponse = httpClient.get(statusUrl)
            
            if (response.status == HttpStatusCode.OK) {
                val status = response.body<ServerStatus>()
                status.installed && status.productname?.contains("Nextcloud", ignoreCase = true) == true
            } else {
                false
            }
        } catch (e: Exception) {
            logger.e(e) { "Error verifying server: $serverUrl" }
            false
        }
    }
    
    /**
     * Get user info after login
     */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun getUserInfo(
        serverUrl: String,
        username: String,
        appPassword: String
    ): UserInfo? {
        val url = "$serverUrl/ocs/v2.php/cloud/user"
        
        return try {
            val response = httpClient.get(url) {
                headers {
                    append("OCS-APIRequest", "true")
                    append(HttpHeaders.Authorization, 
                        "Basic " + Base64.encode("$username:$appPassword".encodeToByteArray()))
                    append(HttpHeaders.Accept, "application/json")
                }
                parameter("format", "json")
            }
            
            if (response.status == HttpStatusCode.OK) {
                val jsonResponse = response.body<String>()
                val jsonElement = json.parseToJsonElement(jsonResponse)
                val data = jsonElement.jsonObject["ocs"]
                    ?.jsonObject?.get("data")?.jsonObject
                
                data?.let {
                    UserInfo(
                        id = it["id"]?.jsonPrimitive?.content ?: username,
                        displayName = it["display-name"]?.jsonPrimitive?.content,
                        email = it["email"]?.jsonPrimitive?.content
                    )
                }
            } else {
                null
            }
        } catch (e: Exception) {
            logger.e(e) { "Error getting user info" }
            null
        }
    }
}

@kotlinx.serialization.Serializable
data class ServerStatus(
    val installed: Boolean = false,
    val maintenance: Boolean = false,
    val needsDbUpgrade: Boolean = false,
    val version: String? = null,
    val versionstring: String? = null,
    val edition: String? = null,
    val productname: String? = null,
    val extendedSupport: Boolean = false
)

@kotlinx.serialization.Serializable
data class UserInfo(
    val id: String,
    val displayName: String? = null,
    val email: String? = null
)
