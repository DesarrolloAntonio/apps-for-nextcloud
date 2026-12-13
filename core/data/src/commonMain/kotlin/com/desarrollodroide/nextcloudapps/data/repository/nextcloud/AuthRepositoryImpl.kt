package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class AuthRepositoryImpl(
    private val authApi: NextcloudAuthApi,
    private val secureSettings: SecureSettings,
    private val networkSession: NextcloudNetworkSession,
    private val ioDispatcher: CoroutineDispatcher,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }
) : AuthRepository {

    private val logger = Logger.withTag("AuthRepositoryImpl")

    companion object {
        private const val KEY_CURRENT_SESSION = "nextcloud_session_secure"
        private const val KEY_SAVED_CREDENTIALS = "saved_credentials_secure"
    }

    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState.asStateFlow()
    override val sessionRejected: StateFlow<Boolean> get() = networkSession.rejected

    override fun currentSessionInfo(): SessionInfo? =
        networkSession.getSessionInfo().takeIf { networkSession.hasSession() }

    init {
        loadSessionFromSettings()
    }

    private fun loadSessionFromSettings() {
        val sessionJson = secureSettings.getString(KEY_CURRENT_SESSION)
        if (sessionJson != null) {
            try {
                val account = json.decodeFromString(NextcloudAccount.serializer(), sessionJson)
                networkSession.initializeSession(
                    serverUrl = account.serverUrl,
                    username = account.username,
                    appPassword = account.appPassword
                )
                _sessionState.value = account
                logger.d { "Session loaded from secure storage: ${account.username}@${account.serverUrl}" }
            } catch (e: Exception) {
                logger.e(e) { "Error loading session from secure storage" }
                networkSession.clearSession()
                _sessionState.value = null
            }
        } else {
            _sessionState.value = null
        }
    }
    
    override suspend fun exchangeOneTimePassword(
        serverUrl: String,
        loginName: String,
        oneTimePassword: String
    ): Result<String> = withContext(ioDispatcher) {
        val normalizedUrl = serverUrl.removeSuffix("/")
        when (val result = authApi.getAppPasswordFromOneTime(normalizedUrl, loginName, oneTimePassword)) {
            is AppPasswordResult.Success -> {
                logger.d { "Contraseña de un solo uso canjeada para: $loginName" }
                Result.success(result.response.apppassword)
            }
            AppPasswordResult.InvalidCredentials ->
                Result.failure(IllegalStateException("El servidor no reconoce ese código (401)."))
            AppPasswordResult.TwoFactorRequired ->
                // 403 aquí NO es 2FA: el servidor dice que la sesión no viene de un token de un
                // solo uso, o sea que ese código ya se gastó.
                Result.failure(OneTimeCodeAlreadyUsedException())
            is AppPasswordResult.Error -> {
                val detail = result.cause ?: result.statusCode?.let { "HTTP $it" } ?: "unknown error"
                Result.failure(IllegalStateException("No se pudo canjear el código ($detail)."))
            }
        }
    }

    override suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult = withContext(ioDispatcher) {
        try {
            if (!authApi.verifyServer(serverUrl)) {
                return@withContext AuthResult.Error("Not a valid Nextcloud server")
            }
            
            when (val passwordResult = authApi.getAppPassword(serverUrl, username, password)) {
                is AppPasswordResult.Success -> {
                    val appPassword = passwordResult.response.apppassword
                    val userInfo = authApi.getUserInfo(serverUrl, username, appPassword)

                    val account = NextcloudAccount(
                        id = "${serverUrl}_${username}".hashCode().toString(),
                        serverUrl = serverUrl,
                        username = username,
                        displayName = userInfo?.displayName ?: username,
                        email = userInfo?.email,
                        appPassword = appPassword,
                        avatarUrl = "$serverUrl/index.php/avatar/${username}/128"
                    )

                    networkSession.initializeSession(
                        serverUrl = serverUrl,
                        username = username,
                        appPassword = appPassword
                    )

                    logger.d { "Direct login successful for: $username" }
                    AuthResult.Success(account)
                }
                AppPasswordResult.InvalidCredentials -> {
                    logger.d { "Direct login rejected (401) — wrong username or password" }
                    AuthResult.Error("Invalid username or password.")
                }
                AppPasswordResult.TwoFactorRequired -> {
                    logger.d { "Direct login refused (403) — 2FA required, user needs Login Flow v2" }
                    AuthResult.Error("This account requires 2FA. Please use the standard login flow.")
                }
                is AppPasswordResult.Error -> {
                    val detail = passwordResult.cause
                        ?: passwordResult.statusCode?.let { "HTTP $it" }
                        ?: "unknown error"
                    logger.w { "Direct login failed: $detail" }
                    AuthResult.Error("Login failed ($detail).")
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Login error" }
            AuthResult.Error(e.message ?: "Login failed")
        }
    }
    
    override suspend fun startLoginFlow(serverUrl: String): AuthResult = 
        withContext(ioDispatcher) {
            try {
                val normalizedUrl = serverUrl.removeSuffix("/")
                
                logger.d { "Starting login flow v2 with URL: $normalizedUrl" }
                
                val flowResponse = authApi.startLoginFlow(normalizedUrl)
                logger.d { "Login Flow started successfully" }
                logger.d { "Login URL: ${flowResponse.login}" }
                logger.d { "Poll endpoint: ${flowResponse.poll.endpoint}" }
                
                AuthResult.Requires2FA(
                    loginFlowUrl = flowResponse.login,
                    pollData = flowResponse.poll
                )
            } catch (e: Exception) {
                logger.e(e) { "Failed to start login flow" }
                AuthResult.Error("Failed to start login flow: ${e.message}")
            }
        }
    
    override suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse? = withContext(ioDispatcher) {
        try {
            val response = authApi.pollLoginFlow(pollEndpoint, token)
            if (response != null) {
                logger.d { "Poll successful for user: ${response.loginName}" }
            }
            response
        } catch (e: Exception) {
            logger.e(e) { "Polling error" }
            null
        }
    }
    
    override suspend fun verifyServer(serverUrl: String): Boolean =
        withContext(ioDispatcher) {
            try {
                authApi.verifyServer(serverUrl)
            } catch (e: Exception) {
                logger.e(e) { "Server verification failed" }
                false
            }
        }

    override suspend fun validateServer(serverUrl: String): ServerValidationResult =
        withContext(ioDispatcher) {
            // The API layer already catches and classifies every exception
            // into a [ServerValidationResult] — nothing to wrap here.
            authApi.validateServer(serverUrl)
        }

    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult =
        withContext(ioDispatcher) {
            authApi.probeLoginEndpoint(pollEndpointUrl)
        }


    override suspend fun getCurrentSession(): NextcloudAccount? = withContext(ioDispatcher) {
        if (!networkSession.hasSession()) {
            val sessionJson = secureSettings.getString(KEY_CURRENT_SESSION)
            if (sessionJson != null) {
                try {
                    val account = json.decodeFromString(NextcloudAccount.serializer(), sessionJson)
                    networkSession.initializeSession(
                        serverUrl = account.serverUrl,
                        username = account.username,
                        appPassword = account.appPassword
                    )
                    return@withContext account
                } catch (e: Exception) {
                    logger.e(e) { "Error parsing saved session from secure storage" }
                    return@withContext null
                }
            }
            return@withContext null
        }

        val sessionJson = secureSettings.getString(KEY_CURRENT_SESSION)
        return@withContext if (sessionJson != null) {
            try {
                json.decodeFromString(NextcloudAccount.serializer(), sessionJson)
            } catch (e: Exception) {
                logger.e(e) { "Error parsing saved session from secure storage" }
                null
            }
        } else {
            null
        }
    }

    /** DATA-44: si esto falla, no hay sesión — y quien llama tiene que enterarse. */
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> = withContext(ioDispatcher) {
        try {
            val sessionJson = json.encodeToString(NextcloudAccount.serializer(), account)
            secureSettings.putString(KEY_CURRENT_SESSION, sessionJson)

            networkSession.initializeSession(
                serverUrl = account.serverUrl,
                username = account.username,
                appPassword = account.appPassword
            )

            _sessionState.value = account
            logger.d { "Session saved securely for: ${account.username}@${account.serverUrl}" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Error saving session to secure storage" }
            Result.failure(e)
        }
    }

    override suspend fun clearSession() = withContext(ioDispatcher) {
        secureSettings.remove(KEY_CURRENT_SESSION)
        networkSession.clearSession()
        _sessionState.value = null
        logger.d { "Session cleared from secure storage" }
    }

    override suspend fun clearPersistedSession() = withContext(ioDispatcher) {
        secureSettings.remove(KEY_CURRENT_SESSION)
        logger.d { "Persisted session cleared from secure storage (keeping runtime session)" }
    }
    
    override suspend fun createAccountFromPollResponse(
        pollResponse: PollResponse,
        originalServerUrl: String
    ): NextcloudAccount = withContext(ioDispatcher) {
        val serverUrl = pollResponse.server.ifBlank { originalServerUrl }
        
        val userInfo = try {
            authApi.getUserInfo(
                serverUrl = serverUrl,
                username = pollResponse.loginName,
                appPassword = pollResponse.appPassword
            )
        } catch (e: Exception) {
            logger.e(e) { "Failed to get user info after login" }
            null
        }
        
        NextcloudAccount(
            id = "${serverUrl}_${pollResponse.loginName}".hashCode().toString(),
            serverUrl = serverUrl,
            username = pollResponse.loginName,
            displayName = userInfo?.displayName ?: pollResponse.loginName,
            email = userInfo?.email,
            appPassword = pollResponse.appPassword,
            avatarUrl = "$serverUrl/index.php/avatar/${pollResponse.loginName}/128"
        )
    }
    
    override suspend fun validateSession(): Boolean = withContext(ioDispatcher) {
        val session = getCurrentSession()
        if (session == null) {
            logger.d { "No session found" }
            return@withContext false
        }

        try {
            val userInfo = authApi.getUserInfo(
                session.serverUrl,
                session.username,
                session.appPassword
            )

            val isValid = userInfo != null
            logger.d { "Session validation: ${if (isValid) "valid" else "invalid"}" }

            // DATA-45: aquí NO se borra la sesión, aunque el comentario original decía que solo se
            // borraba ante un rechazo explícito del servidor.
            //
            // `getUserInfo` se traga cualquier excepción y devuelve `null` (ver
            // `KtorNextcloudAuthApi.getUserInfo`), así que «el servidor me ha rechazado» y «no he
            // podido llegar al servidor» llegaban aquí **indistinguibles**. Resultado: arrancar la
            // app sin cobertura borraba las credenciales del almacén seguro y echaba al usuario a
            // la pantalla de login — perdiendo de paso todo lo que tuviera pendiente de subir. El
            // catch de abajo, el que decía «fallo de red, mantenemos la sesión», era **inalcanzable**.
            //
            // QA 2026-08-11: el `catch` de abajo **ya funciona**. `getUserInfo` propaga ahora la
            // excepción de red en vez de devolver `null`, así que llegar aquí con `isValid = false`
            // significa que el servidor ha contestado y ha dicho que no — y sólo entonces tiene
            // sentido que el llamante cierre la sesión.
            isValid
        } catch (e: Exception) {
            // No se pudo llegar al servidor. La sesión se conserva: es una app offline-first y
            // quedarse sin red no puede costarte la cuenta ni lo que tengas sin subir.
            logger.w(e) { "No se pudo validar la sesión (sin red); se conserva para uso offline" }
            true
        }
    }
    
    /**
     * COMMON-17: aquí NUNCA se persiste la contraseña.
     *
     * El login ya cambia la contraseña primaria por un **app-password** (`getAppPassword`) y es ése
     * el que guarda la sesión: se puede revocar desde Nextcloud sin tocar la cuenta. La primaria, en
     * cambio, se guardaba entera y para siempre **sólo para rellenar el formulario** la próxima vez
     * — una contraseña que abre el correo, los ficheros y los ajustes del usuario, viviendo en el
     * dispositivo a cambio de ahorrarle teclearla. Y con `AND-16` (backup sin reglas) además viaja
     * en la transferencia entre móviles.
     *
     * Se recuerdan el servidor y el usuario, que es lo que de verdad hace falta para prerrellenar.
     * El borrado se hace aquí y no en quien llama para que ningún camino futuro pueda saltárselo.
     */
    override suspend fun saveCredentials(credentials: SavedCredentials) = withContext(ioDispatcher) {
        try {
            val credentialsJson = json.encodeToString(
                SavedCredentials.serializer(),
                credentials.copy(password = "")
            )
            secureSettings.putString(KEY_SAVED_CREDENTIALS, credentialsJson)
            // A19: no identity or password-shaped details in logs — Kermit emits
            // in release builds too.
            logger.d { "Credentials saved securely" }

            // Verify save was successful
            val verifyRead = secureSettings.getString(KEY_SAVED_CREDENTIALS)
            if (verifyRead == null) {
                logger.e { "Credentials verify-read returned null — secure storage write failed" }
            }
        } catch (e: Exception) {
            logger.e(e) { "Error saving credentials to secure storage" }
        }
    }

    override suspend fun getSavedCredentials(): SavedCredentials? = withContext(ioDispatcher) {
        val credentialsJson = secureSettings.getString(KEY_SAVED_CREDENTIALS)
        logger.d { "Saved credentials ${if (credentialsJson != null) "found" else "absent"} in secure storage" }
        return@withContext if (credentialsJson != null) {
            try {
                val credentials = json.decodeFromString(SavedCredentials.serializer(), credentialsJson)
                if (credentials.password.isNotEmpty()) {
                    // Instalación anterior al arreglo: la contraseña primaria ya está en disco.
                    // No basta con dejar de escribirla, hay que quitar la que quedó.
                    logger.w { "Se ha encontrado una contraseña guardada de una versión anterior; se borra" }
                    saveCredentials(credentials)
                }
                credentials.copy(password = "")
            } catch (e: Exception) {
                logger.e(e) { "Error parsing saved credentials from secure storage" }
                null
            }
        } else {
            logger.d { "No saved credentials found in secure storage" }
            null
        }
    }

    override suspend fun clearSavedCredentials() = withContext(ioDispatcher) {
        secureSettings.remove(KEY_SAVED_CREDENTIALS)
        logger.d { "Saved credentials cleared from secure storage" }
    }

    override suspend fun updateRememberCredentialsState(remember: Boolean) = withContext(ioDispatcher) {
        val credentials = getSavedCredentials()
        if (credentials != null) {
            saveCredentials(credentials.copy(rememberCredentials = remember))
            logger.d { "Updated remember credentials state to: $remember" }
        }
    }
}
