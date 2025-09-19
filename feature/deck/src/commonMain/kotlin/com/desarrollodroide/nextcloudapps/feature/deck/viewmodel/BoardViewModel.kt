package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/**
 * ViewModel responsible for managing the state of a single board.
 * Handles stacks, cards, filtering, and board-specific operations.
 */
class BoardViewModel(
    private val deckRepository: DeckRepository,
    private val authRepository: AuthRepository,
    private val preferencesRepository: DeckPreferencesRepository
) : ViewModel() {
    
    private val _boardId = MutableStateFlow<Int?>(null)
    private val _board = MutableStateFlow<Board?>(null)
    private val _stacks = MutableStateFlow<List<Stack>>(emptyList())
    private val _isLoading = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    
    // Filter states
    private val _filterByTags = MutableStateFlow<Set<Label>>(emptySet())
    private val _filterByUsers = MutableStateFlow<Set<Owner>>(emptySet())
    private val _filterByStatus = MutableStateFlow(CardFilterStatus.ALL)
    private val _filterByDueDate = MutableStateFlow(DueDateFilter.ALL)
    
    // Get preferences from repository
    private val showArchivedCards = preferencesRepository.getShowArchivedCards()
    private val showCardCoverImages = preferencesRepository.getShowCardCoverImages()
    private val isCompactMode = preferencesRepository.getCompactMode()
    
    // UI state that combines all the states
    val uiState: StateFlow<BoardUiState> = combine(
        _board,
        _stacks,
        _isLoading,
        _error,
        showArchivedCards,
        showCardCoverImages,
        isCompactMode,
        _filterByTags,
        _filterByUsers,
        _filterByStatus,
        _filterByDueDate
    ) { values ->
        val board = values[0] as Board?
        val stacks = values[1] as List<Stack>
        val isLoading = values[2] as Boolean
        val error = values[3] as String?
        val showArchivedCards = values[4] as Boolean
        val showCardCoverImages = values[5] as Boolean
        val isCompactMode = values[6] as Boolean
        val filterByTags = values[7] as Set<Label>
        val filterByUsers = values[8] as Set<Owner>
        val filterByStatus = values[9] as CardFilterStatus
        val filterByDueDate = values[10] as DueDateFilter
        
        // Apply filters to stacks
        val filteredStacks = stacks.map { stack ->
            stack.copy(
                cards = filterCards(
                    cards = stack.cards,
                    showArchived = showArchivedCards,
                    filterByTags = filterByTags,
                    filterByUsers = filterByUsers,
                    filterByStatus = filterByStatus,
                    filterByDueDate = filterByDueDate
                )
            )
        }
        
        BoardUiState(
            board = board,
            stacks = filteredStacks,
            isLoading = isLoading,
            error = error,
            showArchivedCards = showArchivedCards,
            showCardCoverImages = showCardCoverImages,
            isCompactMode = isCompactMode,
            filterByTags = filterByTags,
            filterByUsers = filterByUsers,
            filterByStatus = filterByStatus,
            filterByDueDate = filterByDueDate,
            hasActiveFilters = hasActiveFilters(filterByTags, filterByUsers, filterByStatus, filterByDueDate)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BoardUiState()
    )
    
    /**
     * Load a board by its ID
     */
    fun loadBoard(boardId: Int) {
        if (_boardId.value == boardId && _board.value != null) {
            // Board already loaded
            return
        }
        
        _boardId.value = boardId
        loadBoardDetails()
    }
    
    /**
     * Reload the current board
     */
    fun refreshBoard() {
        _boardId.value?.let { loadBoardDetails() }
    }
    
    private fun loadBoardDetails() {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    // Load board details
                    deckRepository.getBoard(account, boardId)
                        .onSuccess { board ->
                            _board.value = board
                        }
                        .onFailure { error ->
                            println("BoardViewModel: Error loading board: ${error.message}")
                        }
                    
                    // Load stacks with cards
                    deckRepository.getStacks(account, boardId)
                        .onSuccess { stacks ->
                            // Ensure cards are sorted by order
                            val sortedStacks = stacks.map { stack ->
                                stack.copy(cards = stack.cards.sortedBy { it.order })
                            }
                            _stacks.value = sortedStacks
                            
                            // Load card cover images if enabled
                            if (showCardCoverImages.value) {
                                loadCardCoverImages(boardId, sortedStacks)
                            }
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error loading board details"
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
    
    private fun loadCardCoverImages(boardId: Int, stacks: List<Stack>) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession() ?: return@launch
                
                val cardsWithAttachments = stacks.flatMap { stack ->
                    stack.cards.filter { it.attachmentCount ?: 0 > 0 }
                        .map { card -> Triple(stack.id, card, card.attachmentCount ?: 0) }
                }
                
                if (cardsWithAttachments.isEmpty()) return@launch
                
                cardsWithAttachments.forEach { (stackId, card, _) ->
                    deckRepository.getAttachments(account, boardId, stackId, card.id)
                        .onSuccess { attachments ->
                            val imageAttachments = attachments.filter { attachment ->
                                attachment.extendedData?.mimetype?.startsWith("image/") == true
                            }
                            
                            if (imageAttachments.isNotEmpty()) {
                                updateCardInStacks(card.copy(attachments = imageAttachments))
                            }
                        }
                }
            } catch (e: Exception) {
                println("BoardViewModel: Error loading card cover images: ${e.message}")
            }
        }
    }
    
    private fun updateCardInStacks(updatedCard: Card) {
        _stacks.update { stacks ->
            stacks.map { stack ->
                val updatedCards = stack.cards.map { card ->
                    if (card.id == updatedCard.id) updatedCard else card
                }
                stack.copy(cards = updatedCards)
            }
        }
    }
    
    /**
     * Filter cards based on current filter criteria
     */
    private fun filterCards(
        cards: List<Card>,
        showArchived: Boolean,
        filterByTags: Set<Label>,
        filterByUsers: Set<Owner>,
        filterByStatus: CardFilterStatus,
        filterByDueDate: DueDateFilter
    ): List<Card> {
        return cards.filter { card ->
            // Filter by archived status
            if (!showArchived && card.archived) {
                return@filter false
            }
            
            // Filter by tags
            if (filterByTags.isNotEmpty()) {
                val cardLabelIds = card.labels?.map { it.id }?.toSet() ?: emptySet()
                val filterLabelIds = filterByTags.map { it.id }.toSet()
                if (!cardLabelIds.any { it in filterLabelIds }) {
                    return@filter false
                }
            }
            
            // Filter by users
            if (filterByUsers.isNotEmpty()) {
                val cardUserUids = card.assignedUsers?.map { it.participant.uid }?.toSet() ?: emptySet()
                val filterUserUids = filterByUsers.map { it.uid }.toSet()
                if (!cardUserUids.any { it in filterUserUids }) {
                    return@filter false
                }
            }
            
            // Filter by status
            when (filterByStatus) {
                CardFilterStatus.ACTIVE -> {
                    if (!card.done.isNullOrEmpty()) {
                        return@filter false
                    }
                }
                CardFilterStatus.COMPLETED -> {
                    if (card.done.isNullOrEmpty()) {
                        return@filter false
                    }
                }
                CardFilterStatus.ARCHIVED -> {
                    if (!card.archived) {
                        return@filter false
                    }
                }
                CardFilterStatus.ALL -> {
                    // No filtering needed
                }
            }
            
            // Filter by due date
            when (filterByDueDate) {
                DueDateFilter.NO_DUE_DATE -> {
                    if (!card.duedate.isNullOrEmpty()) {
                        return@filter false
                    }
                }
                DueDateFilter.OVERDUE -> {
                    // TODO: Implement when date parsing is available
                }
                DueDateFilter.TODAY -> {
                    // TODO: Implement when date parsing is available
                }
                DueDateFilter.WEEK -> {
                    // TODO: Implement when date parsing is available
                }
                DueDateFilter.MONTH -> {
                    // TODO: Implement when date parsing is available
                }
                DueDateFilter.ALL, DueDateFilter.NO_FILTER -> {
                    // No filtering needed
                }
            }
            
            true
        }
    }
    
    /**
     * Create a new stack in the current board
     */
    fun createStack(title: String) {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.createStack(account, boardId, title)
                        .onSuccess {
                            loadBoardDetails()
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error creating stack"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }
    
    /**
     * Create a new card in a stack
     */
    fun createCard(stackId: Int, title: String, description: String = "") {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val request = com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest(
                        title = title,
                        description = description,
                        order = 999 // Will be placed at the end
                    )
                    
                    deckRepository.createCard(account, boardId, stackId, request)
                        .onSuccess {
                            loadBoardDetails()
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error creating card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }
    
    /**
     * Move a card between stacks or reorder within the same stack
     */
    fun moveCard(card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.reorderCard(
                        account = account,
                        boardId = boardId,
                        stackId = fromStackId,
                        cardId = card.id,
                        order = newIndex,
                        newStackId = if (fromStackId != toStackId) toStackId else fromStackId
                    )
                        .onSuccess {
                            // Success - the UI is already updated optimistically
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = "Failed to move card. Reverting..."
                            // Reload to restore correct state
                            delay(500)
                            loadBoardDetails()
                            delay(2000)
                            _error.value = null
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error: ${e.message}. Reverting..."
                delay(500)
                loadBoardDetails()
                delay(2000)
                _error.value = null
            }
        }
    }
    
    /**
     * Delete a card
     */
    fun deleteCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    deckRepository.deleteCard(account, boardId, stackId, cardId)
                        .onSuccess {
                            loadBoardDetails()
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error deleting card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }
    
    // Filter control methods
    fun toggleShowArchivedCards() {
        viewModelScope.launch {
            preferencesRepository.setShowArchivedCards(!showArchivedCards.value)
        }
    }
    
    fun toggleCompactMode() {
        viewModelScope.launch {
            preferencesRepository.setCompactMode(!isCompactMode.value)
        }
    }
    
    fun toggleShowCardCoverImages() {
        viewModelScope.launch {
            val newValue = !showCardCoverImages.value
            preferencesRepository.setShowCardCoverImages(newValue)
            
            if (newValue) {
                _boardId.value?.let { boardId ->
                    if (_stacks.value.isNotEmpty()) {
                        loadCardCoverImages(boardId, _stacks.value)
                    }
                }
            }
        }
    }
    
    fun toggleTagFilter(label: Label) {
        _filterByTags.update { tags ->
            if (tags.contains(label)) {
                tags - label
            } else {
                tags + label
            }
        }
    }
    
    fun toggleUserFilter(user: Owner) {
        _filterByUsers.update { users ->
            if (users.contains(user)) {
                users - user
            } else {
                users + user
            }
        }
    }
    
    fun setStatusFilter(status: CardFilterStatus) {
        _filterByStatus.value = status
    }
    
    fun setDueDateFilter(filter: DueDateFilter) {
        _filterByDueDate.value = filter
    }
    
    fun clearAllFilters() {
        _filterByTags.value = emptySet()
        _filterByUsers.value = emptySet()
        _filterByStatus.value = CardFilterStatus.ALL
        _filterByDueDate.value = DueDateFilter.ALL
    }
    
    fun hasActiveFilters(): Boolean {
        return hasActiveFilters(
            _filterByTags.value,
            _filterByUsers.value,
            _filterByStatus.value,
            _filterByDueDate.value
        )
    }
    
    private fun hasActiveFilters(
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
    
    fun clearError() {
        _error.value = null
    }
}

/**
 * UI State for the board screen
 */
data class BoardUiState(
    val board: Board? = null,
    val stacks: List<Stack> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showArchivedCards: Boolean = false,
    val showCardCoverImages: Boolean = true,
    val isCompactMode: Boolean = false,
    val filterByTags: Set<Label> = emptySet(),
    val filterByUsers: Set<Owner> = emptySet(),
    val filterByStatus: CardFilterStatus = CardFilterStatus.ALL,
    val filterByDueDate: DueDateFilter = DueDateFilter.ALL,
    val hasActiveFilters: Boolean = false
)
