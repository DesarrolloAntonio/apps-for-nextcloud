package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.CreateBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.SearchUsersUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import co.touchlab.kermit.Logger
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.common.utils.countOf

/**
 * Helper data class for type-safe combine operations with 4 elements
 */
private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * UI State for the board list screen
 */
data class DeckUiState(
    val boards: List<Board> = emptyList(),
    val selectedBoard: Board? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val showArchived: Boolean = false,
    val searchedUsers: List<User> = emptyList(),
    val isSearchingUsers: Boolean = false
)

/**
 * ViewModel for managing the list of boards.
 * Uses reactive architecture where possible, with hybrid approach for account session.
 */
class BoardsListViewModel(
    private val authRepository: AuthRepository,
    private val createBoardUseCase: CreateBoardUseCase,
    private val manageBoardUseCase: ManageBoardUseCase,
    private val manageStacksUseCase: ManageStacksUseCase,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val syncPendingOperationsUseCase: SyncPendingOperationsUseCase,
    private val preferencesRepository: DeckPreferencesRepository,
    private val searchUsersUseCase: SearchUsersUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BoardsListViewModel")
    private var boardsObserveJob: Job? = null
    private var sessionObserveJob: Job? = null

    private val _searchQuery = MutableStateFlow("")
    private val _showArchived = MutableStateFlow(false)
    private val _selectedBoard = MutableStateFlow<Board?>(null)
    private val _isLoading = MutableStateFlow(false)
    private val _isRefreshing = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    // Error from an explicit share/remove-user/permission action the user just
    // triggered — kept separate from the generic _error (which also collects
    // background load failures like board refresh / activity), so the details
    // screen can show a modal ONLY for failed actions, not for failing
    // background loads when offline.
    private val _actionError = MutableStateFlow<String?>(null)
    private val _boards = MutableStateFlow<List<Board>>(emptyList())
    private val _searchedUsers = MutableStateFlow<List<User>>(emptyList())
    private val _isSearchingUsers = MutableStateFlow(false)

    // Activity state
    private val _boardActivities = MutableStateFlow<List<Activity>>(emptyList())
    private val _isLoadingActivities = MutableStateFlow(false)

    init {
        observeSessionState()
    }

    /**
     * Observes the session state and reloads boards when the user logs in.
     * This ensures boards are loaded after login without requiring an app restart.
     */
    private fun observeSessionState() {
        sessionObserveJob?.cancel()
        sessionObserveJob = viewModelScope.launch {
            authRepository.sessionState
                .map { it?.id }
                .distinctUntilChanged()
                .collect { accountId ->
                    if (accountId != null) {
                        logger.d { "Session changed (account: $accountId), reloading boards..." }
                        clearStateForNewSession()
                        loadBoards()
                    } else {
                        logger.d { "Session cleared, clearing boards state" }
                        clearStateForNewSession()
                    }
                }
        }
    }

    /**
     * Clears the ViewModel state when switching sessions or logging out.
     */
    private fun clearStateForNewSession() {
        boardsObserveJob?.cancel()
        _boards.value = emptyList()
        _selectedBoard.value = null
        _error.value = null
        _searchQuery.value = ""
        _showArchived.value = false
        _searchedUsers.value = emptyList()
        _boardActivities.value = emptyList()
    }

    val pendingSyncCount: StateFlow<Int> = syncPendingOperationsUseCase.observePendingSyncCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val pendingSyncItems: StateFlow<List<PendingSyncOperation>> =
        syncPendingOperationsUseCase.observePendingSyncItems()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    // Activity public state
    val boardActivities: StateFlow<List<Activity>> = _boardActivities
    val isLoadingActivities: StateFlow<Boolean> = _isLoadingActivities
    val actionError: StateFlow<String?> = _actionError

    // Use nested combine for type safety (avoids unchecked casts with vararg combine)
    val uiState: StateFlow<DeckUiState> = combine(
        combine(_boards, _selectedBoard, _searchQuery, _showArchived) { boards, selectedBoard, searchQuery, showArchived ->
            Tuple4(boards, selectedBoard, searchQuery, showArchived)
        },
        combine(_isLoading, _error, _searchedUsers, _isSearchingUsers) { isLoading, error, searchedUsers, isSearchingUsers ->
            Tuple4(isLoading, error, searchedUsers, isSearchingUsers)
        },
        _isRefreshing
    ) { (boards, selectedBoard, searchQuery, showArchived), (isLoading, error, searchedUsers, isSearchingUsers), isRefreshing ->
        DeckUiState(
            boards = boards,
            selectedBoard = selectedBoard,
            isLoading = isLoading,
            isRefreshing = isRefreshing,
            error = error,
            searchQuery = searchQuery,
            showArchived = showArchived,
            searchedUsers = searchedUsers,
            isSearchingUsers = isSearchingUsers
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DeckUiState()
    )

    /**
     * Load all boards from the repository
     * Syncs once and then observes boards reactively
     */
    fun loadBoards() {
        load(isRefresh = false)
    }

    /** Pull-to-refresh: drives [DeckUiState.isRefreshing] (pull spinner) instead of
     *  [DeckUiState.isLoading] (full-screen loader). */
    fun refresh() {
        load(isRefresh = true)
    }

    private fun load(isRefresh: Boolean) {
        boardsObserveJob?.cancel()
        boardsObserveJob = viewModelScope.launch {
            _error.value = null

            val account = authRepository.getCurrentSession()
            if (account == null) {
                _error.value = "No active account found. Please login first."
                _isLoading.value = false
                _isRefreshing.value = false
                return@launch
            }

            val observeJob = launch {
                manageBoardUseCase.observeBoards(account)
                    .collect { boards ->
                        _boards.value = boards
                    }
            }

            try {
                if (isRefresh) _isRefreshing.value = true else _isLoading.value = true
                manageBoardUseCase.syncBoards(account).onFailure { showError(it, "Couldn't sync the boards") }
            } finally {
                if (isRefresh) _isRefreshing.value = false else _isLoading.value = false
            }

            observeJob.join()
        }
    }

    /**
     * Runs an action with the current account and reports its failure in [errors]: the server's text or, without
     * one, [failure]. The lists observe Room, so nothing has to be reloaded.
     */
    private fun action(
        failure: String,
        errors: MutableStateFlow<String?> = _error,
        showsLoading: Boolean = false,
        block: suspend (NextcloudAccount) -> Result<*>
    ) {
        viewModelScope.launch {
            errors.value = null
            val account = authRepository.getCurrentSession()
            if (account == null) {
                errors.value = "No active account found"
                return@launch
            }
            if (showsLoading) _isLoading.value = true
            try {
                block(account).onFailure { showError(it, failure, errors) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError(e, failure, errors)
            } finally {
                if (showsLoading) _isLoading.value = false
            }
        }
    }

    private fun showError(error: Throwable, failure: String, errors: MutableStateFlow<String?> = _error) {
        // The repositories return the cancellation as one more failure.
        if (error is CancellationException) return
        logger.w(error) { failure }
        errors.value = error.message?.takeIf { it.isNotBlank() } ?: failure
    }

    private var selectBoardJob: Job? = null
    /**
     * Select a board (used by BoardDetailsScreen)
     * Room first, then fetch from server, save to Room, and read from Room again.
     *
     * Read Room BEFORE going to the network: offline, the request takes ~9 s to fail, and
     * meanwhile the detail screen would say "No labels yet" for a board that has its labels
     * locally.
     */
    fun selectBoard(boardId: Int) {
        selectBoardJob?.cancel()

        selectBoardJob = viewModelScope.launch {
            val account = authRepository.getCurrentSession()
            if (account == null) {
                _error.value = "No active account found"
                return@launch
            }

            manageBoardUseCase.getBoard(account, boardId)?.let { _selectedBoard.value = it }

            _isLoading.value = true
            _error.value = null

            manageBoardUseCase.refreshBoard(account, boardId).onFailure { showError(it, "Couldn't load the board") }
            ensureActive()

            val board = manageBoardUseCase.getBoard(account, boardId)
            _selectedBoard.value = board

            _isLoading.value = false
        }
    }

    /**
     * Update the search query for filtering boards
     */
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun createNewBoard(title: String, color: String) =
        action("Couldn't create the board", showsLoading = true) { account -> createBoardUseCase(account, title, color) }

    fun updateBoardTitle(boardId: Int, newTitle: String) = actionOn(boardId, "Couldn't rename the board") { account, board ->
        manageBoardUseCase.updateBoardTitle(account, boardId, board, newTitle)
    }

    fun archiveBoard(boardId: Int) = actionOn(boardId, "Couldn't archive the board") { account, board ->
        manageBoardUseCase.archiveBoard(account, boardId, board)
    }

    fun unarchiveBoard(boardId: Int) = actionOn(boardId, "Couldn't unarchive the board") { account, board ->
        manageBoardUseCase.unarchiveBoard(account, boardId, board)
    }

    /** For the changes that need the board as it is now, because the server replaces it whole. */
    private fun actionOn(boardId: Int, failure: String, block: suspend (NextcloudAccount, Board) -> Result<*>) {
        val board = _boards.value.find { it.id == boardId } ?: return
        action(failure) { account -> block(account, board) }
    }

    fun deleteBoard(boardId: Int) = action("Couldn't delete the board") { account ->
        manageBoardUseCase.deleteBoard(account, boardId)
    }

    /**
     * The server makes the copy, so unlike the other changes this one is not queued: without reaching it nothing will
     * happen later either, and [CLONE_NEEDS_SERVER] says so instead of the error of the HTTP client.
     */
    fun cloneBoard(boardId: Int, options: CloneBoardOptions) =
        action("Couldn't clone the board", showsLoading = true) { account ->
            manageBoardUseCase.cloneBoard(
                account = account,
                boardId = boardId,
                withCards = options.cloneCards,
                withAssignments = options.cloneAssignments,
                withLabels = options.cloneLabels,
                withDueDate = options.cloneDueDates,
                moveCardsToLeftStack = options.moveAllCardsToFirstStack,
                restoreArchivedCards = options.includeArchivedCards
            ).onSuccess { loadBoards() }.recoverCatching { error ->
                // An `HttpException` is the server answering no, with its reason.
                if (error is HttpException || error is CancellationException) throw error
                logger.w(error) { "Could not reach the server to clone board $boardId" }
                throw IllegalStateException(CLONE_NEEDS_SERVER)
            }
        }

    /**
     * Toggle showing archived boards
     */
    fun toggleShowArchived() {
        _showArchived.value = !_showArchived.value
    }

    /** Reload from the server, without the ETag that would answer "nothing has changed". */
    fun refreshBoards() = action("Couldn't refresh the boards", showsLoading = true) { account ->
        manageBoardUseCase.clearBoardsCache()
        manageBoardUseCase.syncBoards(account)
    }

    fun syncAll() = action("Couldn't sync", showsLoading = true) { account ->
        syncPendingOperationsUseCase.syncPendingOperations(account).onSuccess {
            manageBoardUseCase.syncBoards(account)
            // The drain carries on when an operation fails, so its result is a success even if none went up. What
            // is still in the queue is the only thing that tells.
            val leftover = syncPendingOperationsUseCase.getPendingSyncCount()
            if (leftover > 0) {
                _error.value = "${countOf(leftover, "change")} could not be synced. They are still queued."
            }
        }
    }

    /** Throws away a pending change without uploading it. */
    fun discardPendingOperation(operation: PendingSyncOperation) = action("Couldn't discard the change") { account ->
        syncPendingOperationsUseCase.discardPendingOperation(operation)
            .onSuccess { manageBoardUseCase.syncBoards(account) }
    }

    /** The lists of a board, for the move/copy dialog. */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> {
        val account = authRepository.getCurrentSession() ?: return emptyList()
        return manageStacksUseCase.getStacks(account, boardId)
            .onFailure { showError(it, "Couldn't load the lists of that board") }
            .getOrDefault(emptyList())
    }

    /** Actions of the details screen, which shows [actionError] in a dialog and reads the board again if they work. */
    private fun detailAction(boardId: Int, failure: String, block: suspend (NextcloudAccount) -> Result<*>) =
        action(failure, errors = _actionError, showsLoading = true) { account ->
            block(account).onSuccess { selectBoard(boardId) }
        }

    fun shareBoard(boardId: Int, userName: String) = detailAction(boardId, "Couldn't share the board") { account ->
        manageBoardUseCase.shareBoard(account = account, boardId = boardId, userName = userName)
    }

    fun removeUserFromBoard(boardId: Int, aclId: Int) =
        detailAction(boardId, "Couldn't remove the user") { account ->
            manageBoardUseCase.removeUserFromBoard(account = account, boardId = boardId, aclId = aclId)
        }

    fun updateBoardPermissions(boardId: Int, aclId: Int, canEdit: Boolean, canShare: Boolean, canManage: Boolean) =
        detailAction(boardId, "Couldn't update the permissions") { account ->
            manageBoardUseCase.updateBoardPermissions(
                account = account,
                boardId = boardId,
                aclId = aclId,
                canEdit = canEdit,
                canShare = canShare,
                canManage = canManage
            )
        }

    fun transferBoardOwnership(boardId: Int, newOwnerUid: String) =
        detailAction(boardId, "Couldn't transfer the ownership") { account ->
            manageBoardUseCase.transferBoardOwnership(account = account, boardId = boardId, newOwnerUid = newOwnerUid)
        }

    private var searchUsersJob: Job? = null

    fun searchUsers(query: String) {
        searchUsersJob?.cancel()
        searchUsersJob = viewModelScope.launch {
            val account = authRepository.getCurrentSession() ?: return@launch
            _isSearchingUsers.value = true
            val result = searchUsersUseCase(account = account, query = query, limit = 50)
            ensureActive()
            _isSearchingUsers.value = false
            result.onSuccess { _searchedUsers.value = it }
                .onFailure { showError(it, "Couldn't search for users", _actionError) }
        }
    }

    fun clearUserSearch() {
        _searchedUsers.value = emptyList()
    }

    fun clearError() {
        _error.value = null
    }

    fun clearActionError() {
        _actionError.value = null
    }

    fun clearSelectedBoard() {
        _selectedBoard.value = null
    }

    fun initializeSelectedBoard(board: Board) {
        _selectedBoard.value = board
    }

    fun createLabel(boardId: Int, title: String, color: String) =
        detailAction(boardId, "Couldn't create the label") { account ->
            manageBoardUseCase.createLabel(account = account, boardId = boardId, title = title, color = color)
        }

    fun updateLabel(boardId: Int, labelId: Int, title: String, color: String) =
        detailAction(boardId, "Couldn't update the label") { account ->
            manageBoardUseCase.updateLabel(
                account = account,
                boardId = boardId,
                labelId = labelId,
                title = title,
                color = color
            )
        }

    fun deleteLabel(boardId: Int, labelId: Int) = detailAction(boardId, "Couldn't delete the label") { account ->
        manageBoardUseCase.deleteLabel(account = account, boardId = boardId, labelId = labelId)
    }

    // Activity management
    fun loadBoardActivity(boardId: Int) {
        viewModelScope.launch {
            _isLoadingActivities.value = true
            _boardActivities.value = emptyList()

            manageBoardUseCase.getBoardActivity(boardId)
                .onSuccess { activities ->
                    _boardActivities.value = activities
                }
                .onFailure { error ->
                    _error.value = "Failed to load activity: ${error.message}"
                }

            _isLoadingActivities.value = false
        }
    }

    fun clearBoardActivity() {
        _boardActivities.value = emptyList()
    }

    companion object {
        const val CLONE_NEEDS_SERVER = "Couldn't clone the board: the server can't be reached. Try again later."
    }
}
