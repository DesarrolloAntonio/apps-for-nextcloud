package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.attachment.AttachmentRepository

/**
 * ViewModel responsible for managing the content of a single board.
 * Handles stacks, cards, filtering, and board-specific operations.
 * Also handles move/copy operations between boards.
 */
class BoardContentViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: DeckPreferencesRepository,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository,
    private val attachmentRepository: AttachmentRepository,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val manageStacksUseCase: ManageStacksUseCase
) : ViewModel() {
    
    private val logger = Logger.withTag("BoardContentViewModel")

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
        if (_boardId.value == boardId) {
            return
        }

        _boardId.value = boardId
        
        viewModelScope.launch {
            val account = authRepository.getCurrentSession()
            if (account != null) {
                launch {
                    boardRepository.observeBoard(account, boardId)
                        .collect { board ->
                            _board.value = board
                        }
                }
                
                launch {
                    stackRepository.observeStacks(boardId)
                        .collect { stacks ->
                            val sortedStacks = stacks.map { stack ->
                                stack.copy(cards = stack.cards.sortedBy { it.order })
                            }
                            _stacks.value = sortedStacks
                            
                            if (showCardCoverImages.value) {
                                loadCardCoverImages(boardId, sortedStacks)
                            }
                        }
                }
            }
        }
        
        refreshBoard()
        refreshStacks()
    }

    private fun refreshBoard() {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            val account = authRepository.getCurrentSession()
            if (account != null) {
                boardRepository.refreshBoard(account, boardId)
                    .onFailure { error ->
                        logger.e(error) { "Error refreshing board" }
                    }
            }
        }
    }

    private fun refreshStacks() {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    stackRepository.refreshStacks(account, boardId)
                        .onFailure { error ->
                            _error.value = error.message ?: "Error loading board details"
                        }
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
                    attachmentRepository.getAttachments(account, boardId, stackId, card.id)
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
                println("BoardContentViewModel: Error loading card cover images: ${e.message}")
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
                val cardUserUids =
                    card.assignedUsers?.map { it.participant.uid }?.toSet() ?: emptySet()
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

    fun createStack(title: String) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.createStack(account, boardId, title)
                        .onSuccess {
                            refreshBoard()
                            refreshStacks()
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
                            refreshStacks()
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
                            _error.value = "Failed to move card. Reverting..."
                            delay(500)
                            refreshStacks()
                            delay(2000)
                            _error.value = null
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error: ${e.message}. Reverting..."
                delay(500)
                refreshStacks()
                delay(2000)
                _error.value = null
            }
        }
    }

    fun deleteCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = authRepository.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.deleteCard(account, boardId, stackId, cardId)
                        .onSuccess {
                            refreshStacks()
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
                            refreshStacks()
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
                        refreshStacks()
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
                    manageStacksUseCase.deleteStack(account, boardId, stackId)
                        .onSuccess {
                            refreshStacks()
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
                                refreshStacks()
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
