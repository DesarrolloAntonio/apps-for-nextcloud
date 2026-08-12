package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.AppPasswordResponse
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.NetworkError
import com.desarrollodroide.nextcloudapps.network.api.NetworkErrorClassifier
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerStatus
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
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

    override suspend fun getAppPasswordFromOneTime(
        serverUrl: String,
        username: String,
        oneTimePassword: String
    ): AppPasswordResult = requestAppPassword(
        url = "$serverUrl/ocs/v2.php/core/getapppassword-onetime",
        username = username,
        password = oneTimePassword,
        what = "canje de contraseña de un solo uso"
    )

    override suspend fun getAppPassword(
        serverUrl: String,
        username: String,
        password: String
    ): AppPasswordResult = requestAppPassword(
        url = "$serverUrl/ocs/v2.php/core/getapppassword",
        username = username,
        password = password,
        what = "login directo"
    )

    /**
     * Los dos endpoints de `getapppassword` (el normal y el `-onetime`) contestan lo mismo: un OCS
     * con `data.apppassword`, o un 401/403. Sólo cambia la ruta y lo que significa el 403.
     */
    private suspend fun requestAppPassword(
        url: String,
        username: String,
        password: String,
        what: String
    ): AppPasswordResult {
        logger.d { "$what para el usuario: $username" }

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
                        AppPasswordResult.Success(AppPasswordResponse(apppassword = appPassword))
                    } else {
                        logger.w { "200 OK but apppassword missing from OCS payload" }
                        AppPasswordResult.Error(
                            statusCode = HttpStatusCode.OK.value,
                            cause = "apppassword missing from OCS response"
                        )
                    }
                }
                HttpStatusCode.Unauthorized -> {
                    logger.w { "401 - Wrong username or password" }
                    AppPasswordResult.InvalidCredentials
                }
                HttpStatusCode.Forbidden -> {
                    logger.w { "403 - User has 2FA enabled or already using app password" }
                    AppPasswordResult.TwoFactorRequired
                }
                else -> {
                    logger.e { "Failed with status: ${response.status}" }
                    AppPasswordResult.Error(statusCode = response.status.value)
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Error getting app password" }
            AppPasswordResult.Error(cause = e.message)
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
     * Delegates the transport-level classification to the shared
     * [NetworkErrorClassifier] and lifts the result into the login-specific
     * sealed type. `Unknown` cases are logged at error level here so we
     * notice unclassified patterns in production, not just in the login flow.
     */
    private fun classifyException(e: Throwable, url: String): ServerValidationResult {
        val networkError = NetworkErrorClassifier.classify(e)
        if (networkError is NetworkError.Unknown) {
            logger.e(e) { "Unclassified error hitting $url" }
        }
        return when (networkError) {
            NetworkError.UnknownHost -> ServerValidationResult.UnknownHost
            NetworkError.ConnectionTimeout -> ServerValidationResult.ConnectionTimeout
            NetworkError.RequestTimeout -> ServerValidationResult.RequestTimeout
            is NetworkError.TlsFailure ->
                ServerValidationResult.TlsFailure(reason = networkError.reason)
            is NetworkError.ServerError ->
                ServerValidationResult.ServerError(statusCode = networkError.statusCode)
            is NetworkError.ClientError ->
                ServerValidationResult.ClientError(statusCode = networkError.statusCode)
            is NetworkError.Unknown ->
                ServerValidationResult.Unknown(cause = networkError.cause)
        }
    }
    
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
                // El servidor ha contestado y ha dicho que no (401, 403…): la sesión NO vale.
                null
            }
        } catch (e: Exception) {
            // QA 2026-08-11: aquí ANTES se devolvía `null`, igual que en el caso de arriba, y ahí
            // estaba el fallo gordo: «el servidor me rechaza» y «no he podido llegar al servidor»
            // llegaban al llamante **indistinguibles**.
            //
            // Consecuencia real, reportada por el usuario: con el Nextcloud apagado, al abrir la
            // app `validateSession()` daba `false` y `LoginViewModel.checkForSavedCredentialsAnd-
            // Session()` llamaba a `clearPersistedSession()`. O sea: **te echaba a la pantalla de
            // login y te borraba las credenciales por no tener servidor**, con todo lo pendiente
            // de subir dentro. En una app offline-first eso es justo lo contrario de lo que toca.
            //
            // `DATA-45` ya intentó arreglarlo en `AuthRepositoryImpl.validateSession`, donde hay un
            // `catch` que conserva la sesión — pero su propio comentario avisaba de que era
            // **inalcanzable**, porque esta función se tragaba la excepción. Propagándola, ese
            // `catch` empieza a funcionar y la distinción vuelve a existir.
            //
            // Los otros dos llamantes (`loginDirect` y `createAccountFromPollResponse`) ya
            // envuelven la llamada en su propio try/catch, así que no cambia nada para ellos.
            logger.e(e) { "Error getting user info (no se pudo llegar al servidor)" }
            throw e
        }
    }
}
