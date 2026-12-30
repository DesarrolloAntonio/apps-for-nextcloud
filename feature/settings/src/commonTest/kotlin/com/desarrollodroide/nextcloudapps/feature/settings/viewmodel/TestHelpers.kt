package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import com.desarrollodroide.nextcloudapps.model.ThemeMode
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// Fakes are not shared between modules (test source sets cannot see each other), so Settings carries its own, cut down
// to what `SettingsViewModel` uses: appearance settings, the session, logout and what is waiting in each module.

// =============================================================================
// Test data factories
// =============================================================================

fun testAccount(
    id: String = "test-account",
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    displayName: String? = "Test User",
    appPassword: String = "app-password-123"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    displayName = displayName,
    email = null,
    appPassword = appPassword,
    avatarUrl = null
)

// =============================================================================
// FakeSettingsRepository
// =============================================================================

class FakeSettingsRepository(
    initialTheme: ThemeMode = ThemeMode.AUTO,
    initialDynamicColors: Boolean = true,
    initialSeedColor: Int? = null,
    initialBlur: Boolean = true
) : SettingsRepository {
    val theme = MutableStateFlow(initialTheme)
    val dynamicColors = MutableStateFlow(initialDynamicColors)
    val seedColor = MutableStateFlow(initialSeedColor)
    val useBlurEffects = MutableStateFlow(initialBlur)
    private val compactView = MutableStateFlow(false)
    private val notesListStyle = MutableStateFlow(NotesListStyle.COMPACT)

    /** Every write in order, to check what was touched and what was not. */
    val setThemeModeCalls = mutableListOf<ThemeMode>()
    val setUseDynamicColorsCalls = mutableListOf<Boolean>()
    val setSeedColorCalls = mutableListOf<Int?>()
    val setUseBlurEffectsCalls = mutableListOf<Boolean>()

    override fun getThemeMode(): StateFlow<ThemeMode> = theme
    override suspend fun setThemeMode(themeMode: ThemeMode) {
        setThemeModeCalls += themeMode
        theme.value = themeMode
    }
    override fun getUseDynamicColors(): StateFlow<Boolean> = dynamicColors
    override suspend fun setUseDynamicColors(useDynamicColors: Boolean) {
        setUseDynamicColorsCalls += useDynamicColors
        dynamicColors.value = useDynamicColors
    }
    override fun getSeedColor(): StateFlow<Int?> = seedColor
    override suspend fun setSeedColor(seedColor: Int?) {
        setSeedColorCalls += seedColor
        this.seedColor.value = seedColor
    }
    override fun getUseBlurEffects(): StateFlow<Boolean> = useBlurEffects
    override suspend fun setUseBlurEffects(useBlurEffects: Boolean) {
        setUseBlurEffectsCalls += useBlurEffects
        this.useBlurEffects.value = useBlurEffects
    }

    override fun getNotesListStyle(): StateFlow<NotesListStyle> = notesListStyle
    override suspend fun setNotesListStyle(style: NotesListStyle) { notesListStyle.value = style }
}

// =============================================================================
// FakeAuthRepository (just enough for SessionUseCase)
// =============================================================================

class FakeAuthRepository : AuthRepository {
    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var currentSession: NextcloudAccount?
        get() = _sessionState.value
        set(value) { _sessionState.value = value }
    var clearSessionCalls = 0

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession
    override suspend fun revokeAppPassword(account: NextcloudAccount) = Unit
    override suspend fun clearSession() {
        clearSessionCalls++
        _sessionState.value = null
        currentSession = null
    }

    override suspend fun validateSession(): Boolean = true
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    var isAcceptedResult = true
    override suspend fun isAccepted(account: NextcloudAccount) = isAcceptedResult

    var localDataOwner: NextcloudAccount? = null
    override suspend fun localDataOwner(): NextcloudAccount? = localDataOwner
    override suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount) =
        localDataOwner?.let { it.username != account.username || it.serverUrl != account.serverUrl } ?: false
    override suspend fun setLocalDataOwner(account: NextcloudAccount?) { localDataOwner = account }

    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())
    override suspend fun loginDirect(serverUrl: String, username: String, password: String) =
        AuthResult.Error(UiText.Raw("Not implemented in fake"))
    override suspend fun startLoginFlow(serverUrl: String) =
        AuthResult.Error(UiText.Raw("Not implemented in fake"))
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String, ownsAppPassword: Boolean) =
        testAccount()

    override suspend fun validateServer(serverUrl: String): ServerValidationResult =
        ServerValidationResult.Valid(serverUrl, "33.0.0", "33.0.0", "Nextcloud")
    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult =
        ServerValidationResult.Valid(pollEndpointUrl, "33.0.0", "33.0.0", "Nextcloud")
    override suspend fun saveCredentials(credentials: SavedCredentials) {}
    override suspend fun getSavedCredentials(): SavedCredentials? = null
    override suspend fun clearSavedCredentials() {}
}

// =============================================================================
// FakeOfflineModule
// =============================================================================

class FakeOfflineModule(override val name: String) : OfflineModule {
    val pendingCount = MutableStateFlow(0)
    val observedAccounts = mutableListOf<NextcloudAccount>()
    var clearLocalDataCalls = 0

    /** A cleanup step that blows up. */
    var clearLocalDataThrows = false

    /** If set, deleting its data does not finish until the test completes it. */
    var clearLocalDataGate: CompletableDeferred<Unit>? = null

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = Result.success(0)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> {
        observedAccounts += account
        return pendingCount
    }

    override suspend fun clearLocalData() {
        clearLocalDataCalls++
        clearLocalDataGate?.await()
        if (clearLocalDataThrows) throw IllegalStateException("the database of $name cannot be deleted")
    }
}
