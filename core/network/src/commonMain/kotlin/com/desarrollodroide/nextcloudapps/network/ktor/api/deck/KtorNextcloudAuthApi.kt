package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.AppPasswordResponse
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerStatus
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.cancellation.CancellationException as KotlinCancellationException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class KtorNextcloudAuthApi(
    private val httpClient: HttpClient,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        isLenient = true 
    }
) : NextcloudAuthApi {
    
    private val logger = Logger.withTag("KtorNextcloudAuthApi")
    
    @OptIn(ExperimentalEncodingApi::class)
    private fun createBasicAuthHeader(username: String, password: String): String {
        return "Basic " + Base64.encode("$username:$password".encodeToByteArray())
    }
    
    override suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse {
        // Build the login flow URL similar to Cookbook
        val url = buildString {
            append(serverUrl.removeSuffix("/"))
            if (!serverUrl.contains("index.php")) {
                append("/index.php")
            }
            append("/login/v2")
        }
        
        logger.d { "Starting login flow v2 at: $url" }
        
        return try {
            val response: HttpResponse = httpClient.post(url) {
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                    append(HttpHeaders.UserAgent, "NextcloudApps/1.0")
                    append("OCS-APIRequest", "true")
                }
            }
            
            logger.d { "Login flow response status: ${response.status}" }
            
            if (response.status == HttpStatusCode.OK) {
                val loginFlowResponse = response.body<LoginFlowResponse>()
                logger.d { "Login flow initiated successfully" }
                loginFlowResponse
            } else {
                throw Exception("Failed to start login flow. Status: ${response.status}")
            }
        } catch (e: Exception) {
            logger.e(e) { "Error starting login flow" }
            throw e
        }
    }
    
    override suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse? {
        logger.d { "Polling login flow at: $pollEndpoint" }
        
        return try {
            val response = httpClient.post(pollEndpoint) {
                setBody("token=$token")
                headers {
                    append(HttpHeaders.ContentType, ContentType.Application.FormUrlEncoded.toString())
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                    append(HttpHeaders.UserAgent, "NextcloudApps/1.0")
                }
            }
            
            logger.d { "Poll response status: ${response.status}" }
            
            when (response.status) {
                HttpStatusCode.OK -> {
                    val pollResponse = response.body<PollResponse>()
                    logger.d { "Poll successful! Got response for user: ${pollResponse.loginName}" }
                    pollResponse
                }
                HttpStatusCode.NotFound -> {
                    logger.d { "Poll returned 404 - Login not completed yet" }
                    null
                }
                else -> {
                    logger.d { "Poll returned unexpected status: ${response.status}" }
                    null
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Error during polling" }
            null
        }
    }

    override suspend fun getAppPassword(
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
                    append(HttpHeaders.Authorization, createBasicAuthHeader(username, password))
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
                        AppPasswordResponse(apppassword = appPassword)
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
    
    override suspend fun verifyServer(serverUrl: String): Boolean {
        // Preserved for backwards compatibility with call-sites that only
        // need a boolean verdict. New code should use [validateServer] to
        // get the structured [ServerValidationResult].
        return validateServer(serverUrl) is ServerValidationResult.Valid
    }

    override suspend fun validateServer(serverUrl: String): ServerValidationResult {
        val statusUrl = "$serverUrl/status.php"
        logger.d { "Validating server at: $statusUrl" }

        return try {
            val response: HttpResponse = httpClient.get(statusUrl)

            when {
                response.status == HttpStatusCode.OK -> parseStatus(response)
                response.status == HttpStatusCode.NotFound ->
                    ServerValidationResult.NotNextcloud
                response.status.value in 400..499 ->
                    ServerValidationResult.ClientError(response.status.value)
                response.status.value in 500..599 ->
                    ServerValidationResult.ServerError(response.status.value)
                else -> ServerValidationResult.Unknown(
                    cause = "Unexpected status ${response.status}"
                )
            }
        } catch (e: Throwable) {
            // Propagate cancellation so coroutine scopes close cleanly.
            if (e is CancellationException || e is KotlinCancellationException) throw e
            classifyException(e, url = statusUrl)
        }
    }

    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult {
        logger.d { "Probing login endpoint: $pollEndpointUrl" }

        return try {
            // Any HEAD/GET response — even a 4xx — proves the URL is reachable.
            // We only care about network-layer failures here. A Nextcloud
            // /login/v2/poll endpoint returns 405 or 404 to GET, both of
            // which count as "reachable".
            val response = httpClient.head(pollEndpointUrl)
            if (response.status.isSuccess() || response.status.value in 400..499) {
                ServerValidationResult.Valid(
                    version = "",
                    versionString = "",
                    productName = "",
                )
            } else if (response.status.value in 500..599) {
                ServerValidationResult.ServerError(response.status.value)
            } else {
                ServerValidationResult.Unknown(
                    cause = "Unexpected probe status ${response.status}"
                )
            }
        } catch (e: Throwable) {
            if (e is CancellationException || e is KotlinCancellationException) throw e
            classifyException(e, url = pollEndpointUrl)
        }
    }

    private suspend fun parseStatus(response: HttpResponse): ServerValidationResult {
        return try {
            val status = response.body<ServerStatus>()
            val product = status.productname.orEmpty()

            if (!product.contains("Nextcloud", ignoreCase = true)) {
                ServerValidationResult.NotNextcloud
            } else if (!status.installed) {
                ServerValidationResult.NotInstalled
            } else if (status.maintenance) {
                ServerValidationResult.MaintenanceMode
            } else {
                ServerValidationResult.Valid(
                    version = status.version.orEmpty(),
                    versionString = status.versionstring.orEmpty(),
                    productName = product,
                )
            }
        } catch (e: SerializationException) {
            // status.php returned JSON but not in Nextcloud's shape, or
            // returned HTML from a proxy/landing page.
            logger.w(e) { "status.php payload is not a valid Nextcloud ServerStatus" }
            ServerValidationResult.NotNextcloud
        }
    }

    /**
     * Maps Ktor/network exceptions to the corresponding
     * [ServerValidationResult] case.
     *
     * We identify TLS and DNS failures by class name substring to avoid
     * pulling platform-specific dependencies into commonMain — the
     * concrete exception types vary between Darwin / OkHttp / JVM engines.
     */
    private fun classifyException(e: Throwable, url: String): ServerValidationResult {
        val className = e::class.simpleName.orEmpty()
        val message = e.message.orEmpty()

        return when {
            e is HttpRequestTimeoutException -> ServerValidationResult.RequestTimeout
            e is ConnectTimeoutException -> ServerValidationResult.ConnectionTimeout
            e is SocketTimeoutException -> ServerValidationResult.RequestTimeout

            // DNS failures bubble up as UnknownHostException on OkHttp and as
            // an NSURLError on Darwin whose message mentions "hostname".
            className.contains("UnknownHost") ||
                message.contains("No address associated with hostname", true) ||
                message.contains("hostname could not be found", true) ->
                ServerValidationResult.UnknownHost

            // TLS failures: SSLHandshakeException, SSLPeerUnverifiedException,
            // CertificateException on OkHttp; NSURLErrorSecureConnection on
            // Darwin.
            className.contains("SSL") ||
                className.contains("Certificate") ||
                className.contains("Handshake") ||
                message.contains("certificate", true) ||
                message.contains("SSL", true) ||
                message.contains("TLS", true) ->
                ServerValidationResult.TlsFailure(reason = shortReason(e))

            // Several engines report TCP-level failures as plain IOException
            // / ConnectException without a specific subclass. Message strings
            // vary:
            //   * OkHttp (Android): "Failed to connect to /192.168.1.50:9999"
            //   * JVM / JDK:        "Connection refused", "Connection reset"
            //   * Darwin:           "Network is unreachable", "The network …"
            className.contains("ConnectException") ||
                message.contains("Failed to connect", true) ||
                message.contains("Connection refused", true) ||
                message.contains("Connection reset", true) ||
                message.contains("Network is unreachable", true) ->
                ServerValidationResult.ConnectionTimeout

            e is ClientRequestException ->
                ServerValidationResult.ClientError(e.response.status.value)
            e is ServerResponseException ->
                ServerValidationResult.ServerError(e.response.status.value)
            e is ResponseException ->
                ServerValidationResult.Unknown(cause = shortReason(e))

            else -> {
                logger.e(e) { "Unclassified error hitting $url" }
                ServerValidationResult.Unknown(cause = shortReason(e))
            }
        }
    }

    private fun shortReason(e: Throwable): String =
        e.message?.take(200) ?: e::class.simpleName ?: "unknown"
    
    override suspend fun getUserInfo(
        serverUrl: String,
        username: String,
        appPassword: String
    ): UserInfo? {
        val url = "$serverUrl/ocs/v2.php/cloud/user"
        
        return try {
            val response = httpClient.get(url) {
                headers {
                    append("OCS-APIRequest", "true")
                    append(HttpHeaders.Authorization, createBasicAuthHeader(username, appPassword))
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
