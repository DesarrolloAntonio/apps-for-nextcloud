package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BoardWithStacks(
    val board: Board,
    val stacks: List<Stack> = emptyList()
)

data class DeckUiState(
    val boards: List<Board> = emptyList(),
    val selectedBoard: Board? = null,
    val boardStacks: List<Stack> = emptyList(),
    val selectedCard: Card? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val searchQuery: String = ""
)

class DeckViewModel(
    private val deckRepository: DeckRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(DeckUiState())
    val uiState: StateFlow<DeckUiState> = _uiState.asStateFlow()
    
    init {
        loadBoards()
    }
    
    fun loadBoards() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.getBoards(account, details = true)
                        .onSuccess { boards ->
                            println("DeckViewModel: ==================== BOARD LIST ====================")
                            println("DeckViewModel: Total boards received from API: ${boards.size}")
                            boards.forEachIndexed { index, board ->
                                println("DeckViewModel: Board #${index + 1}:")
                                println("DeckViewModel:   - ID: ${board.id}")
                                println("DeckViewModel:   - Title: '${board.title}'")
                                println("DeckViewModel:   - Archived: ${board.archived}")
                                println("DeckViewModel:   - DeletedAt: ${board.deletedAt}")
                                println("DeckViewModel:   - Owner: ${board.owner?.uid}")
                                println("DeckViewModel:   - Color: ${board.color}")
                            }
                            
                            _uiState.update { 
                                it.copy(
                                    boards = boards, // Changed from activeBoards to boards
                                    isLoading = false
                                )
                            }
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(
                                    isLoading = false,
                                    error = error.message ?: "Error loading boards"
                                )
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
    
    fun selectBoard(boardId: Long) {
        // First we try to find the board in the local list
        val board = _uiState.value.boards.find { it.id == boardId }
        _uiState.update { it.copy(selectedBoard = board) }
        
        // Always load board details, even if it's not in the local list
        // This is important because the list might not be loaded or the board might not be there
        loadBoardDetails(boardId)
    }
    
    fun loadBoardDetails(boardId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    // Load the board with full details
                    deckRepository.getBoard(account, boardId)
                        .onSuccess { board ->
                            _uiState.update { it.copy(selectedBoard = board) }
                        }
                        .onFailure { error ->
                            // Log error but continue
                        }
                    
                    // Load stacks for the board
                    deckRepository.getStacks(account, boardId)
                        .onSuccess { stacks ->
                            _uiState.update { 
                                it.copy(
                                    boardStacks = stacks,
                                    isLoading = false
                                )
                            }
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(
                                    isLoading = false,
                                    error = error.message ?: "Error loading board details"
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
    
    fun selectCard(card: Card) {
        _uiState.update { it.copy(selectedCard = card) }
    }
    
    fun clearSelectedCard() {
        _uiState.update { it.copy(selectedCard = null) }
    }
    
    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }
    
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
    
    fun createNewStack(boardId: Long, title: String) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.createStack(account, boardId, title)
                        .onSuccess {
                            loadBoardDetails(boardId)
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error creating stack")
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
    
    fun createNewCard(stackId: Long, title: String, description: String = "") {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                val board = _uiState.value.selectedBoard
                
                if (account != null && board != null) {
                    val request = com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest(
                        title = title,
                        description = description,
                        order = 999 // Will be placed at the end
                    )
                    
                    deckRepository.createCard(account, board.id, stackId, request)
                        .onSuccess {
                            loadBoardDetails(board.id)
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error creating card")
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
    
    fun moveCard(cardId: Long, targetStackId: Long, currentStackId: Long, order: Int = 999) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                val board = _uiState.value.selectedBoard
                
                if (account != null && board != null) {
                    deckRepository.reorderCard(
                        account = account,
                        boardId = board.id,
                        stackId = currentStackId,
                        cardId = cardId,
                        order = order,
                        newStackId = targetStackId
                    )
                        .onSuccess {
                            loadBoardDetails(board.id)
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error moving card")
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
    
    fun deleteCard(cardId: Long, stackId: Long) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                val board = _uiState.value.selectedBoard
                
                if (account != null && board != null) {
                    deckRepository.deleteCard(account, board.id, stackId, cardId)
                        .onSuccess {
                            loadBoardDetails(board.id)
                        }
                        .onFailure { error ->
                            _uiState.update { 
                                it.copy(error = error.message ?: "Error deleting card")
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
    
    fun updateBoardTitle(boardId: Long, newTitle: String) {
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
    
    fun archiveBoard(boardId: Long) {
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
    
    fun deleteBoard(boardId: Long) {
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
    
    fun cloneBoard(boardId: Long, options: CloneBoardOptions) {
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
}
