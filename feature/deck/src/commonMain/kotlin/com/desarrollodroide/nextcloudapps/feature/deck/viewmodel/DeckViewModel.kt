package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckRepository
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.model.deck.Board
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI State for the board list screen
 */
data class DeckUiState(
    val boards: List<Board> = emptyList(),
    val selectedBoard: Board? = null, // Used by BoardDetailsScreen
    val isLoading: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val showArchived: Boolean = false // Show archived boards
)

/**
 * ViewModel for managing the list of boards.
 * Handles board CRUD operations and board list state.
 */
class DeckViewModel(
    private val deckRepository: DeckRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(DeckUiState())
    val uiState: StateFlow<DeckUiState> = _uiState.asStateFlow()

    /**
     * Load all boards from the repository
     */
    fun loadBoards() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.getBoards(account, details = true)
                        .onSuccess { boards ->
                            println("DeckViewModel: Total boards received from API: ${boards.size}")
                            
                            _uiState.update { 
                                it.copy(
                                    boards = boards,
                                    isLoading = false
                                )
                            }
                        }
                        .onFailure { error ->
                            // Check if it's a NotModifiedException (304)
                            if (error.message?.contains("not been modified", ignoreCase = true) == true ||
                                error.message?.contains("304", ignoreCase = true) == true ||
                                error::class.simpleName == "NotModifiedException") {
                                // Data hasn't changed, just clear loading state
                                println("DeckViewModel: Boards haven't changed (304)")
                                _uiState.update { 
                                    it.copy(isLoading = false)
                                }
                            } else {
                                // Real error
                                _uiState.update { 
                                    it.copy(
                                        isLoading = false,
                                        error = error.message ?: "Error loading boards"
                                    )
                                }
                            }
                        }
                } else {
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            error = "No active account found. Please login first."
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Unknown error"
                    )
                }
            }
        }
    }
    
    /**
     * Select a board (used by BoardDetailsScreen)
     */
    fun selectBoard(boardId: Int) {
        viewModelScope.launch {
            val board = _uiState.value.boards.find { it.id == boardId }
            if (board != null) {
                _uiState.update { it.copy(selectedBoard = board) }
            } else {
                // Try to load the board if not in the list
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.getBoard(account, boardId)
                        .onSuccess { loadedBoard ->
                            _uiState.update { it.copy(selectedBoard = loadedBoard) }
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error loading board")
                            }
                        }
                }
            }
        }
    }
    
    /**
     * Update the search query for filtering boards
     */
    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }
    
    /**
     * Create a new board
     */
    fun createNewBoard(title: String, color: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.createBoard(account, title, color)
                        .onSuccess {
                            loadBoards() // Reload boards to show the new one
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(
                                    isLoading = false,
                                    error = error.message ?: "Error creating board"
                                )
                            }
                        }
                } else {
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            error = "No active account found"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Unknown error"
                    )
                }
            }
        }
    }
    
    /**
     * Update a board's title
     */
    fun updateBoardTitle(boardId: Int, newTitle: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val board = _uiState.value.boards.find { it.id == boardId }
                    if (board != null) {
                        val request = com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest(
                            title = newTitle,
                            color = board.color,
                            archived = board.archived
                        )
                        
                        deckRepository.updateBoard(account, boardId, request)
                            .onSuccess {
                                // Update the board in the local state immediately
                                _uiState.update { state ->
                                    state.copy(
                                        boards = state.boards.map { 
                                            if (it.id == boardId) it.copy(title = newTitle) else it
                                        }
                                    )
                                }
                                // Then reload from server to ensure consistency
                                loadBoards()
                            }
                            .onFailure { error ->
                                _uiState.update { 
                                    it.copy(error = error.message ?: "Error updating board title")
                                }
                            }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(error = e.message ?: "Unknown error")
                }
            }
        }
    }
    
    /**
     * Archive a board
     */
    fun archiveBoard(boardId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val board = _uiState.value.boards.find { it.id == boardId }
                    if (board != null) {
                        val request = com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest(
                            title = board.title,
                            color = board.color,
                            archived = true
                        )
                        
                        deckRepository.updateBoard(account, boardId, request)
                            .onSuccess {
                                loadBoards()
                            }
                            .onFailure { error ->
                                _uiState.update { 
                                    it.copy(error = error.message ?: "Error archiving board")
                                }
                            }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(error = e.message ?: "Unknown error")
                }
            }
        }
    }
    
    /**
     * Unarchive a board
     */
    fun unarchiveBoard(boardId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val board = _uiState.value.boards.find { it.id == boardId }
                    if (board != null) {
                        val request = com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest(
                            title = board.title,
                            color = board.color,
                            archived = false
                        )
                        
                        deckRepository.updateBoard(account, boardId, request)
                            .onSuccess {
                                loadBoards()
                            }
                            .onFailure { error ->
                                _uiState.update { 
                                    it.copy(error = error.message ?: "Error unarchiving board")
                                }
                            }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(error = e.message ?: "Unknown error")
                }
            }
        }
    }
    
    /**
     * Update a board
     */
    fun updateBoard(board: Board) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val request = com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest(
                        title = board.title,
                        color = board.color,
                        archived = board.archived
                    )
                    
                    deckRepository.updateBoard(account, board.id, request)
                        .onSuccess {
                            _uiState.update { state ->
                                state.copy(
                                    boards = state.boards.map { 
                                        if (it.id == board.id) board else it
                                    },
                                    selectedBoard = if (state.selectedBoard?.id == board.id) board else state.selectedBoard
                                )
                            }
                            loadBoards()
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error updating board")
                            }
                        }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(error = e.message ?: "Unknown error")
                }
            }
        }
    }
    
    /**
     * Delete a board
     */
    fun deleteBoard(boardId: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.deleteBoard(account, boardId)
                        .onSuccess {
                            _uiState.update { state ->
                                state.copy(
                                    boards = state.boards.filter { it.id != boardId },
                                    selectedBoard = if (state.selectedBoard?.id == boardId) null else state.selectedBoard
                                )
                            }
                            loadBoards()
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error deleting board")
                            }
                        }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(error = e.message ?: "Unknown error")
                }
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
                    _uiState.update { it.copy(isLoading = true, error = null) }
                    
                    deckRepository.cloneBoard(
                        account = account,
                        boardId = boardId,
                        withCards = options.cloneCards,
                        withAssignments = options.cloneAssignments,
                        withLabels = options.cloneLabels,
                        withDueDate = options.cloneDueDates,
                        moveCardsToLeftStack = options.moveCardsToTop,
                        restoreArchivedCards = options.archiveCards
                    )
                        .onSuccess { clonedBoard ->
                            // Reload boards after cloning
                            loadBoards()
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(
                                    isLoading = false,
                                    error = error.message ?: "Error cloning board"
                                )
                            }
                        }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        error = e.message ?: "Unknown error"
                    )
                }
            }
        }
    }
    
    /**
     * Toggle showing archived boards
     */
    fun toggleShowArchived() {
        _uiState.update { it.copy(showArchived = !it.showArchived) }
    }
    
    /**
     * Clear the boards cache and reload data
     * This is useful when returning to the boards screen to ensure fresh data
     */
    fun refreshBoards() {
        deckRepository.clearBoardsCache()
        loadBoards()
    }
    
    /**
     * Clear any error message
     */
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}
