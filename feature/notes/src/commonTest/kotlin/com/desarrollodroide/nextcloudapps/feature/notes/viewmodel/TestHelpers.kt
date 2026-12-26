package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.ThemeMode
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.RefusedNoteChange
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.news.*
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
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
    appPassword: String = "app-password-123"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    appPassword = appPassword
)

fun testNote(
    id: Int = 1,
    title: String = "Note $id",
    content: String = "content $id",
    category: String = "",
    favorite: Boolean = false,
    modified: Long = 1000L,
    etag: String = "etag-$id"
) = Note(
    id = id,
    title = title,
    content = content,
    category = category,
    favorite = favorite,
    modified = modified,
    etag = etag
)

// =============================================================================
// FakeNotesRepository
// =============================================================================

data class UpdateNoteCall(
    val noteId: Int,
    val title: String?,
    val content: String?,
    val category: String?,
    val favorite: Boolean?
)

data class SavedDraft(val noteId: Int?, val draft: NoteDraft, val opened: NoteDraft?)

class FakeNotesRepository : NotesRepository {

    /** Backing flow for [observeNotes] — push values to simulate Room emissions. */
    val notesFlow = MutableStateFlow<List<Note>>(emptyList())

    var getNotesResult: Result<List<Note>> = Result.success(emptyList())
    var createNoteResult: Result<Note>? = null
    var updateNoteResult: Result<Note>? = null
    var deleteNoteResult: Result<Unit> = Result.success(Unit)

    val getNotesCalls = mutableListOf<String?>() // category param
    var getNotesGate: CompletableDeferred<Unit>? = null
    val createNoteCalls = mutableListOf<String>() // title
    val createNoteArgs = mutableListOf<Triple<String, String, String>>() // title, content, category
    val updateNoteCalls = mutableListOf<UpdateNoteCall>()
    val deleteNoteCalls = mutableListOf<Int>()
    var clearLocalCacheCalls = 0

    override fun observeNotes(account: NextcloudAccount): Flow<List<Note>> = notesFlow

    override suspend fun clearLocalCache() {
        clearLocalCacheCalls++
    }

    override suspend fun getNotes(
        account: NextcloudAccount,
        category: String?
    ): Result<List<Note>> {
        getNotesCalls.add(category)
        // Like the real one, which returns the cancellation as one more failure.
        try { getNotesGate?.await() } catch (e: CancellationException) { return Result.failure(e) }
        return getNotesResult
    }

    /** Ids requested from [getNote], in order. */
    val getNoteCalls = mutableListOf<Int>()

    /** If set, [getNote] answers this (the server version) instead of the cache one. */
    var getNoteResult: Result<Note>? = null

    /** What happens on the device while the server is being asked for the note. */
    var duringGetNote: () -> Unit = {}

    override suspend fun getNote(account: NextcloudAccount, noteId: Int): Result<Note> {
        getNoteCalls.add(noteId)
        duringGetNote()
        return getNoteResult
            ?: Result.success(notesFlow.value.firstOrNull { it.id == noteId } ?: testNote(id = noteId))
    }

    override suspend fun createNote(
        account: NextcloudAccount,
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): Result<Note> {
        createNoteCalls.add(title)
        createNoteArgs.add(Triple(title, content, category))
        return createNoteResult ?: Result.success(
            testNote(id = 100, title = title, content = content, category = category, favorite = favorite)
        )
    }

    override suspend fun updateNote(
        account: NextcloudAccount,
        noteId: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): Result<Note> {
        updateNoteCalls.add(UpdateNoteCall(noteId, title, content, category, favorite))
        return updateNoteResult ?: Result.success(
            testNote(
                id = noteId,
                title = title ?: "Note $noteId",
                content = content ?: "",
                category = category ?: "",
                favorite = favorite ?: false
            )
        )
    }

    /** The drafts saved on the device, in order. */
    val savedDrafts = mutableListOf<SavedDraft>()
    private var nextTempId = -100

    /** Like the real one: it writes on the device and the observer emits it. */
    override suspend fun saveDraft(
        account: NextcloudAccount,
        noteId: Int?,
        draft: NoteDraft,
        opened: NoteDraft?
    ): Result<Note> {
        savedDrafts += SavedDraft(noteId, draft, opened)
        if (noteId == null) {
            createNoteCalls.add(draft.title)
            createNoteArgs.add(Triple(draft.title, draft.content, draft.category))
            createNoteResult?.let { return it }
        } else {
            updateNoteCalls.add(UpdateNoteCall(noteId, draft.title, draft.content, draft.category, null))
            updateNoteResult?.let { return it }
        }
        return write(noteId) { it.copy(title = draft.title, content = draft.content, category = draft.category) }
    }

