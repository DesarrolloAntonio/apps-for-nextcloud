package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

class DeckViewModel : ViewModel() {
    
    private val _uiState = MutableStateFlow(DeckUiState())
    val uiState: StateFlow<DeckUiState> = _uiState.asStateFlow()
    
    init {
        loadBoards()
    }
    
    fun loadBoards() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            val mockBoards = createMockBoards()
            
            _uiState.update { 
                it.copy(
                    boards = mockBoards,
                    isLoading = false
                )
            }
        }
    }
    
    fun selectBoard(boardId: Long) {
        val board = _uiState.value.boards.find { it.id == boardId }
        _uiState.update { it.copy(selectedBoard = board) }
        
        if (board != null) {
            loadBoardDetails(boardId)
        }
    }
    
    fun loadBoardDetails(boardId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            val board = _uiState.value.selectedBoard
            if (board != null) {
                val stacks = createMockStacks(boardId)
                _uiState.update { 
                    it.copy(
                        selectedBoard = board,
                        boardStacks = stacks,
                        isLoading = false
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false) }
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
            loadBoards()
        }
    }
    
    fun createNewStack(boardId: Long, title: String) {
        viewModelScope.launch {
            loadBoardDetails(boardId)
        }
    }
    
    fun createNewCard(stackId: Long, title: String, description: String = "") {
        viewModelScope.launch {
            _uiState.value.selectedBoard?.let { board ->
                loadBoardDetails(board.id)
            }
        }
    }
    
    fun moveCard(cardId: Long, targetStackId: Long) {
        viewModelScope.launch {
            _uiState.value.selectedBoard?.let { board ->
                loadBoardDetails(board.id)
            }
        }
    }
    
    fun deleteCard(cardId: Long) {
        viewModelScope.launch {
            _uiState.value.selectedBoard?.let { board ->
                loadBoardDetails(board.id)
            }
        }
    }
    
    fun archiveBoard(boardId: Long) {
        viewModelScope.launch {
            loadBoards()
        }
    }
    
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
    private fun createMockBoards(): List<Board> {
        val owner = com.desarrollodroide.nextcloudapps.model.deck.Owner(
            primaryKey = "admin",
            uid = "admin",
            displayname = "Admin"
        )
        
        val permissions = com.desarrollodroide.nextcloudapps.model.deck.Permissions(
            read = true,
            edit = true,
            manage = true,
            share = true
        )
        
        return listOf(
            Board(
                id = 1,
                title = "Awesome Project",
                color = "#0082c9",
                owner = owner,
                archived = false,
                shared = 0,
                deletedAt = 0,
                lastModified = System.currentTimeMillis(),
                permissions = permissions,
                labels = listOf(
                    com.desarrollodroide.nextcloudapps.model.deck.Label(
                        id = 1,
                        title = "Check",
                        color = "#0082c9",
                        boardId = 1
                    ),
                    com.desarrollodroide.nextcloudapps.model.deck.Label(
                        id = 2,
                        title = "House",
                        color = "#333333",
                        boardId = 1
                    ),
                    com.desarrollodroide.nextcloudapps.model.deck.Label(
                        id = 3,
                        title = "Later",
                        color = "#38ce3c",
                        boardId = 1
                    )
                )
            ),
            Board(
                id = 2,
                title = "Chore",
                color = "#8fbc8f",
                owner = owner,
                archived = false,
                shared = 0,
                deletedAt = 0,
                lastModified = System.currentTimeMillis() - 86400000,
                permissions = permissions
            ),
            Board(
                id = 3,
                title = "Demo Project",
                color = "#5f9ea0",
                owner = owner,
                archived = false,
                shared = 2,
                deletedAt = 0,
                lastModified = System.currentTimeMillis() - 172800000,
                permissions = permissions
            ),
            Board(
                id = 4,
                title = "Work",
                color = "#dda0dd",
                owner = owner,
                archived = false,
                shared = 5,
                deletedAt = 0,
                lastModified = System.currentTimeMillis() - 259200000,
                permissions = permissions
            )
        )
    }
    
    private fun createMockStacks(boardId: Long): List<Stack> {
        if (boardId != 1L) return emptyList()
        
        val todoCards = listOf(
            Card(
                id = 1,
                stackId = 1,
                title = "Buy a new Smart-TV",
                description = "[ ] Check available models\n[ ] Decide which one to buy\n\nOf course the resolution needs to be Full HD 4k and we also want some really good sound!",
                type = "plain",
                owner = "admin",
                order = 0,
                archived = false,
                duedate = null,
                labels = listOf(
                    com.desarrollodroide.nextcloudapps.model.deck.Label(
                        id = 1,
                        title = "Check",
                        color = "#0082c9",
                        boardId = 1
                    )
                ),
                assignedUsers = listOf(
                    com.desarrollodroide.nextcloudapps.model.deck.AssignedUser(
                        id = 1,
                        participant = com.desarrollodroide.nextcloudapps.model.deck.Owner(
                            primaryKey = "admin",
                            uid = "admin",
                            displayname = "SN"
                        ),
                        cardId = 1
                    )
                ),
                attachments = emptyList(),
                attachmentCount = 0,
                commentsUnread = 2,
                overdue = 0,
                createdAt = System.currentTimeMillis(),
                lastModified = System.currentTimeMillis()
            ),
            Card(
                id = 2,
                stackId = 1,
                title = "Fix roof",
                description = "",
                type = "plain",
                owner = "admin",
                order = 1,
                archived = false,
                duedate = "2024-11-11",
                labels = listOf(
                    com.desarrollodroide.nextcloudapps.model.deck.Label(
                        id = 2,
                        title = "House",
                        color = "#333333",
                        boardId = 1
                    ),
                    com.desarrollodroide.nextcloudapps.model.deck.Label(
                        id = 3,
                        title = "Later",
                        color = "#38ce3c",
                        boardId = 1
                    )
                ),
                assignedUsers = listOf(
                    com.desarrollodroide.nextcloudapps.model.deck.AssignedUser(
                        id = 2,
                        participant = com.desarrollodroide.nextcloudapps.model.deck.Owner(
                            primaryKey = "admin",
                            uid = "admin",
                            displayname = "SN"
                        ),
                        cardId = 2
                    )
                ),
                attachments = listOf(
                    com.desarrollodroide.nextcloudapps.model.deck.Attachment(
                        id = 1,
                        cardId = 2,
                        type = "image",
                        data = "roof.jpg",
                        createdAt = System.currentTimeMillis(),
                        lastModified = System.currentTimeMillis(),
                        createdBy = "admin"
                    )
                ),
                attachmentCount = 1,
                commentsUnread = 0,
                overdue = 0,
                createdAt = System.currentTimeMillis(),
                lastModified = System.currentTimeMillis()
            ),
            Card(
                id = 3,
                stackId = 1,
                title = "Homework",
                description = "",
                type = "plain",
                owner = "admin",
                order = 2,
                archived = false,
                duedate = null,
                labels = emptyList(),
                assignedUsers = emptyList(),
                attachments = emptyList(),
                attachmentCount = 0,
                commentsUnread = 0,
                overdue = 0,
                createdAt = System.currentTimeMillis(),
                lastModified = System.currentTimeMillis()
            )
        )
        
        return listOf(
            Stack(
                id = 1,
                title = "ToDo",
                boardId = boardId,
                deletedAt = 0,
                lastModified = System.currentTimeMillis(),
                cards = todoCards,
                order = 0
            ),
            Stack(
                id = 2,
                title = "In Progress",
                boardId = boardId,
                deletedAt = 0,
                lastModified = System.currentTimeMillis(),
                cards = emptyList(),
                order = 1
            ),
            Stack(
                id = 3,
                title = "Done",
                boardId = boardId,
                deletedAt = 0,
                lastModified = System.currentTimeMillis(),
                cards = emptyList(),
                order = 2
            )
        )
    }
}
