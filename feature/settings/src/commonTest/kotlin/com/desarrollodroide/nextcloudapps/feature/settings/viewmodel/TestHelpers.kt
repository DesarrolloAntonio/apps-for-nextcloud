package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

// Los fakes no se comparten entre módulos (los source sets de test no se ven de uno a otro), así
// que Settings lleva los suyos. Copiados de los de login/notes, recortados a lo que usa
// `SettingsViewModel`: ajustes de apariencia, la sesión, el logout y los cuatro contadores de
// pendientes.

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

    /** Cada escritura en orden, para comprobar qué se ha tocado y qué no. */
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
    override fun getCompactView(): StateFlow<Boolean> = compactView
    override suspend fun setCompactView(compactView: Boolean) { this.compactView.value = compactView }
    override fun getNotesListStyle(): StateFlow<NotesListStyle> = notesListStyle
    override suspend fun setNotesListStyle(style: NotesListStyle) { notesListStyle.value = style }
}

// =============================================================================
// FakeAuthRepository (lo justo para SessionUseCase)
// =============================================================================

class FakeAuthRepository : AuthRepository {
    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var currentSession: NextcloudAccount? = null
    var clearSessionCalls = 0

    override suspend fun getCurrentSession(): NextcloudAccount? = currentSession
    override suspend fun clearSession() {
        clearSessionCalls++
        _sessionState.value = null
        currentSession = null
    }

    override suspend fun validateSession(): Boolean = true
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override suspend fun clearPersistedSession() {}
    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())
    override suspend fun loginDirect(serverUrl: String, username: String, password: String) =
        AuthResult.Error("Not implemented in fake")
    override suspend fun startLoginFlow(serverUrl: String) =
        AuthResult.Error("Not implemented in fake")
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String) =
        testAccount()
    override suspend fun verifyServer(serverUrl: String) = true
    override suspend fun validateServer(serverUrl: String): ServerValidationResult =
        ServerValidationResult.Valid("33.0.0", "33.0.0", "Nextcloud")
    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult =
        ServerValidationResult.Valid("33.0.0", "33.0.0", "Nextcloud")
    override suspend fun saveCredentials(credentials: SavedCredentials) {}
    override suspend fun getSavedCredentials(): SavedCredentials? = null
    override suspend fun clearSavedCredentials() {}
    override suspend fun updateRememberCredentialsState(remember: Boolean) {}
}

// =============================================================================
// Minimal FakeBoardRepository (sólo para SessionUseCase.logout)
// =============================================================================

class MinimalFakeBoardRepository : BoardRepository {
    var clearLocalCacheCalls = 0

    /** COMMON-7: un paso de la limpieza que revienta. */
    var clearLocalCacheThrows = false

    /** Si está puesto, borrar la base de Deck no termina hasta que el test lo complete. */
    var clearLocalCacheGate: CompletableDeferred<Unit>? = null

    override suspend fun clearLocalCache() {
        clearLocalCacheCalls++
        clearLocalCacheGate?.await()
        if (clearLocalCacheThrows) throw IllegalStateException("la base de Deck no se deja borrar")
    }
    override suspend fun clearBoardsCache() {}

    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<Board>())
    override fun observeBoard(account: NextcloudAccount, boardId: Int) = flowOf<Board?>(null)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board? = null
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(false)
    override suspend fun hasPendingOperations() = false
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) =
        Result.failure<Board>(NotImplementedError())
    override suspend fun updateBoard(
        account: NextcloudAccount,
        boardId: Int,
        request: com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
    ) = Result.failure<Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Int,
        withCards: Boolean,
        withAssignments: Boolean,
        withLabels: Boolean,
        withDueDate: Boolean,
        moveCardsToLeftStack: Boolean,
        restoreArchivedCards: Boolean
    ) = Result.failure<Board>(NotImplementedError())
    override suspend fun hasCachedBoards() = false
    override suspend fun getPendingCreateBoards() = emptyList<Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<Board>()
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {}
    override suspend fun markBoardAsSynced(boardId: Int) {}
    override suspend fun undoPendingBoardDelete(boardId: Int) {}
    override suspend fun deletePendingBoard(boardId: Int) {}
    override suspend fun getPendingCreateBoardsCount() = 0
    override suspend fun getPendingUpdateBoardsCount() = 0
    override suspend fun getPendingDeleteBoardsCount() = 0
    override fun observePendingCreateBoards() = flowOf(emptyList<Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<Board>())
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, userName: String) = Result.success(Unit)
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int) = Result.success(Unit)
    override suspend fun updateBoardPermissions(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ) = Result.success(Unit)
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String) =
        Result.success(Unit)
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun updateLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int,
        title: String,
        color: String
    ) =
        Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.success(Unit)
    override suspend fun getPendingCreateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun replacePendingLabel(
        oldId: Int,
        newLabel: com.desarrollodroide.nextcloudapps.model.deck.Label
    ) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    override fun observePendingCreateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override suspend fun getBoardActivity(boardId: Int) =
        Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
    override suspend fun getCardActivity(cardId: Int) =
        Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
}