    override suspend fun changeLocally(
        account: NextcloudAccount,
        noteId: Int,
        category: String?,
        favorite: Boolean?
    ): Result<Note> {
        updateNoteCalls.add(UpdateNoteCall(noteId, null, null, category, favorite))
        updateNoteResult?.let { return it }
        return write(noteId) { it.copy(category = category ?: it.category, favorite = favorite ?: it.favorite) }
    }

    private fun write(noteId: Int?, change: (Note) -> Note): Result<Note> {
        val id = noteId?.let { uploadedIds[it] ?: it }
        val existing = notesFlow.value.find { it.id == id }
        val saved = change(existing ?: testNote(id = id ?: nextTempId--, title = "", content = "", category = ""))
        notesFlow.value = notesFlow.value.filterNot { it.id == saved.id } + saved
        return Result.success(saved)
    }

    val uploadedIds = mutableMapOf<Int, Int>()
    override fun uploadedNoteId(tempId: Int): Int? = uploadedIds[tempId]

    override suspend fun deleteNote(account: NextcloudAccount, noteId: Int): Result<Unit> {
        deleteNoteCalls.add(noteId)
        // Mirror the optimistic soft-delete: observeVisibleNotes hides the row, so the observed flow emits without
        // it.
        if (deleteNoteResult.isSuccess) {
            notesFlow.value = notesFlow.value.filter { it.id != noteId }
        }
        return deleteNoteResult
    }

    var conflictsToReturn: List<NoteConflict> = emptyList()
    override fun observeConflicts(account: NextcloudAccount): Flow<List<NoteConflict>> = flowOf(conflictsToReturn)

    override suspend fun resolveConflict(
        account: NextcloudAccount,
        noteId: Int,
        resolution: NoteConflictResolution
    ): Result<Unit> = Result.success(Unit)
}

// =============================================================================
// FakeNotesSyncManager
// =============================================================================

class FakeNotesSyncManager : NotesSyncManagerContract {
    var pushCalls = 0
    /** If set, the upload does not end until it is completed. */
    var pushGate: CompletableDeferred<Unit>? = null
    var syncAllCalls = 0
    val pendingCount = MutableStateFlow(0)

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        pushCalls++
        pushGate?.await()
        return Result.success(0)
    }

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = pendingCount
    val pendingNoteIds = MutableStateFlow<Set<Int>>(emptySet())
    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> = flowOf(0)
    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> = pendingNoteIds
    override val refusedChanges = MutableStateFlow<List<RefusedNoteChange>>(emptyList())
    override fun refusedChangesShown(shown: List<RefusedNoteChange>) { refusedChanges.value -= shown }
}

// =============================================================================
// FakeAuthRepository (minimal for SessionUseCase) — same as bookmarks/news helpers
// =============================================================================

class FakeAuthRepository : AuthRepository {
    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true
    var savedCredentials: SavedCredentials? = null

    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

    override suspend fun loginDirect(serverUrl: String, username: String, password: String) = AuthResult.Success(testAccount()) as AuthResult
    override suspend fun startLoginFlow(serverUrl: String) = AuthResult.Success(testAccount()) as AuthResult
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String, ownsAppPassword: Boolean) = testAccount()

    override suspend fun validateServer(
        serverUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            serverUrl = "https://cloud.example.com",
            version = "33.0.2.2",
            versionString = "33.0.2",
            productName = "Nextcloud",
        )
    override suspend fun probeLoginEndpoint(
        pollEndpointUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            serverUrl = "https://cloud.example.com",
            version = "",
            versionString = "",
            productName = "",
        )
    override suspend fun getCurrentSession() = currentSession
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        _sessionState.value = account
        return Result.success(Unit)
    }
    override suspend fun revokeAppPassword(account: NextcloudAccount) = Unit
    override suspend fun clearSession() { _sessionState.value = null }
    var isAcceptedResult = true
    override suspend fun isAccepted(account: NextcloudAccount) = isAcceptedResult

    var localDataOwner: NextcloudAccount? = null
    override suspend fun localDataOwner(): NextcloudAccount? = localDataOwner
    override suspend fun isLocalDataFromAnotherAccount(account: NextcloudAccount) =
        localDataOwner?.let { it.username != account.username || it.serverUrl != account.serverUrl } ?: false
    override suspend fun setLocalDataOwner(account: NextcloudAccount?) { localDataOwner = account }

    override suspend fun validateSession() = validateSessionResult
    override suspend fun saveCredentials(credentials: SavedCredentials) { savedCredentials = credentials }
    override suspend fun getSavedCredentials() = savedCredentials
    override suspend fun clearSavedCredentials() { savedCredentials = null }
}

