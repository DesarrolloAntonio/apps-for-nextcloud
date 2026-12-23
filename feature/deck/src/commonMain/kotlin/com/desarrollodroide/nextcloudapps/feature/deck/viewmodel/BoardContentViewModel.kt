package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.DeckPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageAttachmentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCommentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.feature.deck.utils.cleanCardTitle
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.because
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BoardContentViewModel(
    private val sessionUseCase: SessionUseCase,
    private val preferencesUseCase: DeckPreferencesUseCase,
    private val observeBoardsUseCase: ObserveBoardsUseCase,
    private val loadBoardUseCase: LoadBoardUseCase,
    private val loadCardImagesUseCase: LoadCardImagesUseCase,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val manageStacksUseCase: ManageStacksUseCase,
    private val syncPendingOperationsUseCase: SyncPendingOperationsUseCase,
    private val manageBoardUseCase: ManageBoardUseCase,
    private val manageCommentsUseCase: ManageCommentsUseCase,
    private val manageAttachmentsUseCase: ManageAttachmentsUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BoardContentViewModel")

    private val _boardId = MutableStateFlow<Int?>(null)

    /**
     * The board and whether its load has finished, in ONE flow: what is read together is written together.
     *
     * As two flows they would reach [uiState] by different paths, and every `combine` in between yields, which on
     * `Main.immediate` goes to the Handler queue. When switching boards the null of the board would arrive first: for
     * one frame there would be `board = null` with the PREVIOUS board's `initialLoadComplete = true`, which is drawn
     * as "Board not found".
     */
    private data class BoardLoad(val board: Board? = null, val initialLoadComplete: Boolean = false)
    private val _boardLoad = MutableStateFlow(BoardLoad())
    private val _error = MutableStateFlow<UiText?>(null)
    private val _apiLoadComplete = MutableStateFlow(false) // True when API call has finished

    /**
     * Manual reload in progress.
     *
     * It is kept apart and NOT inside [BoardUiState] on purpose: that data class is built by hand
     * in `BoardWorkspaceView.swift`, and Kotlin default values do not cross to Obj-C, so adding a
     * field to it would silently break the iOS build (Android would compile the same).
     */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** Writes in flight. A counter and not a boolean: they can overlap. */
    private val _writesInFlight = MutableStateFlow(0)

    /** Is something about the card being saved right now? Without showing it, a slow network looks like a hang. */
    val isSavingCard: StateFlow<Boolean> = _writesInFlight
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * Runs a change on the open board. If it fails, the error is shown: the server's text or, without one, [failure].
     *
     * Nothing has to be reloaded afterwards: the repositories write to Room and the board observes it.
     */
    private fun write(
        failure: UiMessage,
        block: suspend (account: NextcloudAccount, boardId: Int) -> Result<*>
    ) {
        val boardId = _boardId.value ?: return
        viewModelScope.launch {
            _writesInFlight.update { it + 1 }
            try {
                val account = sessionUseCase.getCurrentSession() ?: return@launch
                block(account, boardId).onFailure { showError(it, failure) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError(e, failure)
            } finally {
                _writesInFlight.update { it - 1 }
            }
        }
    }

    private fun showError(error: Throwable, failure: UiMessage) {
        if (error is CancellationException) return
        logger.w(error) { failure.name }
        _error.value = error.uiText(failure)
    }

    private var currentLoadingBoardId: Int? = null

    /**
     * The board load in progress, to cancel it when switching boards.
     *
     * This VM is a Koin `single` shared between boards: if the previous load stayed alive, its late writes
     * (`_boardLoad`, `_apiLoadComplete`, `_error`) would overwrite the new one's. The `currentLoadingBoardId` guard
     * is not enough, because it only avoids relaunching the SAME board.
     */
    private var loadBoardJob: Job? = null

    // Stacks derived from boardId using flatMapLatest - Room emits automatically on changes (SSOT)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val _stacks: StateFlow<List<Stack>> = _boardId
        .flatMapLatest { boardId ->
            if (boardId == null) {
                flowOf(emptyList())
            } else {
                observeBoardsUseCase.observeStacks(boardId)
                    .onStart { emit(emptyList()) }
                    .map { stacks ->
                        stacks.map { it.copy(cards = it.cards.sortedBy { c -> c.order }) }
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val filters = BoardFilterChoices()
    val boardSearchQuery: StateFlow<String> = filters.searchQuery

    private val showArchivedCards = preferencesUseCase.getShowArchivedCards()
    private val showCardCoverImages = preferencesUseCase.getShowCardCoverImages()
    private val isCompactMode = preferencesUseCase.getCompactMode()

    private val preferencesState: Flow<BoardPreferences> = combine(
        showArchivedCards,
        showCardCoverImages,
        isCompactMode
    ) { archived, covers, compact ->
        BoardPreferences(archived, covers, compact)
    }

    // stacksReady is true when:
    // 1. We have real cached CONTENT (at least one card) — it can be drawn right away.
    // 2. API load has completed (confirming that an empty state is real).
    //
    // `stacks.isNotEmpty()` is not enough. The `stacks` rows arrive from the board sync BEFORE their cards, and a
    // column without cards cannot tell "empty" from "not loaded yet": every column would draw its "No cards yet" over
    // cards that do exist, with no loading indicator anywhere.
    private val loadingState: Flow<LoadingState> = combine(
        _error,
        _apiLoadComplete,
        _stacks
    ) { error, apiComplete, stacks ->
        val hasLocalContent = stacks.any { it.cards.isNotEmpty() }
        val stacksReady = hasLocalContent || apiComplete
        LoadingState(error, stacksReady)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingSyncCount: StateFlow<Int> = combine(
        _boardId,
        _stacks
    ) { boardId, stacks ->
        boardId to stacks.map { it.id }.toSet()
    }.flatMapLatest { (boardId, stackIds) ->
        if (boardId == null) {
            flowOf(0)
        } else {
            syncPendingOperationsUseCase.observePendingSyncCountForBoard(boardId, stackIds)
        }
    }.stateIn(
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

    private val cardImages = CardImagesLoader(
        loadCardImages = loadCardImagesUseCase,
        scope = viewModelScope,
        stacks = _stacks,
        boardId = _boardId,
        enabled = showCardCoverImages
    )

    // Combined UI State
    val uiState: StateFlow<BoardUiState> = combine(
        _boardLoad,
        _stacks,
        filters.current,
        preferencesState,
        loadingState
    ) { boardLoad, stacks, filters, prefs, loadState ->
        // Only stop loading when the stacks are really ready. Otherwise "No cards yet" flashes when the board is
        // local but its stacks have not been emitted yet.
        val effectiveIsLoading = !loadState.stacksReady

        BoardUiState(
            board = boardLoad.board,
            stacks = filters.applyTo(stacks, prefs.showArchived),
            allStacks = stacks,
            isLoading = effectiveIsLoading,
            error = loadState.error,
            showArchivedCards = prefs.showArchived,
            showCardCoverImages = prefs.showCoverImages,
            isCompactMode = prefs.isCompact,
            filterByTags = filters.tags,
            filterByUsers = filters.users,
            filterByStatus = filters.status,
            filterByDueDate = filters.dueDate,
            boardSearchQuery = filters.searchQuery,
            hasActiveFilters = filters.activeCount > 0,
            activeFiltersCount = filters.activeCount,
            initialLoadComplete = boardLoad.initialLoadComplete,
            stacksReady = loadState.stacksReady
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BoardUiState()
    )

    init {
        viewModelScope.launch { cardImages.loadAsTheyAppear() }
        closeBoardWhenTheAccountChanges()
    }

    /**
     * This VM is a Koin `single` and outlives the session. Two accounts can share a board, and the second one would
     * open it with the filters, the permissions and the error of the first.
     */
    private fun closeBoardWhenTheAccountChanges() {
        viewModelScope.launch {
            sessionUseCase.sessionState
                .map { it?.id }
                .distinctUntilChanged()
                .drop(1) // the account there already was when this VM was created
                .collect { closeBoard() }
        }
    }

    private fun closeBoard() {
        loadBoardJob?.cancel()
        titleSaveJob?.cancel()
        currentLoadingBoardId = null
        cardImages.reset()
        _boardId.value = null
        _boardLoad.value = BoardLoad()
        _apiLoadComplete.value = false
        _error.value = null
        clearAllFilters()
    }

    fun loadImagesForStack(stackId: Int) = cardImages.load(stackId)

    fun loadBoard(boardId: Int) {
        // Prevent duplicate loads for the same board
        if (currentLoadingBoardId == boardId) {
            logger.d { "⏭️ Skipping duplicate loadBoard call for board $boardId" }
            return
        }
        currentLoadingBoardId = boardId

        // Reset states when changing to a different board
        val isNewBoard = _boardId.value != boardId
        if (isNewBoard) {
            _apiLoadComplete.value = false
            _boardLoad.value = BoardLoad() // board and "load finished" reset at the same time
            // This VM is a Koin `single` shared across boards (both Android and iOS rely on the shared instance):
            // without this the filters of one board would carry over to the next.
            clearAllFilters()
        }

        cardImages.reset()
        _boardId.value = boardId

        // Cancel the previous load before launching the new one.
        loadBoardJob?.cancel()
        loadBoardJob = viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    logger.d { "🔄 Loading board $boardId" }

                    // The previous board's error must not survive the switch.
                    _error.value = null

                    // FIRST: Load board from local cache immediately to avoid "Board not found" flash
                    val localBoard = observeBoardsUseCase.getBoard(boardId)
                    if (localBoard != null) {
                        _boardLoad.update { it.copy(board = localBoard) }
                        logger.d { "📦 Loaded board from local cache: ${localBoard.title}" }
                    }

                    // SECOND: Fetch from API to get latest data (stacks will update reactively)
                    val loaded = loadBoardUseCase(boardId)
                    // The repositories return the cancellation as one more failure. If another board has been
                    // opened meanwhile, nothing of this one may be shown.
                    ensureActive()
                    loaded.onFailure { error ->
                        // It only fails when there is NOTHING of the board locally: it has to be said, or its
                        // lists would look empty.
                        _error.value =
                            if (_boardLoad.value.board == null) {
                                error.uiText()
                            } else {
                                UiMessage.BOARD_NOT_DOWNLOADED.text()
                            }
                        logger.e(error) { "Error loading board from API" }
                    }
                    _apiLoadComplete.value = true // also after a failure

                    // If "Show archived" is enabled, also fetch archived cards
                    // since /stacks endpoint doesn't return them
                    if (showArchivedCards.value) {
                        loadBoardUseCase.fetchArchivedCards(boardId)
                            .onFailure { error ->
                                logger.e(error) { "Failed to fetch archived cards on board load" }
                            }
                    }

                    // THIRD: Update board with fresh data from API
                    val updatedBoard = observeBoardsUseCase.getBoard(boardId)
                    if (updatedBoard != null) {
                        _boardLoad.update { it.copy(board = updatedBoard) }
                    }
                }
            } finally {
                // Only the CURRENT load may touch the shared state. If another board was
                // requested meanwhile, this coroutine is no longer in charge.
                if (_boardId.value == boardId) {
                    currentLoadingBoardId = null
                    _boardLoad.update { it.copy(initialLoadComplete = true) }
                }
            }
        }
    }

    /**
     * Asks the server again for the open board. `loadBoard` only fires when the pane is mounted, so without this a
     * change made on the web would not show until leaving the board and coming back.
     *
     * A vertical pull-to-refresh does not work here: the board already scrolls horizontally and each column
     * vertically, and the gesture would fight with card drag & drop. It is a menu action instead.
     */
    fun refresh() {
        val boardId = _boardId.value ?: return
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val loaded = loadBoardUseCase(boardId)
                val archived = if (showArchivedCards.value) loadBoardUseCase.fetchArchivedCards(boardId) else null
                // Another board may have been opened meanwhile: none of this is about it.
                if (_boardId.value != boardId) return@launch
                archived?.onFailure { error ->
                    logger.e(error) { "Failed to fetch archived cards on refresh" }
                    _error.value = UiMessage.ARCHIVED_CARDS_NOT_LOADED.text()
                }
                loaded.onFailure { error ->
                    logger.e(error) { "Refresh failed for board $boardId" }
                    _error.value = UiMessage.BOARD_NOT_DOWNLOADED.text()
                }
                val fresh = observeBoardsUseCase.getBoard(boardId) ?: return@launch
                if (_boardId.value == boardId) _boardLoad.update { it.copy(board = fresh) }
            } finally {
                // If the user switched boards meanwhile, the indicator belongs to the other one:
                // switch it off anyway, otherwise the bar would spin forever.
                _isRefreshing.value = false
            }
        }
    }

    fun createStack(title: String) = write(UiMessage.LIST_NOT_CREATED) { account, boardId ->
        manageStacksUseCase.createStack(account = account, boardId = boardId, title = title)
            .onSuccess { loadBoardUseCase(boardId) }
    }

    fun createCard(stackId: Int, title: String, description: String = "") =
        write(UiMessage.CARD_NOT_CREATED) { account, boardId ->
            manageCardsUseCase.createCard(
                account = account,
                boardId = boardId,
                stackId = stackId,
                title = title,
                description = description
            )
        }

    /** [newIndex] is the position among the cards on screen of the target list, without counting the moved one. */
    fun moveCard(card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) {
        val all = _stacks.value.cardsOf(toStackId)
        val position = positionAmongAll(all, visible = uiState.value.stacks.cardsOf(toStackId), card.id, newIndex)
        val current = all.indexOfFirst { it.id == card.id }
        if (position == current) return

        write(UiMessage.CARD_NOT_MOVED) { account, boardId ->
            manageCardsUseCase.moveCard(
                account = account,
                boardId = boardId,
                stackId = fromStackId,
                cardId = card.id,
                newStackId = toStackId,
                position = position
            )
        }
    }

    /**
     * Leaves the cards of a list in the order of [orderedCardIds], which are the ones on screen: the ones a filter
     * hides keep their place.
     *
     * One after another and not at once: each call renumbers the whole list, so it has to see the result of the
     * previous one. If one fails it stops, because the rest of the positions would no longer be right.
     */
    fun reorderCardsInStack(stackId: Int, orderedCardIds: List<Int>) {
        val current = _stacks.value.cardsOf(stackId).map { it.id }.toMutableList()
        val target = orderKeepingHidden(current, orderedCardIds)

        write(UiMessage.CARDS_NOT_REORDERED) { account, boardId ->
            var result: Result<*> = Result.success(Unit)
            for ((position, cardId) in target.withIndex()) {
                if (current[position] == cardId) continue
                result = manageCardsUseCase.moveCard(
                    account = account,
                    boardId = boardId,
                    stackId = stackId,
                    cardId = cardId,
                    newStackId = stackId,
                    position = position
                )
                if (result.isFailure) break
                current.remove(cardId)
                current.add(position, cardId)
            }
            result
        }
    }

    fun deleteCard(cardId: Int, stackId: Int) = write(UiMessage.CARD_NOT_DELETED) { account, boardId ->
        manageCardsUseCase.deleteCard(account, boardId, stackId, cardId)
    }

    fun toggleShowArchivedCards() {
        viewModelScope.launch {
            val show = !showArchivedCards.value
            preferencesUseCase.setShowArchivedCards(show)
            if (show) fetchArchivedCards()
        }
    }

    /**
     * The server sends the archived cards apart from the rest, so they are only asked for when they are going to be
     * seen.
     */
    private suspend fun fetchArchivedCards() {
        val boardId = _boardId.value ?: return
        loadBoardUseCase.fetchArchivedCards(boardId).onFailure { error ->
            logger.e(error) { "Failed to fetch archived cards" }
            if (_boardId.value == boardId) _error.value = UiMessage.ARCHIVED_CARDS_NOT_LOADED.text()
        }
    }

    fun toggleCompactMode() {
        viewModelScope.launch {
            preferencesUseCase.setCompactMode(!isCompactMode.value)
        }
    }

    fun toggleShowCardCoverImages() {
        viewModelScope.launch {
            preferencesUseCase.setShowCardCoverImages(!showCardCoverImages.value)
        }
    }

    fun toggleTagFilter(label: Label) = filters.toggleTag(label)

    fun toggleUserFilter(user: Owner) = filters.toggleUser(user)

    fun setStatusFilter(status: CardFilterStatus) {
        filters.setStatus(status)
        if (status == CardFilterStatus.ARCHIVED) viewModelScope.launch { fetchArchivedCards() }
    }

    fun setDueDateFilter(filter: DueDateFilter) = filters.setDueDate(filter)

    fun updateBoardSearchQuery(query: String) = filters.search(query)

    fun clearBoardSearch() = filters.search("")

    fun clearAllFilters() = filters.clear()

    private var titleSaveJob: Job? = null

    /** Saved after a pause in the typing: the field calls this on every key. */
    fun updateCardTitle(card: Card, newTitle: String) {
        titleSaveJob?.cancel()
        val title = cleanCardTitle(newTitle)
        // An empty title is on its way to being another one: the server does not accept it.
        if (title.isBlank() || title == card.title) return
        titleSaveJob = viewModelScope.launch {
            delay(TITLE_SAVE_DELAY_MS)
            updateCard(card.id, card.stackId, UiMessage.CARD_TITLE_NOT_SAVED, title = Patch.Set(title))
        }
    }

    /** [colorHex] is a hex without '#', or null to remove the card's color. */
    fun setCardColor(card: Card, colorHex: String?) =
        updateCard(card.id, card.stackId, UiMessage.CARD_COLOR_NOT_CHANGED, color = Patch.Set(colorHex))

    fun updateCardDueDate(cardId: Int, stackId: Int, dueDate: String?) =
        updateCard(cardId, stackId, UiMessage.CARD_DUE_DATE_NOT_CHANGED, dueDate = Patch.Set(dueDate))

    fun updateCardStartDate(cardId: Int, stackId: Int, startDate: String?) =
        updateCard(cardId, stackId, UiMessage.CARD_START_DATE_NOT_CHANGED, startDate = Patch.Set(startDate))

    fun updateCardDescription(cardId: Int, stackId: Int, newDescription: String) =
        updateCard(cardId, stackId, UiMessage.CARD_DESCRIPTION_NOT_SAVED, description = Patch.Set(newDescription))

    /** A `Patch.Set(null)` clears the field; the ones left out stay as they are. */
    private fun updateCard(
        cardId: Int,
        stackId: Int,
        failure: UiMessage,
        title: Patch<String> = Patch.Unchanged,
        description: Patch<String?> = Patch.Unchanged,
        dueDate: Patch<String?> = Patch.Unchanged,
        startDate: Patch<String?> = Patch.Unchanged,
        color: Patch<String?> = Patch.Unchanged
    ) = write(failure) { account, boardId ->
        manageCardsUseCase.updateCard(
            account = account,
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            title = title,
            description = description,
            dueDate = dueDate,
            startDate = startDate,
            color = color
        )
    }

    fun toggleCardDone(cardId: Int, stackId: Int, currentlyDone: Boolean) =
        write(UiMessage.CARD_NOT_UPDATED) { account, boardId ->
            manageCardsUseCase.toggleCardDone(account, boardId, stackId, cardId, isDone = currentlyDone)
        }

    fun archiveCard(cardId: Int, stackId: Int) = write(UiMessage.CARD_NOT_ARCHIVED) { account, boardId ->
        manageCardsUseCase.archiveCard(account, boardId, stackId, cardId)
    }

    fun unarchiveCard(cardId: Int, stackId: Int) = write(UiMessage.CARD_NOT_UNARCHIVED) { account, boardId ->
        manageCardsUseCase.unarchiveCard(account, boardId, stackId, cardId)
    }

    fun assignCurrentUserToCard(cardId: Int, stackId: Int) = write(UiMessage.CARD_NOT_ASSIGNED) { account, boardId ->
        manageCardsUseCase.assignUser(account, boardId, stackId, cardId, account.username)
    }

    fun unassignCurrentUserFromCard(cardId: Int, stackId: Int) =
        write(UiMessage.CARD_NOT_UNASSIGNED) { account, boardId ->
            manageCardsUseCase.unassignUser(account, boardId, stackId, cardId, account.username)
        }

    fun assignUserToCard(cardId: Int, stackId: Int, user: Owner) =
        write(UiMessage.CARD_NOT_ASSIGNED) { account, boardId ->
            manageCardsUseCase.assignUser(account, boardId, stackId, cardId, user.uid)
        }

    fun unassignUserFromCard(cardId: Int, stackId: Int, userId: String) =
        write(UiMessage.CARD_NOT_UNASSIGNED) { account, boardId ->
            manageCardsUseCase.unassignUser(account, boardId, stackId, cardId, userId)
        }

    fun getAvailableBoardUsers(): List<Owner> {
        val board = _boardLoad.value.board ?: return emptyList()
        val users = mutableListOf<Owner>()

        // Add owner
        users.add(board.owner)

        // Add all users with access from board.users
        board.users.forEach { user ->
            if (users.none { it.uid == user.uid }) {
                users.add(user)
            }
        }

        return users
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

    fun renameStack(stackId: Int, newTitle: String) {
        write(UiMessage.LIST_NOT_RENAMED) { account, boardId ->
            manageStacksUseCase.renameStack(account, boardId, stackId, newTitle)
                .onSuccess { loadBoardUseCase(boardId) }
        }
    }

    fun archiveAllCardsInStack(stackId: Int) = write(UiMessage.CARDS_NOT_ARCHIVED) { account, boardId ->
        val results = _stacks.value.cardsOf(stackId).filterNot { it.archived }
            .map { card -> manageCardsUseCase.archiveCard(account, boardId, stackId, card.id) }
        loadBoardUseCase(boardId)
        summary(results, UiMessage.SOME_CARDS_NOT_ARCHIVED)
    }

    /** One failure for a batch: how many failed and why the last one did. */
    private fun summary(results: List<Result<*>>, what: UiMessage): Result<*> {
        val failed = results.filter { it.isFailure }
        if (failed.isEmpty()) return Result.success(Unit)
        val count = what.count(failed.size)
        val reason = failed.last().exceptionOrNull()?.uiText()
        val text = if (reason == null) count else UiMessage.WITH_REASON.text(count, reason)
        return Result.failure<Unit>(NotPossibleException(text))
    }

    fun reorderStacks(reorderedStacks: List<Stack>) {
        val boardId = _boardId.value ?: return
        val currentStacks = _stacks.value

        // With the search active, the board shows a SUBSET of the columns. Numbering that subset
        // 0..n-1 leaves the hidden ones with their old numbers and the order that ends up on the
        // server is neither the previous one nor the one the user just set. Reordering requires
        // seeing the whole board.
        if (reorderedStacks.size != currentStacks.size) {
            _error.value = UiMessage.LISTS_REORDER_NEEDS_NO_SEARCH.text()
            return
        }

        write(UiMessage.LISTS_NOT_REORDERED) { account, _ ->
            // The ones of the board and not the ones that come: whoever draws them may have numbered them already.
            val current = currentStacks.associateBy { it.id }
            val results =
                manageStacksUseCase.reorderStacks(account, boardId, reorderedStacks.mapNotNull { current[it.id] })
            loadBoardUseCase(boardId)
            summary(results, UiMessage.SOME_LISTS_NOT_REORDERED)
        }
    }

    fun deleteStack(stackId: Int) = write(UiMessage.LIST_NOT_DELETED) { account, boardId ->
        manageStacksUseCase.deleteStack(account = account, boardId = boardId, stackId = stackId)
            .onSuccess { loadBoardUseCase(boardId) }
    }

    fun getAvailableBoards(): Flow<List<Board>> {
        return observeBoardsUseCase.observeAvailableBoards()
    }

    /**
     * Lists of a board, for the move/copy picker. A failure is shown: silently returning an empty list would make the
     * picker look like a board without columns.
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> {
        return observeBoardsUseCase.getStacksForBoard(boardId)
            .onFailure { e ->
                // Another board was chosen before the lists arrived.
                if (e is CancellationException) return@onFailure
                // Never the bare reason: `BOARD_NOT_DOWNLOADED` alone says that the board on screen is missing.
                _error.value = UiMessage.LISTS_OF_BOARD_NOT_LOADED.because(e)
            }
            .getOrDefault(emptyList())
    }

    fun moveCardToBoard(card: Card, sourceStackId: Int, targetBoardId: Int, targetStackId: Int) =
        write(UiMessage.CARD_NOT_MOVED) { account, _ ->
            manageCardsUseCase.moveCardToBoard(
                account = account,
                card = card,
                sourceStackId = sourceStackId,
                targetBoardId = targetBoardId,
                targetStackId = targetStackId
            )
        }

    fun copyCardToBoard(card: Card, targetBoardId: Int, targetStackId: Int) =
        write(UiMessage.CARD_NOT_COPIED) { account, _ ->
            manageCardsUseCase.copyCardToBoard(
                account = account,
                card = card,
                targetBoardId = targetBoardId,
                targetStackId = targetStackId
            )
        }

    /** Throws away a pending change without uploading it. `BoardsListViewModel` has its twin. */
    fun discardPendingOperation(operation: PendingSyncOperation) {
        viewModelScope.launch {
            syncPendingOperationsUseCase.discardPendingOperation(operation)
                .onSuccess {
                    logger.d { "Discarded pending operation: ${operation.type} for ${operation.entityId}" }
                    _boardId.value?.let { loadBoard(it) }
                }
                .onFailure { error ->
                    _error.value = UiMessage.CHANGE_NOT_DISCARDED.because(error)
                }
        }
    }

    fun syncAll() {
        write(UiMessage.NOT_SYNCED) { account, boardId ->
            _isRefreshing.value = true
            try {
                syncPendingOperationsUseCase.syncPendingOperations(account).onSuccess {
                    loadBoardUseCase(boardId)
                    // The drain carries on when an operation fails, so its result is a success even if none went up.
                    // What is still in the queue is the only thing that tells.
                    val leftover = syncPendingOperationsUseCase.getPendingSyncCount()
                    if (leftover > 0) {
                        _error.value = UiMessage.CHANGES_STILL_QUEUED.count(leftover)
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /** A card created offline changes its id when it is uploaded: the temporary one keeps finding it. */
    fun getCardById(cardId: Int): Card? {
        val cards = _stacks.value.flatMap { it.cards }
        return cards.find { it.id == cardId }
            ?: manageCardsUseCase.uploadedCardId(cardId)?.let { newId -> cards.find { it.id == newId } }
    }

    fun assignLabelToCard(stackId: Int, cardId: Int, labelId: Int) =
        write(UiMessage.CARD_LABEL_NOT_ADDED) { account, boardId ->
            manageCardsUseCase.assignLabel(account, boardId, stackId, cardId, labelId)
        }

    fun removeLabelFromCard(stackId: Int, cardId: Int, labelId: Int) =
        write(UiMessage.CARD_LABEL_NOT_REMOVED) { account, boardId ->
            manageCardsUseCase.removeLabel(account, boardId, stackId, cardId, labelId)
        }

    // What the card screen asks for and waits for, instead of observing it.

    private val cardRequests = CardRequests(
        sessionUseCase, manageBoardUseCase, manageCommentsUseCase, manageAttachmentsUseCase, viewModelScope, _boardId
    )

    suspend fun getCardActivity(cardId: Int): Result<List<Activity>> = cardRequests.activity(cardId)

    suspend fun getComments(cardId: Int): Result<List<Comment>> = cardRequests.comments(cardId)

    suspend fun createComment(cardId: Int, message: String, parentId: Int? = null): Result<Comment> =
        cardRequests.createComment(cardId, message, parentId)

    suspend fun deleteComment(cardId: Int, commentId: Int): Result<Unit> = cardRequests.deleteComment(cardId, commentId)

    suspend fun getAttachments(cardId: Int, stackId: Int): Result<List<Attachment>> =
        cardRequests.attachments(cardId, stackId)

    /** Uploads a file as a card attachment. */
    suspend fun uploadAttachment(
        cardId: Int,
        stackId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> = cardRequests.uploadAttachment(cardId, stackId, fileName, fileData)

    suspend fun deleteAttachment(
        cardId: Int,
        stackId: Int,
        attachmentId: Int,
        type: String = "deck_file"
    ): Result<Unit> = cardRequests.deleteAttachment(cardId, stackId, attachmentId, type)

    companion object {
        private const val TITLE_SAVE_DELAY_MS = 400L
    }
}

private data class BoardPreferences(
    val showArchived: Boolean,
    val showCoverImages: Boolean,
    val isCompact: Boolean
)

private data class LoadingState(
    val error: UiText?,
    // No `initialLoadComplete` here: it travels with the board in `BoardLoad` (see `_boardLoad`).
    val stacksReady: Boolean
)
