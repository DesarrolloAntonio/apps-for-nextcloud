package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckRepository
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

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
    val searchQuery: String = "",
    // View preferences
    val showArchivedCards: Boolean = false,
    val showArchived: Boolean = false,
    val isCompactMode: Boolean = false,
    val showCardCoverImages: Boolean = true,
    // Filter states
    val filterByTags: Set<Label> = emptySet(),
    val filterByUsers: Set<Owner> = emptySet<Owner>(),
    val filterByStatus: CardFilterStatus = CardFilterStatus.ALL,
    val filterByDueDate: DueDateFilter = DueDateFilter.ALL,
    val hasActiveFilters: Boolean = false
)

class DeckViewModel(
    private val deckRepository: DeckRepository,
    private val authRepository: AuthRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(DeckUiState())
    val uiState: StateFlow<DeckUiState> = _uiState.asStateFlow()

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
                            
                            _uiState.update { 
                                it.copy(
                                    boards = boards, // Changed from activeBoards to boards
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
    
    fun selectBoard(boardId: Int) {
        // First we try to find the board in the local list
        val board = _uiState.value.boards.find { it.id == boardId }
        _uiState.update { it.copy(selectedBoard = board) }
        
        // Always load board details, even if it's not in the local list
        // This is important because the list might not be loaded or the board might not be there
        loadBoardDetails(boardId)
    }
    
    fun loadBoardDetails(boardId: Int) {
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
                            println("DeckViewModel: Error loading board: ${error.message}")
                        }
                    
                    // Load stacks for the board
                    deckRepository.getStacks(account, boardId)
                        .onSuccess { stacks ->
                            println("DeckViewModel: ==================== LOADING BOARD DETAILS ====================")
                            println("DeckViewModel: Board ID: $boardId")
                            stacks.forEach { stack ->
                                println("DeckViewModel: Stack '${stack.title}' (ID: ${stack.id}):")
                                stack.cards.forEachIndexed { index, card ->
                                    println("DeckViewModel:   Card #${index + 1}: '${card.title}' (ID: ${card.id}, order: ${card.order})")
                                }
                            }
                            
                            // Ensure cards are properly sorted by their order field
                            val stacksWithSortedCards = stacks.map { stack ->
                                val sortedCards = stack.cards.sortedBy { it.order }
                                if (stack.cards != sortedCards) {
                                    println("DeckViewModel: Stack ${stack.id} cards were not sorted, fixing order...")
                                }
                                stack.copy(cards = sortedCards)
                            }
                            
                            _uiState.update { 
                                it.copy(
                                    boardStacks = stacksWithSortedCards,
                                    isLoading = false
                                )
                            }
                            
                            // Load card cover images if the option is enabled
                            if (_uiState.value.showCardCoverImages) {
                                loadCardCoverImages(boardId, stacksWithSortedCards)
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
    
    private fun loadCardCoverImages(boardId: Int, stacks: List<Stack>) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession() ?: return@launch
                
                // Get all cards that have attachments
                val cardsWithAttachments = stacks.flatMap { stack ->
                    stack.cards.filter { it.attachmentCount ?: 0 > 0 }
                        .map { card -> Triple(stack.id, card, card.attachmentCount ?: 0) }
                }
                
                if (cardsWithAttachments.isEmpty()) {
                    return@launch
                }
                
                println("DeckViewModel: ==================== LOADING COVER IMAGES ====================")
                println("DeckViewModel: Found ${cardsWithAttachments.size} cards with attachments")
                
                // Load attachments for each card that has them
                cardsWithAttachments.forEach { (stackId, card, attachmentCount) ->
                    println("DeckViewModel: Loading attachments for card '${card.title}' ($attachmentCount attachments)")
                    
                    deckRepository.getAttachments(account, boardId, stackId, card.id)
                        .onSuccess { attachments ->
                            // Filter only image attachments
                            val imageAttachments = attachments.filter { attachment ->
                                attachment.extendedData?.mimetype?.startsWith("image/") == true
                            }
                            
                            if (imageAttachments.isNotEmpty()) {
                                println("DeckViewModel: Found ${imageAttachments.size} image attachments for card '${card.title}'")
                                
                                // Update the card with its attachments
                                val updatedCard = card.copy(attachments = imageAttachments)
                                updateCardInStacks(updatedCard)
                            }
                        }
                        .onFailure { error ->
                            println("DeckViewModel: Error loading attachments for card ${card.id}: ${error.message}")
                        }
                }
            } catch (e: Exception) {
                println("DeckViewModel: Error loading card cover images: ${e.message}")
            }
        }
    }
    
    private fun updateCardInStacks(updatedCard: Card) {
        _uiState.update { state ->
            val updatedStacks = state.boardStacks.map { stack ->
                val updatedCards = stack.cards.map { card ->
                    if (card.id == updatedCard.id) updatedCard else card
                }
                stack.copy(cards = updatedCards)
            }
            state.copy(boardStacks = updatedStacks)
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
    
    fun createNewStack(boardId: Int, title: String) {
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
    
    fun createNewCard(stackId: Int, title: String, description: String = "") {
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
    
    fun moveCard(cardId: Int, targetStackId: Int, currentStackId: Int, order: Int = 999) {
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
    
    fun deleteCard(cardId: Int, stackId: Int) {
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
    
    fun moveCard(card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                val board = _uiState.value.selectedBoard
                
                if (account != null && board != null) {
                    println("DeckViewModel: ==================== MOVE CARD START ====================")
                    println("DeckViewModel: Moving card '${card.title}' (ID: ${card.id})")
                    println("DeckViewModel: From stack $fromStackId to stack $toStackId at position $newIndex")
                    
                    // Just call the API, don't update the UI (the drag library already did that)
                    deckRepository.reorderCard(
                        account = account,
                        boardId = board.id,
                        stackId = fromStackId,
                        cardId = card.id,
                        order = newIndex,
                        newStackId = if (fromStackId != toStackId) toStackId else fromStackId
                    )
                        .onSuccess { updatedCard ->
                            println("DeckViewModel: ==================== API SUCCESS ====================")
                            println("DeckViewModel: Server confirmed - card '${updatedCard.title}' now has order ${updatedCard.order}")
                            
                            // Success! The visual state is already correct, nothing to do
                            // Optional: Clear any previous error
                            _uiState.update { it.copy(error = null) }
                        }
                        .onFailure { error ->
                            println("DeckViewModel: ==================== API FAILURE ====================")
                            println("DeckViewModel: Error moving card: ${error.message}")
                            
                            // Show error message
                            _uiState.update { 
                                it.copy(error = "Failed to move card. Reverting...")
                            }
                            
                            // Reload to restore correct state from server
                            // The reload will update the cards back to their correct positions
                            delay(500) // Small delay so user sees the error message
                            loadBoardDetails(board.id)
                            
                            // Clear error after reload
                            delay(2000)
                            _uiState.update { it.copy(error = null) }
                        }
                }
            } catch (e: Exception) {
                println("DeckViewModel: ==================== EXCEPTION ====================")
                println("DeckViewModel: Exception moving card: ${e.message}")
                
                _uiState.update { 
                    it.copy(error = "Error: ${e.message}. Reverting...")
                }
                
                // Reload on exception
                _uiState.value.selectedBoard?.let { board ->
                    delay(500)
                    loadBoardDetails(board.id)
                    delay(2000)
                    _uiState.update { it.copy(error = null) }
                }
            }
        }
    } 
    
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
    
    // View preference toggles
    fun toggleShowArchivedCards() {
        _uiState.update { it.copy(showArchivedCards = !it.showArchivedCards) }
    }
    
    fun toggleShowArchived() {
        _uiState.update { it.copy(showArchived = !it.showArchived) }
    }
    
    fun toggleCompactMode() {
        _uiState.update { it.copy(isCompactMode = !it.isCompactMode) }
    }
    
    fun toggleShowCardCoverImages() {
        val newValue = !_uiState.value.showCardCoverImages
        _uiState.update { it.copy(showCardCoverImages = newValue) }
        
        // If enabling cover images and we have a selected board, load the cover images
        if (newValue) {
            val selectedBoard = _uiState.value.selectedBoard
            val stacks = _uiState.value.boardStacks
            if (selectedBoard != null && stacks.isNotEmpty()) {
                loadCardCoverImages(selectedBoard.id, stacks)
            }
        }
    }
    
    // Filter methods
    fun toggleTagFilter(label: Label) {
        _uiState.update { state ->
            val newTags = if (state.filterByTags.contains(label)) {
                state.filterByTags - label
            } else {
                state.filterByTags + label
            }
            state.copy(
                filterByTags = newTags,
                hasActiveFilters = checkHasActiveFilters(
                    newTags,
                    state.filterByUsers,
                    state.filterByStatus,
                    state.filterByDueDate
                )
            )
        }
    }
    
    fun toggleUserFilter(user: Owner) {
        _uiState.update { state ->
            val newUsers = if (state.filterByUsers.contains(user)) {
                state.filterByUsers - user
            } else {
                state.filterByUsers + user
            }
            state.copy(
                filterByUsers = newUsers,
                hasActiveFilters = checkHasActiveFilters(
                    state.filterByTags,
                    newUsers,
                    state.filterByStatus,
                    state.filterByDueDate
                )
            )
        }
    }
    
    fun setStatusFilter(status: CardFilterStatus) {
        _uiState.update { state ->
            state.copy(
                filterByStatus = status,
                hasActiveFilters = checkHasActiveFilters(
                    state.filterByTags,
                    state.filterByUsers,
                    status,
                    state.filterByDueDate
                )
            )
        }
    }
    
    fun setDueDateFilter(filter: DueDateFilter) {
        _uiState.update { state ->
            state.copy(
                filterByDueDate = filter,
                hasActiveFilters = checkHasActiveFilters(
                    state.filterByTags,
                    state.filterByUsers,
                    state.filterByStatus,
                    filter
                )
            )
        }
    }
    
    fun clearAllFilters() {
        _uiState.update { state ->
            state.copy(
                filterByTags = emptySet(),
                filterByUsers = emptySet<Owner>(),
                filterByStatus = CardFilterStatus.ALL,
                filterByDueDate = DueDateFilter.ALL,
                hasActiveFilters = false
            )
        }
    }
    
    fun hasActiveFilters(): Boolean {
        return _uiState.value.hasActiveFilters
    }
    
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
    
    private fun checkHasActiveFilters(
        tags: Set<Label>,
        users: Set<Owner>,
        status: CardFilterStatus,
        dueDate: DueDateFilter
    ): Boolean {
        return tags.isNotEmpty() || 
               users.isNotEmpty() || 
               status != CardFilterStatus.ALL || 
               dueDate != DueDateFilter.ALL
    }
    
    /**
     * Clear the boards cache and reload data
     * This is useful when returning to the boards screen to ensure fresh data
     */
    fun refreshBoards() {
        deckRepository.clearBoardsCache()
        loadBoards()
    }
}
