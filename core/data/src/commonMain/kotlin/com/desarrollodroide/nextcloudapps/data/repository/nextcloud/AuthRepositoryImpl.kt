package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class AuthRepositoryImpl(
    private val authApi: NextcloudAuthApi,
    private val settings: Settings,
    private val networkSession: NextcloudNetworkSession,
    private val ioDispatcher: CoroutineDispatcher,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        prettyPrint = true
    }
) : AuthRepository {
    
    private val logger = Logger.withTag("AuthRepositoryImpl")
    
    companion object {
        private const val KEY_CURRENT_SESSION = "nextcloud_session"
        private const val KEY_SAVED_CREDENTIALS = "saved_credentials"
    }
    
    init {
        loadSessionFromSettings()
    }
    
    private fun loadSessionFromSettings() {
        val sessionJson = settings.getStringOrNull(KEY_CURRENT_SESSION)
        if (sessionJson != null) {
            try {
                val account = json.decodeFromString(NextcloudAccount.serializer(), sessionJson)
                networkSession.initializeSession(
                    serverUrl = account.serverUrl,
                    username = account.username,
                    appPassword = account.appPassword
                )
                logger.d { "Session loaded: ${account.username}@${account.serverUrl}" }
            } catch (e: Exception) {
                logger.e(e) { "Error loading session from settings" }
                networkSession.clearSession()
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
            
            val appPasswordResponse = authApi.getAppPassword(serverUrl, username, password)
            
            if (appPasswordResponse != null) {
                val userInfo = authApi.getUserInfo(
                    serverUrl, 
                    username, 
                    appPasswordResponse.apppassword
                )
                
                val account = NextcloudAccount(
                    id = "${serverUrl}_${username}".hashCode().toString(),
                    serverUrl = serverUrl,
                    username = username,
                    displayName = userInfo?.displayName ?: username,
                    email = userInfo?.email,
                    appPassword = appPasswordResponse.apppassword,
                    avatarUrl = "$serverUrl/index.php/avatar/${username}/128"
                )
                
                networkSession.initializeSession(
                    serverUrl = serverUrl,
                    username = username,
                    appPassword = appPasswordResponse.apppassword
                )
                
                logger.d { "Direct login successful for: $username" }
                AuthResult.Success(account)
            } else {
                logger.d { "Direct login failed (2FA enabled), user needs Login Flow v2" }
                AuthResult.Error("This account requires 2FA. Please use the standard login flow.")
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
    
    override suspend fun getCurrentSession(): NextcloudAccount? = withContext(ioDispatcher) {
        if (!networkSession.hasSession()) {
            val sessionJson = settings.getStringOrNull(KEY_CURRENT_SESSION)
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
                    logger.e(e) { "Error parsing saved session" }
                    return@withContext null
                }
            }
            return@withContext null
        }
        
        val sessionJson = settings.getStringOrNull(KEY_CURRENT_SESSION)
        return@withContext if (sessionJson != null) {
            try {
                json.decodeFromString(NextcloudAccount.serializer(), sessionJson)
            } catch (e: Exception) {
                logger.e(e) { "Error parsing saved session" }
                null
            }
        } else {
            null
        }
    }
    
    override suspend fun saveSession(account: NextcloudAccount) = withContext(ioDispatcher) {
        try {
            val sessionJson = json.encodeToString(NextcloudAccount.serializer(), account)
            settings.putString(KEY_CURRENT_SESSION, sessionJson)
            
            networkSession.initializeSession(
                serverUrl = account.serverUrl,
                username = account.username,
                appPassword = account.appPassword
            )
            
            logger.d { "Session saved for: ${account.username}@${account.serverUrl}" }
        } catch (e: Exception) {
            logger.e(e) { "Error saving session" }
        }
    }
    
    override suspend fun clearSession() = withContext(ioDispatcher) {
        settings.remove(KEY_CURRENT_SESSION)
        networkSession.clearSession()
        logger.d { "Session cleared" }
    }
    
    override suspend fun clearPersistedSession() = withContext(ioDispatcher) {
        settings.remove(KEY_CURRENT_SESSION)
        logger.d { "Persisted session cleared (keeping runtime session)" }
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

            if (!isValid) {
                // Only clear if server explicitly rejected (401/403), not network error
                clearSession()
            }

            isValid
        } catch (e: Exception) {
            // Network error - don't clear session, assume still valid for offline use
            logger.w(e) { "Error validating session (network issue?), keeping session for offline use" }
            true
        }
    }
    
    override suspend fun saveCredentials(credentials: SavedCredentials) = withContext(ioDispatcher) {
        try {
            val credentialsJson = json.encodeToString(SavedCredentials.serializer(), credentials)
            settings.putString(KEY_SAVED_CREDENTIALS, credentialsJson)
            logger.d { "Credentials saved for: ${credentials.username}@${credentials.serverUrl}" }
        } catch (e: Exception) {
            logger.e(e) { "Error saving credentials" }
        }
    }
    
    override suspend fun getSavedCredentials(): SavedCredentials? = withContext(ioDispatcher) {
        val credentialsJson = settings.getStringOrNull(KEY_SAVED_CREDENTIALS)
        return@withContext if (credentialsJson != null) {
            try {
                json.decodeFromString(SavedCredentials.serializer(), credentialsJson)
            } catch (e: Exception) {
                logger.e(e) { "Error parsing saved credentials" }
                null
            }
        } else {
            null
        }
    }
    
    override suspend fun clearSavedCredentials() = withContext(ioDispatcher) {
        settings.remove(KEY_SAVED_CREDENTIALS)
        logger.d { "Saved credentials cleared" }
    }
    
    override suspend fun updateRememberCredentialsState(remember: Boolean) = withContext(ioDispatcher) {
        val credentials = getSavedCredentials()
        if (credentials != null) {
            saveCredentials(credentials.copy(rememberCredentials = remember))
            logger.d { "Updated remember credentials state to: $remember" }
        }
    }
}