// =============================================================================
// Minimal FakeBoardRepository & FakeNewsRepository (only for SessionUseCase)
// =============================================================================

class MinimalFakeBoardRepository : BoardRepository {
    override suspend fun clearLocalCache() {}
    override suspend fun clearBoardsCache() {}
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())

    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): com.desarrollodroide.nextcloudapps.model.deck.Board? = null
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<com.desarrollodroide.nextcloudapps.model.deck.Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(false)
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun hasCachedBoards() = false
    override suspend fun getPendingCreateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun replacePendingBoard(oldId: Int, newBoard: com.desarrollodroide.nextcloudapps.model.deck.Board) {}
    override suspend fun markBoardAsSynced(boardId: Int) {}
    override suspend fun undoPendingBoardDelete(boardId: Int) {}
    override suspend fun deletePendingBoard(boardId: Int) {}

    override fun observePendingCreateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, participant: com.desarrollodroide.nextcloudapps.model.User) = Result.success(Unit)
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int) = Result.success(Unit)
    override suspend fun updateBoardPermissions(account: NextcloudAccount, boardId: Int, aclId: Int, canEdit: Boolean, canShare: Boolean, canManage: Boolean) = Result.success(Unit)
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String) = Result.success(Unit)
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.success(Unit)
    override suspend fun getPendingCreateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: com.desarrollodroide.nextcloudapps.model.deck.Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    override fun observePendingCreateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override suspend fun getBoardActivity(boardId: Int) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
    override suspend fun getCardActivity(cardId: Int) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
}

class MinimalFakeNewsRepository : NewsRepository {
    override suspend fun clearLocalCache() {}

    override suspend fun createFolder(account: NextcloudAccount, name: String) = Result.failure<NewsFolder>(NotImplementedError())
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long) = Result.success(Unit)
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String) = Result.success(Unit)
    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long) = Result.success(Unit)

    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?) = Result.failure<NewsFeed>(NotImplementedError())
    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long) = Result.success(Unit)
    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?) = Result.success(Unit)
    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String) = Result.success(Unit)
    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long) = Result.success(Unit)

    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)

    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long) = Result.success(Unit)
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> =
        Result.success(Unit)
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long) = null
    override suspend fun getStoredIds(account: NextcloudAccount, itemIds: List<Long>): Set<Long> = itemIds.toSet()

    override fun observeFolders(account: NextcloudAccount) = flowOf(emptyList<NewsFolder>())
    override fun observeFeeds(account: NextcloudAccount) = flowOf(emptyList<NewsFeed>())
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long) = flowOf(emptyList<NewsItem>())
    override fun observeUnreadItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())

    override fun observeStarredCount(account: NextcloudAccount) = flowOf(0)
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((itemsSynced: Int) -> Unit)?) = Result.success(Unit)
}

// =============================================================================
// Fake SettingsRepository — only the notes-list-style pair matters for these tests.
// =============================================================================
class FakeSettingsRepository(
    initialStyle: NotesListStyle = NotesListStyle.COMPACT
) : SettingsRepository {
    private val theme = MutableStateFlow(ThemeMode.AUTO)
    private val dynamicColors = MutableStateFlow(true)
    private val compactView = MutableStateFlow(false)
    private val seedColor = MutableStateFlow<Int?>(null)
    private val notesListStyle = MutableStateFlow(initialStyle)
    private val useBlurEffects = MutableStateFlow(true)

    override fun getThemeMode(): StateFlow<ThemeMode> = theme
    override suspend fun setThemeMode(themeMode: ThemeMode) { theme.value = themeMode }
    override fun getUseDynamicColors(): StateFlow<Boolean> = dynamicColors
    override suspend fun setUseDynamicColors(useDynamicColors: Boolean) { dynamicColors.value = useDynamicColors }

    override fun getSeedColor(): StateFlow<Int?> = seedColor
    override suspend fun setSeedColor(seedColor: Int?) { this.seedColor.value = seedColor }
    override fun getNotesListStyle(): StateFlow<NotesListStyle> = notesListStyle
    override suspend fun setNotesListStyle(style: NotesListStyle) { notesListStyle.value = style }
    override fun getUseBlurEffects(): StateFlow<Boolean> = useBlurEffects
    override suspend fun setUseBlurEffects(useBlurEffects: Boolean) { this.useBlurEffects.value = useBlurEffects }
}