// =============================================================================
// Minimal FakeNewsRepository (sólo para SessionUseCase.logout)
// =============================================================================

class MinimalFakeNewsRepository : NewsRepository {
    var clearLocalCacheCalls = 0

    override suspend fun clearLocalCache() { clearLocalCacheCalls++ }

    override suspend fun getFolders(account: NextcloudAccount) = Result.success(emptyList<NewsFolder>())
    override suspend fun createFolder(account: NextcloudAccount, name: String) =
        Result.failure<NewsFolder>(NotImplementedError())
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long) = Result.success(Unit)
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String) = Result.success(Unit)
    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long) =
        Result.success(Unit)
    override suspend fun getFeeds(account: NextcloudAccount) = Result.success(emptyList<NewsFeed>())
    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?) =
        Result.failure<NewsFeed>(NotImplementedError())
    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long) = Result.success(Unit)
    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?) = Result.success(Unit)
    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String) = Result.success(Unit)
    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long) =
        Result.success(Unit)
    override suspend fun getItems(
        account: NextcloudAccount,
        batchSize: Int,
        offset: Long,
        type: NewsItemType,
        id: Long,
        getRead: Boolean,
        oldestFirst: Boolean
    ) = Result.success(emptyList<NewsItem>())
    override suspend fun getUnreadItems(account: NextcloudAccount) = Result.success(emptyList<NewsItem>())
    override suspend fun getStarredItems(account: NextcloudAccount) = Result.success(emptyList<NewsItem>())
    override suspend fun getUpdatedItems(account: NextcloudAccount, lastModified: Long, type: NewsItemType, id: Long) =
        Result.success(emptyList<NewsItem>())
    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>) =
        Result.success(Unit)
    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long) = Result.success(Unit)
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> =
        Result.success(Unit)
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long) = null
    override suspend fun getVersion(account: NextcloudAccount) = Result.success("15.3.0")
    override suspend fun getStatus(account: NextcloudAccount) =
        Result.success(NewsStatus("15.3.0", NewsWarnings(false, false)))
    override fun observeFolders(account: NextcloudAccount) = flowOf(emptyList<NewsFolder>())
    override fun observeFeeds(account: NextcloudAccount) = flowOf(emptyList<NewsFeed>())
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long) = flowOf(emptyList<NewsItem>())
    override fun observeUnreadItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredCount(account: NextcloudAccount) = flowOf(0)
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((itemsSynced: Int) -> Unit)?) =
        Result.success(Unit)
    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long) = Result.success(Unit)
}

// =============================================================================
// Los cuatro contadores de pendientes (ObservePendingOfflineChangesUseCase)
// =============================================================================

/** Deck: la cola es global, no va por cuenta. */
class FakeDeckSyncManager : SyncManager {
    val pendingCount = MutableStateFlow(0)

    override suspend fun syncPendingOperations(account: NextcloudAccount, serverBoards: MutableList<Board>?) =
        Result.success(0)
    override suspend fun getPendingSyncCount() = pendingCount.value
    override fun observePendingSyncCount(): Flow<Int> = pendingCount
    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> = flowOf(emptyList())
}

class FakeNotesSyncManager : NotesSyncManagerContract {
    val pendingCount = MutableStateFlow(0)
    val observedAccounts = mutableListOf<NextcloudAccount>()

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = Result.success(0)
    override suspend fun pullUpdates(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override suspend fun performFullSync(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> {
        observedAccounts += account
        return pendingCount
    }
    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> = flowOf(emptySet())
    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> = flowOf(0)
}

class FakeBookmarksSyncManager : BookmarksSyncManagerContract {
    val pendingCount = MutableStateFlow(0)
    override val lastPushErrors: List<String> = emptyList()

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = Result.success(0)
    override suspend fun pullUpdates(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override suspend fun performFullSync(account: NextcloudAccount): Result<Unit> = Result.success(Unit)
    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = pendingCount
}

/** News va por `account.id`, no por la cuenta entera. */
class FakeNewsSyncManager : NewsSyncManagerContract {
    val pendingCount = MutableStateFlow(0)
    val observedAccountIds = mutableListOf<String>()

    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean): Result<Int> =
        Result.success(0)
    override suspend fun pullUpdates(accountId: String): Result<Unit> = Result.success(Unit)
    override suspend fun performFullSync(accountId: String): Result<Unit> = Result.success(Unit)
    override fun observePendingSyncCount(accountId: String): Flow<Int> {
        observedAccountIds += accountId
        return pendingCount
    }
}
