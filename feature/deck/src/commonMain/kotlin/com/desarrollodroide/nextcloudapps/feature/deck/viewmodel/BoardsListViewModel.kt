package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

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
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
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
                val syncResult = manageBoardUseCase.syncBoards(account)
                syncResult.onFailure { error ->
                    _error.value = error.message ?: "Error syncing boards"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            } finally {
                if (isRefresh) _isRefreshing.value = false else _isLoading.value = false
            }

            observeJob.join()
        }
    }

    private var selectBoardJob: Job? = null

    /**
     * Select a board (used by BoardDetailsScreen)
     * Room first, then fetch from server, save to Room, and read from Room again.
     *
     * Leer Room ANTES de ir a la red: sin conexión la petición tarda ~9 s en darse por fallida, y
     * mientras tanto el detalle decía «No labels yet» en un tablero que tenía sus etiquetas en
     * local (medido en el simulador iOS con `--simulate-offline`, 2026-09-11).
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

            manageBoardUseCase.refreshBoard(account, boardId)
                .onFailure { error ->
                    _error.value = error.message ?: "Error loading board"
                }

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

    /**
     * Create a new board - uses CreateBoardUseCase with validations
     */
    fun createNewBoard(title: String, color: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    createBoardUseCase(account, title, color)
                        .onFailure { error ->
                            _error.value = error.message ?: "Error creating board"
                        }
                } else {
                    _error.value = "No active account found"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Update a board's title - simplified, no manual state management needed
     * The reactive flow will automatically update the UI when the repository emits changes
     */
    fun updateBoardTitle(boardId: Int, newTitle: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val board = _boards.value.find { it.id == boardId }
                    if (board != null) {
                        manageBoardUseCase.updateBoardTitle(account, boardId, board, newTitle)
                            .onSuccess {
                                // Success - reactive flow automatically updates UI
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating board title"
                            }
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Archive a board - simplified, reactive flow handles update
     */
    fun archiveBoard(boardId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val board = _boards.value.find { it.id == boardId }
                    if (board != null) {
                        manageBoardUseCase.archiveBoard(account, boardId, board)
                            .onFailure { error ->
                                _error.value = error.message ?: "Error archiving board"
                            }
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Unarchive a board - simplified, reactive flow handles update
     */
    fun unarchiveBoard(boardId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val board = _boards.value.find { it.id == boardId }
                    if (board != null) {
                        manageBoardUseCase.unarchiveBoard(account, boardId, board)
                            .onFailure { error ->
                                _error.value = error.message ?: "Error unarchiving board"
                            }
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Delete a board - simplified, reactive flow handles update
     */
    fun deleteBoard(boardId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageBoardUseCase.deleteBoard(account, boardId)
                        .onFailure { error ->
                            _error.value = error.message ?: "Error deleting board"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Clone a board with options
     */
    fun cloneBoard(boardId: Int, options: CloneBoardOptions) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    manageBoardUseCase.cloneBoard(
                        account = account,
                        boardId = boardId,
                        withCards = options.cloneCards,
                        withAssignments = options.cloneAssignments,
                        withLabels = options.cloneLabels,
                        withDueDate = options.cloneDueDates,
                        moveCardsToLeftStack = options.moveCardsToTop,
                        restoreArchivedCards = options.archiveCards
                    )
                        .onSuccess {
                            loadBoards()
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error cloning board"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Toggle showing archived boards
     */
    fun toggleShowArchived() {
        _showArchived.value = !_showArchived.value
    }

    /**
     * Refresh boards from server
     */
    fun refreshBoards() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageBoardUseCase.clearBoardsCache()
                    manageBoardUseCase.syncBoards(account)
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error refreshing boards"
                        }
                } else {
                    _error.value = "No active account found"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Sync all pending operations
     */
    fun syncAll() {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    syncPendingOperationsUseCase.syncPendingOperations(account)
                        .onSuccess { syncedCount ->
                            // DATA-2: el drenaje captura la excepción de cada sub-operación con
                            // un logger.e y sigue, así que syncPendingOperations devuelve
                            // Result.success aunque hayan fallado TODAS. El contador `synced` se
                            // queda a 0 y nadie se entera: el usuario cierra el diálogo creyendo
                            // que ha sincronizado. Pasó de verdad el 2026-07-16, con el NAS
                            // devolviendo 429 a las 12 operaciones encoladas.
                            //
                            // Se comprueba lo único que no miente: cuántas quedan pendientes
                            // después. Es el mismo criterio que ya usa Bookmarks.
                            val leftover = syncPendingOperationsUseCase.getPendingSyncCount()
                            if (leftover > 0) {
                                _error.value =
                                    "${countOf(leftover, "change")} could not be synced. They are still queued."
                            }
                            // Reload boards after sync
                            manageBoardUseCase.syncBoards(account)
                        }
                        .onFailure { error ->
                            _error.value = "Sync failed: ${error.message}"
                        }
                } else {
                    _error.value = "No active account found"
                }
            } catch (e: Exception) {
                _error.value = "Error syncing: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Discard a pending operation without syncing it
     */
    fun discardPendingOperation(operation: PendingSyncOperation) {
        viewModelScope.launch {
            try {
                syncPendingOperationsUseCase.discardPendingOperation(operation)
                    .onSuccess {
                        logger.d { "Discarded pending operation: ${operation.type} for ${operation.entityId}" }
                        // Refresh boards to update UI
                        val account = authRepository.getCurrentSession()
                        if (account != null) {
                            manageBoardUseCase.syncBoards(account)
                        }
                    }
                    .onFailure { error ->
                        _error.value = "Failed to discard: ${error.message}"
                    }
            } catch (e: Exception) {
                _error.value = "Error discarding operation: ${e.message}"
            }
        }
    }

    // ==== MOVE/COPY CARD FUNCTIONALITY ====
    // These methods support the MoveCopyCardDialog functionality

    /**
     * Get stacks for a specific board (for move/copy dialog)
     */
    suspend fun getStacksForBoard(boardId: Int): List<com.desarrollodroide.nextcloudapps.model.deck.Stack> {
        return try {
            val account = authRepository.getCurrentSession()
            if (account != null) {
                val result = manageStacksUseCase.getStacks(account, boardId)
                if (result.isSuccess) {
                    result.getOrNull() ?: emptyList()
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            _error.value = "Error loading stacks: ${e.message}"
            emptyList()
        }
    }

    fun shareBoard(boardId: Int, userName: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    manageBoardUseCase.shareBoard(
                        account = account,
                        boardId = boardId,
                        userName = userName
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            _actionError.value = "Failed to share board: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _actionError.value = "Error sharing board: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun removeUserFromBoard(boardId: Int, aclId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    manageBoardUseCase.removeUserFromBoard(
                        account = account,
                        boardId = boardId,
                        aclId = aclId
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            _actionError.value = "Failed to remove user: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _actionError.value = "Error removing user: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun updateBoardPermissions(
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageBoardUseCase.updateBoardPermissions(
                        account = account,
                        boardId = boardId,
                        aclId = aclId,
                        canEdit = canEdit,
                        canShare = canShare,
                        canManage = canManage
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            _actionError.value = "Failed to update permissions: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _actionError.value = "Error updating permissions: ${e.message}"
            }
        }
    }

    fun transferBoardOwnership(boardId: Int, newOwnerUid: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    manageBoardUseCase.transferBoardOwnership(
                        account = account,
                        boardId = boardId,
                        newOwnerUid = newOwnerUid
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            // QA-A5-06: transferir la propiedad es **irreversible** y su fallo iba
                            // a `_error`, que esta pantalla no pinta: la hoja se cerraba como si
                            // hubiera funcionado y el tablero seguía siendo tuyo. Los demás errores
                            // de acción de esta pantalla van a `actionError`, que sí sale.
                            _actionError.value = "Failed to transfer ownership: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _actionError.value = "Error transferring ownership: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isSearchingUsers.value = true

                    searchUsersUseCase(
                        account = account,
                        query = query,
                        limit = 50
                    )
                        .onSuccess { users ->
                            _searchedUsers.value = users
                        }
                        .onFailure { error ->
                            _error.value = "Failed to search users: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error searching users: ${e.message}"
            } finally {
                _isSearchingUsers.value = false
            }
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

    // Label management
    fun createLabel(boardId: Int, title: String, color: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageBoardUseCase.createLabel(
                        account = account,
                        boardId = boardId,
                        title = title,
                        color = color
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            _error.value = "Failed to create label: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error creating label: ${e.message}"
            }
        }
    }

    fun updateLabel(boardId: Int, labelId: Int, title: String, color: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageBoardUseCase.updateLabel(
                        account = account,
                        boardId = boardId,
                        labelId = labelId,
                        title = title,
                        color = color
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            _error.value = "Failed to update label: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error updating label: ${e.message}"
            }
        }
    }

    fun deleteLabel(boardId: Int, labelId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageBoardUseCase.deleteLabel(
                        account = account,
                        boardId = boardId,
                        labelId = labelId
                    )
                        .onSuccess {
                            selectBoard(boardId)
                        }
                        .onFailure { error ->
                            _error.value = "Failed to delete label: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error deleting label: ${e.message}"
            }
        }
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
}
