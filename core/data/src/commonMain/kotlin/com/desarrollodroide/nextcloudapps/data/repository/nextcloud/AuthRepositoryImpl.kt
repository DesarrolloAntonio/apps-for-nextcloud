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
                logger.d { "One-time password redeemed for: $loginName" }
                Result.success(result.response.apppassword)
            }
            AppPasswordResult.InvalidCredentials ->
                Result.failure(IllegalStateException("The server doesn't recognise that code (401)."))
            AppPasswordResult.TwoFactorRequired ->
                // A 403 here is NOT 2FA: the server says the session does not come from a one-time token, so
                // that code has already been spent.
                Result.failure(OneTimeCodeAlreadyUsedException())
            is AppPasswordResult.Error -> {
                val detail = result.cause ?: result.statusCode?.let { "HTTP $it" } ?: "unknown error"
                Result.failure(IllegalStateException("Couldn't redeem the code ($detail)."))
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

    /** If this fails there is no session — and the caller has to know. */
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

            // The session is NOT cleared here, even though the original comment said it was only cleared on
            // an explicit rejection from the server.
            //
            // `getUserInfo` swallowed any exception and returned `null` (see
            // `KtorNextcloudAuthApi.getUserInfo`), so "the server rejected me" and "I could not reach the
            // server" arrived here **indistinguishable**. Result: starting the app without coverage deleted the
            // credentials from secure storage and sent the user to the login screen — losing anything pending
            // upload along the way. The catch below, the one that said "network failure, keep the session", was
            // **unreachable**.
            //
            // The `catch` below **now works**. `getUserInfo` propagates the network exception instead of
            // returning `null`, so reaching here with `isValid = false` means the server answered and said no —
            // and only then does it make sense for the caller to close the session.
            isValid
        } catch (e: Exception) {
            // The server could not be reached. The session is kept: this is an offline-first app and being
            // without network must not cost you the account or what you have not uploaded.
            logger.w(e) { "Could not validate the session (no network); keeping it for offline use" }
            true
        }
    }
    
    /**
     * The password is NEVER persisted here.
     *
     * Login already swaps the primary password for an **app password** (`getAppPassword`) and that is
     * what the session stores: it can be revoked from Nextcloud without touching the account. The
     * primary one, on the other hand, used to be kept in full and forever **just to fill in the form**
     * next time — a password that opens the user's mail, files and settings, living on the device in
     * exchange for saving them from typing it. And with backups that have no rules it also travels in
     * a device-to-device transfer.
     *
     * The server and the user are remembered, which is all that is needed to prefill. The deletion
     * happens here and not in the caller so that no future code path can skip it.
     */
    override suspend fun saveCredentials(credentials: SavedCredentials) = withContext(ioDispatcher) {
        try {
            val credentialsJson = json.encodeToString(
                SavedCredentials.serializer(),
                credentials.copy(password = "")
            )
            secureSettings.putString(KEY_SAVED_CREDENTIALS, credentialsJson)
            // No identity or password-shaped details in logs — Kermit emits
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
                    // Installation from before the fix: the primary password is already on disk.
                    // Stopping writing it is not enough, the one left behind has to be removed.
                    logger.w { "Found a saved password from an earlier version; deleting it" }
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
