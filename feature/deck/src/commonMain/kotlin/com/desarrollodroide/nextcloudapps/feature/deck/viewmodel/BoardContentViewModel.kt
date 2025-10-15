package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ToggleOfflineBoardUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel responsible for managing the content of a single board.
 * Handles stacks, cards, filtering, and board-specific operations.
 * Also handles move/copy operations between boards.
 */
class BoardContentViewModel(
    private val preferencesRepository: DeckPreferencesRepository,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository,
    private val authRepository: AuthRepository,
    private val loadBoardUseCase: LoadBoardUseCase,
    private val toggleOfflineBoardUseCase: ToggleOfflineBoardUseCase,
    private val loadCardImagesUseCase: LoadCardImagesUseCase,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val manageStacksUseCase: ManageStacksUseCase,
    private val syncPendingOperationsUseCase: com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
) : ViewModel() {
    
    private val logger = Logger.withTag("BoardContentViewModel")

    private val _boardId = MutableStateFlow<Int?>(null)
    private val _board = MutableStateFlow<Board?>(null)
    private val _stacks = MutableStateFlow<List<Stack>>(emptyList())
    private val _isLoading = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    private val _isDownloadingOffline = MutableStateFlow(false)
    
    val isDownloadingOffline: StateFlow<Boolean> = _isDownloadingOffline.asStateFlow()

    // Filter states
    private val _filterByTags = MutableStateFlow<Set<Label>>(emptySet())
    private val _filterByUsers = MutableStateFlow<Set<Owner>>(emptySet())
    private val _filterByStatus = MutableStateFlow(CardFilterStatus.ALL)
    private val _filterByDueDate = MutableStateFlow(DueDateFilter.ALL)
    
    val isAvailableOffline: StateFlow<Boolean> = _boardId.flatMapLatest { boardId ->
        if (boardId == null) {
            flowOf(false)
        } else {
            preferencesRepository.observeOfflineBoards()
                .map { offlineBoards -> boardId in offlineBoards }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )
    
    // Pending sync count for current board only
    val pendingSyncCount: StateFlow<Int> = _boardId.flatMapLatest { boardId ->
        if (boardId == null) {
            flowOf(0)
        } else {
            combine(
                stackRepository.observePendingCreateStacks(boardId),
                stackRepository.observePendingUpdateStacks(boardId),
                stackRepository.observePendingDeleteStacks(boardId),
                cardRepository.observePendingCreateCards(),
                cardRepository.observePendingUpdateCards(),
                cardRepository.observePendingDeleteCards()
            ) { arrays: Array<*> ->
                @Suppress("UNCHECKED_CAST")
                val createStacks = arrays[0] as List<Stack>
                @Suppress("UNCHECKED_CAST")
                val updateStacks = arrays[1] as List<Stack>
                @Suppress("UNCHECKED_CAST")
                val deleteStacks = arrays[2] as List<Stack>
                @Suppress("UNCHECKED_CAST")
                val createCards = arrays[3] as List<Card>
                @Suppress("UNCHECKED_CAST")
                val updateCards = arrays[4] as List<Card>
                @Suppress("UNCHECKED_CAST")
                val deleteCards = arrays[5] as List<Card>
                
                // Filter cards by this board's stacks
                val boardStackIds = _stacks.value.map { it.id }.toSet()
                val boardCreateCards = createCards.filter { it.stackId in boardStackIds }
                val boardUpdateCards = updateCards.filter { it.stackId in boardStackIds }
                val boardDeleteCards = deleteCards.filter { it.stackId in boardStackIds }
                
                createStacks.size + updateStacks.size + deleteStacks.size +
                boardCreateCards.size + boardUpdateCards.size + boardDeleteCards.size
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )
    
    // Pending sync items - usar el mismo patrón que BoardsListViewModel
    val pendingSyncItems: StateFlow<List<com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation>> = 
        syncPendingOperationsUseCase.observePendingSyncItems()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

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
            hasActiveFilters = hasActiveFilters(
                filterByTags,
                filterByUsers,
                filterByStatus,
                filterByDueDate
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BoardUiState()
    )

    fun loadBoard(boardId: Int) {
        if (_boardId.value == boardId) return
        
        _boardId.value = boardId
        
        viewModelScope.launch {
            val account = authRepository.getCurrentSession()
            if (account != null) {
                // 1. Observar BD (muestra cache inmediatamente)
                launch {
                    boardRepository.observeBoard(account, boardId)
                        .collect { board -> 
                            logger.d { "📋 Board observed: ${board?.title}" }
                            _board.value = board 
                        }
                }
                
                launch {
                    stackRepository.observeStacks(boardId)
                        .collect { stacks ->
                            logger.d { "📚 Stacks observed: ${stacks.size} stacks" }
                            
                            val sortedStacks = stacks.map { stack ->
                                stack.copy(cards = stack.cards.sortedBy { it.order })
                            }
                            _stacks.value = sortedStacks
                            
                            if (showCardCoverImages.value) {
                                sortedStacks.forEach { stack ->
                                    loadImagesForStack(stack.id)
                                }
                            }
                        }
                }
                
                // 2. Refresh en background usando Use Case
                launch { 
                    _isLoading.value = true
                    logger.d { "🔄 Starting refresh for board $boardId" }
                    
                    loadBoardUseCase(boardId)
                        .onFailure { error ->
                            // Solo mostrar error si NO hay datos en cache
                            if (_stacks.value.isEmpty()) {
                                _error.value = error.message
                                logger.e(error) { "Error loading board (no cache available)" }
                            } else {
                                logger.w { "Refresh failed but cache available: ${error.message}" }
                            }
                        }
                    
                    logger.d { "✅ Refresh completed for board $boardId" }
                    _isLoading.value = false
                }
            }
        }
    }
    
    fun loadImagesForStack(stackId: Int) {
        if (!showCardCoverImages.value) return
        
        val boardId = _boardId.value ?: return
        val stack = _stacks.value.find { it.id == stackId } ?: return
        
        viewModelScope.launch {
            loadCardImagesUseCase(boardId, stackId, stack.cards)
                .onSuccess { attachmentsByCard ->
                    if (attachmentsByCard.isNotEmpty()) {
                        _stacks.update { stacks ->
                            stacks.map { s ->
                                if (s.id == stackId) {
                                    s.copy(
                                        cards = s.cards.map { card ->
                                            attachmentsByCard[card.id]?.let { attachments ->
                                                card.copy(attachments = attachments)
                                            } ?: card
                                        }
                                    )
                                } else {
                                    s
                                }
                            }
                        }
                    }
                }
                .onFailure { error ->
                    logger.w { "Failed to load images for stack $stackId: ${error.message}" }
                }
        }
    }



    /**
     * Update a specific card in the local stacks state
     */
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
     * Add an assigned user to a specific card
     */
    private fun addAssignedUserToCard(cardId: Int, assignedUser: AssignedUser) {
        _stacks.update { stacks ->
            stacks.map { stack ->
                val updatedCards = stack.cards.map { card ->
                    if (card.id == cardId) {
                        val currentUsers = card.assignedUsers?.toMutableList() ?: mutableListOf()
                        // Check if user is not already assigned
                        if (!currentUsers.any { it.participant.uid == assignedUser.participant.uid }) {
                            currentUsers.add(assignedUser)
                        }
                        card.copy(assignedUsers = currentUsers)
                    } else {
                        card
                    }
                }
                stack.copy(cards = updatedCards)
            }
        }
    }

    /**
     * Remove an assigned user from a specific card
     */
    private fun removeAssignedUserFromCard(cardId: Int, userId: String) {
        _stacks.update { stacks ->
            stacks.map { stack ->
                val updatedCards = stack.cards.map { card ->
                    if (card.id == cardId) {
                        val currentUsers = card.assignedUsers?.toMutableList() ?: mutableListOf()
                        currentUsers.removeAll { it.participant.uid == userId }
                        card.copy(assignedUsers = currentUsers)
                    } else {
                        card
                    }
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
            // Filter by status first (takes priority)
            when (filterByStatus) {
                CardFilterStatus.ACTIVE -> {
                    if (!card.done.isNullOrEmpty() || card.archived) {
                        return@filter false
                    }
                }

                CardFilterStatus.COMPLETED -> {
                    if (card.done.isNullOrEmpty() || card.archived) {
                        return@filter false
                    }
                }

                CardFilterStatus.ARCHIVED -> {
                    if (!card.archived) {
                        return@filter false
                    }
                }

                CardFilterStatus.ALL -> {
                    if (!showArchived && card.archived) {
                        return@filter false
                    }
                }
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
                val cardUserUids =
                    card.assignedUsers?.map { it.participant.uid }?.toSet() ?: emptySet()
                val filterUserUids = filterByUsers.map { it.uid }.toSet()
                if (!cardUserUids.any { it in filterUserUids }) {
                    return@filter false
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

    fun createStack(title: String) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.createStack(
                        account = account,
                        boardId = boardId,
                        title = title
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId)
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

    fun createCard(stackId: Int, title: String, description: String = "") {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.createCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        title = title,
                        description = description
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId)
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

    fun moveCard(card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.moveCard(
                        account = account,
                        boardId = boardId,
                        stackId = fromStackId,
                        cardId = card.id,
                        newStackId = if (fromStackId != toStackId) toStackId else fromStackId,
                        position = newIndex
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            // No revertir - el cambio ya se guardó localmente en el repository
                            logger.w { "Move card failed but saved locally: ${error.message}" }
                        }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error moving card: ${e.message}" }
            }
        }
    }

    fun deleteCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.deleteCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId)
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
            preferencesRepository.setShowCardCoverImages(!showCardCoverImages.value)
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

    // Card operations for CardMenuActions

    /**
     * Update card title using card information already available
     */
    fun updateCardTitle(card: Card, newTitle: String) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = card.stackId,
                        cardId = card.id,
                        title = newTitle
                    )
                        .onSuccess { updatedCard ->
                            // ✅ API returned updated card, update local state
                            updateCardInStacks(updatedCard)
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error updating card title"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Toggle card done status
     */
    fun toggleCardDone(cardId: Int, stackId: Int, currentlyDone: Boolean) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    // Find the card to get its current title
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }
                    
                    if (card != null) {
                        manageCardsUseCase.toggleCardDone(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            isDone = currentlyDone,
                            currentTitle = card.title
                        )
                            .onSuccess { updatedCard ->
                                // ✅ API returned updated card, update local state
                                updateCardInStacks(updatedCard)
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating card status"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Archive a card
     */
    fun archiveCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    // Find the card to get its current title
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }
                    
                    if (card != null) {
                        manageCardsUseCase.archiveCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            currentTitle = card.title
                        )
                            .onSuccess { updatedCard ->
                                // ✅ API returned updated card, update local state
                                updateCardInStacks(updatedCard)
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error archiving card"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Assign current user to card
     */
    fun assignCurrentUserToCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.assignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = account.username
                    )
                        .onSuccess { assignedUser ->
                            // ✅ API returned the real AssignedUser, update only this card
                            addAssignedUserToCard(cardId, assignedUser)
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error assigning user to card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /**
     * Unassign current user from card
     */
    fun unassignCurrentUserFromCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.unassignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = account.username
                    )
                        .onSuccess {
                            // ✅ API succeeded, remove user from this card
                            removeAssignedUserFromCard(cardId, account.username)
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error unassigning user from card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun clearError() {
        _error.value = null
    }
    
    fun syncCurrentBoard() {
        val boardId = _boardId.value ?: return
        viewModelScope.launch {
            loadBoardUseCase(boardId)
        }
    }

    // ===== STACK OPERATIONS =====

    fun renameStack(stackId: Int, newTitle: String) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.updateStack(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        title = newTitle
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId)
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error renaming stack"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun archiveAllCardsInStack(stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    val stack = _stacks.value.find { it.id == stackId }
                    if (stack != null) {
                        stack.cards.forEach { card ->
                            if (!card.archived) {
                                manageCardsUseCase.archiveCard(
                                    account = account,
                                    boardId = boardId,
                                    stackId = stackId,
                                    cardId = card.id,
                                    currentTitle = card.title
                                )
                            }
                        }
                        loadBoardUseCase(boardId)
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun deleteStack(stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.deleteStack(
                        account = account,
                        boardId = boardId,
                        stackId = stackId
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId)
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error deleting stack"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    // ===== MOVE/COPY CARD BETWEEN BOARDS =====
    
    /**
     * Get all available boards for move/copy operations
     * Returns a reactive Flow that updates when boards change
     */
    fun getAvailableBoards(): Flow<List<Board>> {
        return flow {
            val account = authRepository.getCurrentSession()
            if (account != null) {
                boardRepository.observeBoards(account)
                    .collect { boards ->
                        emit(boards.filter { !it.archived })
                    }
            } else {
                emit(emptyList())
            }
        }
    }

    /**
     * Get stacks for a specific board (used in move/copy dialog)
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> {
        return try {
            val account = authRepository.getCurrentSession()
            if (account != null) {
                val result = stackRepository.getStacks(account, boardId)
                result.getOrNull() ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            logger.e(e) { "Error loading stacks for board $boardId" }
            emptyList()
        }
    }

    fun moveCardToBoard(
        card: Card,
        sourceBoardId: Int,
        sourceStackId: Int,
        targetBoardId: Int,
        targetStackId: Int
    ) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    cardRepository.createCard(
                        account = account,
                        boardId = targetBoardId,
                        stackId = targetStackId,
                        request = CreateCardRequest(
                            title = card.title,
                            type = card.type,
                            description = card.description,
                            order = 0,
                            duedate = card.duedate
                        )
                    ).onSuccess {
                        cardRepository.deleteCard(
                            account = account,
                            boardId = sourceBoardId,
                            stackId = sourceStackId,
                            cardId = card.id
                        ).onSuccess {
                            if (sourceBoardId == _boardId.value) {
                                loadBoardUseCase(sourceBoardId)
                            }
                            _error.value = null
                        }.onFailure { error ->
                            _error.value = "Card copied but original not deleted: ${error.message}"
                        }
                    }.onFailure { error ->
                        _error.value = "Failed to move card: ${error.message}"
                    }
                }
            } catch (e: Exception) {
                _error.value = "Error moving card: ${e.message}"
            }
        }
    }

    /**
     * Copy a card to another board/stack
     */
    fun copyCardToBoard(
        card: Card,
        targetBoardId: Int,
        targetStackId: Int
    ) {
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    cardRepository.createCard(
                        account = account,
                        boardId = targetBoardId,
                        stackId = targetStackId,
                        request = CreateCardRequest(
                            title = card.title,
                            type = card.type,
                            description = card.description,
                            order = 0, // Add to top
                            duedate = card.duedate
                        )
                    ).onSuccess {
                        _error.value = null
                    }.onFailure { error ->
                        _error.value = "Failed to copy card: ${error.message}"
                    }
                }
            } catch (e: Exception) {
                _error.value = "Error copying card: ${e.message}"
            }
        }
    }
    fun syncAll() {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null
                    
                    syncPendingOperationsUseCase.syncPendingOperations(account)
                        .onSuccess { syncedCount ->
                            logger.d { "✅ Synced $syncedCount operations" }
                            loadBoardUseCase(boardId)
                        }
                        .onFailure { error ->
                            logger.e(error) { "❌ Sync failed" }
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
    
    fun toggleOfflineAvailability() {
        val boardId = _boardId.value ?: return
        
        viewModelScope.launch {
            _isDownloadingOffline.value = true
            
            toggleOfflineBoardUseCase(boardId, isAvailableOffline.value)
                .onFailure { error ->
                    _error.value = error.message
                    logger.e(error) { "Failed to toggle offline availability" }
                }
            
            _isDownloadingOffline.value = false
        }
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
