package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// =============================================================================
// Test data factories
// =============================================================================

fun testAccount(
    id: String = "test-account",
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    displayName: String? = "Test User",
    email: String? = "test@example.com",
    appPassword: String = "app-password-123",
    avatarUrl: String? = null
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    displayName = displayName,
    email = email,
    appPassword = appPassword,
    avatarUrl = avatarUrl
)

fun testCredentials(
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    password: String = "password123",
    rememberCredentials: Boolean = true
) = SavedCredentials(
    serverUrl = serverUrl,
    username = username,
    password = password,
    rememberCredentials = rememberCredentials
)

// =============================================================================
// FakeAuthRepository
// =============================================================================

class FakeAuthRepository : AuthRepository {

    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var loginDirectResult: AuthResult = AuthResult.Success(testAccount())
    var startLoginFlowResult: AuthResult = AuthResult.Success(testAccount())
    var pollLoginFlowResult: PollResponse? = null
    var createAccountResult: NextcloudAccount = testAccount()
    var verifyServerResult: Boolean = true
    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true
    var savedCredentials: SavedCredentials? = null
    /** Null = it is a Nextcloud and answers from the address it is asked at. */
    var validateServerResult: ServerValidationResult? = null
    /** While it is not completed, the server does not answer. */
    var validateServerGate: CompletableDeferred<Unit>? = null
    var probeLoginEndpointResult: ServerValidationResult? = null

    fun validAt(serverUrl: String) = ServerValidationResult.Valid(
        serverUrl = serverUrl,
        version = "33.0.0",
        versionString = "33.0.0",
        productName = "Nextcloud",
    )

    val loginDirectCalls = mutableListOf<Triple<String, String, String>>()
    val startLoginFlowCalls = mutableListOf<String>()
    val pollLoginFlowCalls = mutableListOf<Pair<String, String>>()
    val saveSessionCalls = mutableListOf<NextcloudAccount>()
    val clearSessionCalls = mutableListOf<Unit>()
    val saveCredentialsCalls = mutableListOf<SavedCredentials>()
    val clearSavedCredentialsCalls = mutableListOf<Unit>()
    val validateServerCalls = mutableListOf<String>()
    val probeLoginEndpointCalls = mutableListOf<String>()

    /** Exchange of the one-time code for an app password. */
    val exchangeOneTimeCalls = mutableListOf<Triple<String, String, String>>()
    var exchangeOneTimeResult: Result<String> = Result.success("app-password-canjeada")

    override suspend fun exchangeOneTimePassword(
        serverUrl: String,
        loginName: String,
        oneTimePassword: String
    ): Result<String> {
        exchangeOneTimeCalls.add(Triple(serverUrl, loginName, oneTimePassword))
        return exchangeOneTimeResult
    }

    override suspend fun loginDirect(serverUrl: String, username: String, password: String): AuthResult {
        loginDirectCalls.add(Triple(serverUrl, username, password))
        return loginDirectResult
    }

    override suspend fun startLoginFlow(serverUrl: String): AuthResult {
        startLoginFlowCalls.add(serverUrl)
        return startLoginFlowResult
    }

    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? {
        pollLoginFlowCalls.add(pollEndpoint to token)
        return pollLoginFlowResult
    }

    /**
     * The fake builds the account **from what the `PollResponse` carries**, like the real one: the
     * QR password is used AS IS as the app password, without exchanging it. Always returning a
     * fixed account would hide exactly that.
     */
    val createAccountCalls = mutableListOf<PollResponse>()
    var overrideCreatedAccount: NextcloudAccount? = null

    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String, ownsAppPassword: Boolean): NextcloudAccount {
        createAccountCalls.add(pollResponse)
        return overrideCreatedAccount ?: createAccountResult.copy(
            serverUrl = pollResponse.server.ifBlank { originalServerUrl },
            username = pollResponse.loginName,
            appPassword = pollResponse.appPassword,
            ownsAppPassword = ownsAppPassword
        )
    }

    override suspend fun validateServer(serverUrl: String): ServerValidationResult {
        validateServerCalls.add(serverUrl)
        validateServerGate?.await()
        return validateServerResult ?: validAt(serverUrl)
    }

    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult {
        probeLoginEndpointCalls.add(pollEndpointUrl)
        return probeLoginEndpointResult ?: validAt(pollEndpointUrl)
    }

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession

    /** A test can make saving the session fail. */
    var saveSessionResult: Result<Unit> = Result.success(Unit)

    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        saveSessionCalls.add(account)
        if (saveSessionResult.isFailure) return saveSessionResult
        _sessionState.value = account
        return saveSessionResult
    }

    override suspend fun revokeAppPassword(account: NextcloudAccount) = Unit
    override suspend fun clearSession() {
        clearSessionCalls.add(Unit)
        _sessionState.value = null
    }

    var isAcceptedResult = true
    override suspend fun isAccepted(account: NextcloudAccount) = isAcceptedResult

    var localDataOwner: NextcloudAccount? = null
    override suspend fun localDataOwner(): NextcloudAccount? = localDataOwner
    override suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount) =
        localDataOwner?.let { it.username != account.username || it.serverUrl != account.serverUrl } ?: false
    override suspend fun setLocalDataOwner(account: NextcloudAccount?) { localDataOwner = account }

    /** If set, `validateSession` does not answer until it is completed: a server that cannot be reached. */
    var validateSessionGate: CompletableDeferred<Unit>? = null
    var validateSessionCalls = 0

    override suspend fun validateSession(): Boolean {
        validateSessionCalls++
        validateSessionGate?.await()
        return validateSessionResult
    }

    override suspend fun saveCredentials(credentials: SavedCredentials) {
        saveCredentialsCalls.add(credentials)
        savedCredentials = credentials
    }

    override suspend fun getSavedCredentials(): SavedCredentials? = savedCredentials

    override suspend fun clearSavedCredentials() {
        clearSavedCredentialsCalls.add(Unit)
        savedCredentials = null
    }
}

// =============================================================================
// FakeOfflineModule
// =============================================================================

/** @param pending what the account that was here before has not uploaded. */
class FakeOfflineModule(private val pending: () -> Int) : OfflineModule {
    override val name = "notes"
    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = Result.success(0)
    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = flowOf(pending())
    override suspend fun clearLocalData() {}
}
