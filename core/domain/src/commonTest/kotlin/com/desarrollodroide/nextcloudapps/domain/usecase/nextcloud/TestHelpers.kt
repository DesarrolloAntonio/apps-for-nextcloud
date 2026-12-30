package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.UserRepository
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.model.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    appPassword: String = "app-password-123"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    appPassword = appPassword
)

fun testCredentials(
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    password: String = "password123"
) = SavedCredentials(
    serverUrl = serverUrl,
    username = username,
    password = password
)

// =============================================================================
// FakeAuthRepository
// =============================================================================

class FakeAuthRepository : AuthRepository {

    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    var currentSessionInfoResult: SessionInfo? = null
    override fun currentSessionInfo(): SessionInfo? = currentSessionInfoResult

    var loginDirectResult: AuthResult = AuthResult.Success(testAccount())
    var startLoginFlowResult: AuthResult = AuthResult.Success(testAccount())
    var pollLoginFlowResult: PollResponse? = null
    var createAccountResult: NextcloudAccount = testAccount()
    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true
    var savedCredentials: SavedCredentials? = null

    val loginDirectCalls = mutableListOf<Triple<String, String, String>>()
    val startLoginFlowCalls = mutableListOf<String>()
    val pollLoginFlowCalls = mutableListOf<Pair<String, String>>()
    val saveSessionCalls = mutableListOf<NextcloudAccount>()
    val clearSessionCalls = mutableListOf<Unit>()
    val saveCredentialsCalls = mutableListOf<SavedCredentials>()
    val clearSavedCredentialsCalls = mutableListOf<Unit>()

    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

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

    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String, ownsAppPassword: Boolean): NextcloudAccount {
        return createAccountResult
    }

    var validateServerResult: com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            serverUrl = "https://cloud.example.com",
            version = "33.0.2.2",
            versionString = "33.0.2",
            productName = "Nextcloud",
        )
    val validateServerCalls = mutableListOf<String>()

    override suspend fun validateServer(
        serverUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult {
        validateServerCalls.add(serverUrl)
        return validateServerResult
    }

    var probeLoginEndpointResult: com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            serverUrl = "https://cloud.example.com",
            version = "",
            versionString = "",
            productName = "",
        )
    val probeLoginEndpointCalls = mutableListOf<String>()

    override suspend fun probeLoginEndpoint(
        pollEndpointUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult {
        probeLoginEndpointCalls.add(pollEndpointUrl)
        return probeLoginEndpointResult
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

    val revokedPasswords = mutableListOf<NextcloudAccount>()
    var onRevoke: () -> Unit = {}
    override suspend fun revokeAppPassword(account: NextcloudAccount) {
        onRevoke()
        revokedPasswords += account
    }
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


    override suspend fun validateSession(): Boolean = validateSessionResult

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

/** @param diary where it writes down what it is asked for, to see the order among several. */
class FakeOfflineModule(
    override val name: String,
    override val isFilledByReading: Boolean = false,
    private val diary: MutableList<String> = mutableListOf()
) : OfflineModule {
    var waiting = 0
    var waitingForTheUser = 0
    var uploaded: () -> Result<Int> = { Result.success(0) }
    var onClear: () -> Unit = {}

    var uploads = 0
        private set
    var clears = 0
        private set

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        uploads++
        diary += "upload $name"
        return uploaded()
    }

    override fun observePendingCount(account: NextcloudAccount) = flowOf(waiting)
    override fun observeOnlyHereCount(account: NextcloudAccount) = flowOf(waiting + waitingForTheUser)

    override suspend fun clearLocalData() {
        // As the database does: nothing is done for whoever has been cancelled.
        currentCoroutineContext().ensureActive()
        clears++
        diary += "clear $name"
        onClear()
    }
}

// =============================================================================
// FakeUserRepository
// =============================================================================

class FakeUserRepository : UserRepository {

    var searchUsersResult: Result<List<User>> = Result.success(emptyList())
    val searchUsersCalls = mutableListOf<Triple<NextcloudAccount, String, Int>>()

    override suspend fun searchUsers(account: NextcloudAccount, query: String, limit: Int): Result<List<User>> {
        searchUsersCalls.add(Triple(account, query, limit))
        return searchUsersResult
    }
}
