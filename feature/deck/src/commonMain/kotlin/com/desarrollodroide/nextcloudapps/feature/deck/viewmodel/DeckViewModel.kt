package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.DeckRepository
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
                    deckRepository.getBoards(account, details = false)
                        .onSuccess { boards ->
                            println("DeckViewModel: Boards loaded. Count: ${boards.size}")
                            boards.forEach { board ->
                                println("DeckViewModel: Board - ID: ${board.id}, Title: '${board.title}'")
                            }
                            _uiState.update { 
                                it.copy(
                                    boards = boards,
                                    isLoading = false
                                )
                            }
                        }
                        .onFailure { error ->
                            println("DeckViewModel: Error loading boards: ${error.message}")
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
                println("DeckViewModel: Exception in loadBoards: ${e.message}")
                e.printStackTrace()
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
        // Primero intentamos encontrar el board en la lista local
        val board = _uiState.value.boards.find { it.id == boardId }
        _uiState.update { it.copy(selectedBoard = board) }
        
        // Siempre cargamos los detalles del board, incluso si no está en la lista local
        // Esto es importante porque la lista podría no estar cargada o el board podría no estar ahí
        loadBoardDetails(boardId)
    }
    
    fun loadBoardDetails(boardId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    println("DeckViewModel: Loading board details for boardId: $boardId")
                    
                    // Load the board with full details
                    deckRepository.getBoard(account, boardId)
                        .onSuccess { board ->
                            println("DeckViewModel: Board loaded successfully: ${board.title}")
                            _uiState.update { it.copy(selectedBoard = board) }
                        }
                        .onFailure { error ->
                            println("DeckViewModel: Error loading board: ${error.message}")
                        }
                    
                    // Load stacks for the board
                    deckRepository.getStacks(account, boardId)
                        .onSuccess { stacks ->
                            println("DeckViewModel: Stacks loaded successfully. Count: ${stacks.size}")
                            stacks.forEach { stack ->
                                println("DeckViewModel: Stack '${stack.title}' has ${stack.cards.size} cards")
                            }
                            _uiState.update { 
                                it.copy(
                                    boardStacks = stacks,
                                    isLoading = false
                                )
                            }
                        }
                        .onFailure { error ->
                            println("DeckViewModel: Error loading stacks: ${error.message}")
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
                println("DeckViewModel: Exception in loadBoardDetails: ${e.message}")
                e.printStackTrace()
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
    
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}
