package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.because
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

class AuthRepositoryImpl(
    private val authApi: NextcloudAuthApi,
    private val secureSettings: SecureSettings,
    private val networkSession: NextcloudNetworkSession,
    private val ioDispatcher: CoroutineDispatcher,
    private val json: Json = Json {
        ignoreUnknownKeys = true
    }
) : AuthRepository {

    private val logger = Logger.withTag("AuthRepositoryImpl")

    companion object {
        private const val KEY_CURRENT_SESSION = "nextcloud_session_secure"
        private const val KEY_SAVED_CREDENTIALS = "saved_credentials_secure"
        private const val KEY_LOCAL_DATA_OWNER = "local_data_owner"

        /** The user is waiting for the session to close. */
        private const val REVOKE_TIMEOUT_MS = 5_000L
    }

    /** So that a session being read does not come back after it has been closed. */
    private val sessionMutex = Mutex()

    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState.asStateFlow()
    override val sessionRejected: StateFlow<Boolean> get() = networkSession.rejected

    override fun currentSessionInfo(): SessionInfo? =
        networkSession.getSessionInfo().takeIf { networkSession.hasSession() }

    init {
        loadSessionFromSettings()
    }

    private fun loadSessionFromSettings() {
        val account = readStoredSession() ?: return
        open(account)
        if (secureSettings.getString(KEY_LOCAL_DATA_OWNER) == null) {
            secureSettings.putString(KEY_LOCAL_DATA_OWNER, account.dataOwner())
        }
        logger.d { "Session loaded from secure storage: ${account.username}@${account.serverUrl}" }
    }

    private fun readStoredSession(): NextcloudAccount? {
        val sessionJson = secureSettings.getString(KEY_CURRENT_SESSION) ?: return null
        return try {
            json.decodeFromString(NextcloudAccount.serializer(), sessionJson)
        } catch (e: Exception) {
            logger.e(e) { "Error reading the saved session from secure storage" }
            null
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
                Result.failure(NotPossibleException(UiMessage.LOGIN_CODE_NOT_RECOGNISED))
            AppPasswordResult.TwoFactorRequired ->
                // A 403 here is NOT 2FA: the server says the session does not come from a one-time token, so
                // that code has already been spent.
                Result.failure(OneTimeCodeAlreadyUsedException())
            is AppPasswordResult.Error -> {
                val detail = result.cause ?: result.statusCode?.let { "HTTP $it" } ?: UiMessage.UNKNOWN_ERROR.text()
                Result.failure(NotPossibleException(UiMessage.LOGIN_CODE_NOT_REDEEMED_BECAUSE.text(detail)))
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
                return@withContext AuthResult.Error(UiMessage.SERVER_NOT_NEXTCLOUD.text())
            }
            
            when (val passwordResult = authApi.getAppPassword(serverUrl, username, password)) {
                is AppPasswordResult.Success -> {
                    val appPassword = passwordResult.response.apppassword
                    val userInfo = authApi.getUserInfo(serverUrl, username, appPassword)

                    val account = NextcloudAccount(
                        id = accountIdOf(serverUrl, username),
                        serverUrl = serverUrl,
                        username = username,
                        displayName = userInfo?.displayName ?: username,
                        email = userInfo?.email,
                        appPassword = appPassword,
                        avatarUrl = avatarUrl(serverUrl, uid = userInfo?.id ?: username),
                        ownsAppPassword = true,
                        userId = userInfo?.id
                    )

                    networkSession.initializeSession(
                        serverUrl = serverUrl,
                        username = username,
                        appPassword = appPassword,
                        userId = account.userId
                    )

                    logger.d { "Direct login successful for: $username" }
                    AuthResult.Success(account)
                }
                AppPasswordResult.InvalidCredentials -> {
                    logger.d { "Direct login rejected (401) — wrong username or password" }
                    AuthResult.Error(UiMessage.LOGIN_WRONG_PASSWORD.text())
                }
                AppPasswordResult.TwoFactorRequired -> {
                    logger.d { "Direct login refused (403) — 2FA required, user needs Login Flow v2" }
                    AuthResult.Error(UiMessage.LOGIN_NEEDS_2FA.text())
                }
                is AppPasswordResult.Error -> {
                    val detail = passwordResult.cause
                        ?: passwordResult.statusCode?.let { "HTTP $it" }
                        ?: UiMessage.UNKNOWN_ERROR.text()
                    logger.w { "Direct login failed: $detail" }
                    AuthResult.Error(UiMessage.LOGIN_FAILED_BECAUSE.text(detail))
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Login error" }
            AuthResult.Error(e.uiText(UiMessage.LOGIN_FAILED))
        }
    }
    
    override suspend fun startLoginFlow(serverUrl: String): AuthResult = 
        withContext(ioDispatcher) {
            try {
                val normalizedUrl = serverUrl.removeSuffix("/")
                
                logger.d { "Starting login flow v2 with URL: $normalizedUrl" }
                
                val flowResponse = authApi.startLoginFlow(normalizedUrl)
                logger.d { "Login Flow started successfully" }
                
                AuthResult.Requires2FA(
                    loginFlowUrl = flowResponse.login,
                    pollData = flowResponse.poll
                )
            } catch (e: Exception) {
                logger.e(e) { "Failed to start login flow" }
                AuthResult.Error(UiMessage.LOGIN_NOT_STARTED.because(e))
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
        sessionMutex.withLock {
            readStoredSession()?.also { account ->
                // The secure storage may not have been readable when the app started: a phone that has been restarted
                // and not unlocked yet. Whoever observes the session has to find out too.
                if (!networkSession.hasSession()) open(account)
            }
        }
    }

    private fun open(account: NextcloudAccount) {
        networkSession.initializeSession(
            serverUrl = account.serverUrl,
            username = account.username,
            appPassword = account.appPassword,
            userId = account.userId
        )
        _sessionState.value = account
    }

    /** If this fails there is no session — and the caller has to know. */
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> = withContext(ioDispatcher) {
        try {
            sessionMutex.withLock { store(account) }
            logger.d { "Session saved securely for: ${account.username}@${account.serverUrl}" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Error saving session to secure storage" }
            Result.failure(e)
        }
    }

    private fun store(account: NextcloudAccount) {
        secureSettings.putString(KEY_CURRENT_SESSION, json.encodeToString(NextcloudAccount.serializer(), account))
        open(account)
    }

    override suspend fun clearSession() = withContext(ioDispatcher) {
        sessionMutex.withLock {
            secureSettings.remove(KEY_CURRENT_SESSION)
            networkSession.clearSession()
            _sessionState.value = null
        }
        logger.d { "Session cleared from secure storage" }
    }

    override suspend fun revokeAppPassword(account: NextcloudAccount) = withContext(ioDispatcher) {
        if (!account.ownsAppPassword) return@withContext
        try {
            val revoked = withTimeoutOrNull(REVOKE_TIMEOUT_MS) {
                authApi.deleteAppPassword(account.serverUrl, account.username, account.appPassword)
            }
            if (revoked != true) logger.w { "The app password is still valid on the server" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "The app password is still valid on the server" }
        }
    }

    private fun NextcloudAccount.dataOwner() = "$username@$serverUrl"

    override suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount): Boolean = withContext(ioDispatcher) {
        val owner = secureSettings.getString(KEY_LOCAL_DATA_OWNER)
        owner != null && owner != account.dataOwner()
    }

    override suspend fun localDataOwner(): NextcloudAccount? = withContext(ioDispatcher) {
        val owner = secureSettings.getString(KEY_LOCAL_DATA_OWNER) ?: return@withContext null
        // The name can be an e-mail address.
        val username = owner.substringBeforeLast('@')
        val serverUrl = owner.substringAfterLast('@')
        NextcloudAccount(
            id = accountIdOf(serverUrl, username),
            serverUrl = serverUrl,
            username = username,
            appPassword = "",
            displayName = username
        )
    }

    private fun accountIdOf(serverUrl: String, username: String) = "${serverUrl}_$username".hashCode().toString()

    override suspend fun setLocalDataOwner(account: NextcloudAccount?) = withContext(ioDispatcher) {
        if (account == null) secureSettings.remove(KEY_LOCAL_DATA_OWNER)
        else secureSettings.putString(KEY_LOCAL_DATA_OWNER, account.dataOwner())
    }

    override suspend fun createAccountFromPollResponse(
        pollResponse: PollResponse,
        originalServerUrl: String,
        ownsAppPassword: Boolean
    ): NextcloudAccount = withContext(ioDispatcher) {
        val serverUrl = pollResponse.server.ifBlank { originalServerUrl }.orSecure(originalServerUrl)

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
            id = accountIdOf(serverUrl, pollResponse.loginName),
            serverUrl = serverUrl,
            username = pollResponse.loginName,
            displayName = userInfo?.displayName ?: pollResponse.loginName,
            email = userInfo?.email,
            appPassword = pollResponse.appPassword,
            avatarUrl = avatarUrl(serverUrl, uid = userInfo?.id ?: pollResponse.loginName),
            ownsAppPassword = ownsAppPassword,
            userId = userInfo?.id
        )
    }

    private fun avatarUrl(serverUrl: String, uid: String) = "$serverUrl/index.php/avatar/$uid/128"
    
    /**
     * Behind a proxy that Nextcloud has not been told about, it believes that it is served over `http://` and says so.
     * If it is the address that has just worked with encryption, [known], it is that one.
     */
    private fun String.orSecure(known: String): String =
        if (known.startsWith("https://") && removePrefix("http://") == known.removePrefix("https://")) known else this

    override suspend fun validateSession(): Boolean = withContext(ioDispatcher) {
        val session = getCurrentSession()
        if (session == null) {
            logger.d { "No session found" }
            return@withContext false
        }
        isAccepted(session)
    }

    override suspend fun isAccepted(account: NextcloudAccount): Boolean = withContext(ioDispatcher) {
        try {
            val userInfo = authApi.getUserInfo(
                account.serverUrl,
                account.username,
                account.appPassword
            )

            val isValid = userInfo != null
            logger.d { "Session validation: ${if (isValid) "valid" else "invalid"}" }
            if (userInfo != null) keepUserId(account, userInfo.id)

            // `getUserInfo` throws if the server cannot be reached, so a `false` means that it answered and
            // said no. The session is not cleared here: that is for the caller to decide.
            isValid
        } catch (e: Exception) {
            // The server could not be reached: being without network must not cost the user the account or
            // what has not been uploaded.
            logger.w(e) { "Could not validate the session (no network); keeping it for offline use" }
            true
        }
    }
    
    /**
     * The sessions that do not say the id of the user get it as soon as the server does. [account] may not be the one
     * that is open: it can be signing in, or have been closed since the server was asked.
     */
    private suspend fun keepUserId(account: NextcloudAccount, userId: String) {
        if (account.userId != null) return
        suspendRunCatching {
            sessionMutex.withLock {
                if (readStoredSession() == account) {
                    store(account.copy(userId = userId, avatarUrl = avatarUrl(account.serverUrl, userId)))
                }
            }
        }.onFailure { logger.w(it) { "Could not store the id of the user; it will be asked for again" } }
    }

    /**
     * The password is NEVER persisted here.
     *
     * Login already swaps the primary password for an **app password** (`getAppPassword`) and that is
     * what the session stores: it can be revoked from Nextcloud without touching the account. Here only
     * the server and the user are remembered, to prefill the form. The password is cleared here and not
     * in the caller so that no code path can skip it.
     */
    override suspend fun saveCredentials(credentials: SavedCredentials) = withContext(ioDispatcher) {
        try {
            val credentialsJson = json.encodeToString(
                SavedCredentials.serializer(),
                credentials.copy(password = "")
            )
            secureSettings.putString(KEY_SAVED_CREDENTIALS, credentialsJson)
            logger.d { "Credentials saved securely" }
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
                    // Data stored by the first versions may still carry it. Not writing it is not enough: it
                    // has to be removed.
                    logger.w { "Found a saved password; deleting it" }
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
}
