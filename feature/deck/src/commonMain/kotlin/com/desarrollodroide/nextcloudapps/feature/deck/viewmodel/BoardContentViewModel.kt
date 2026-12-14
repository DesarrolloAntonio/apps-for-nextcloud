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
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.feature.deck.utils.cleanCardTitle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.common.utils.countOf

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
     * The board and whether its load has finished, in ONE flow: what is read together is written
     * together.
     *
     * They used to be two `MutableStateFlow`s that reached [uiState] by different paths: the board
     * directly and `initialLoadComplete` through `loadingState`, one more `combine`, and every
     * `combine` yields with `yield()`, which on `Main.immediate` goes to the Handler queue. When
     * switching boards `loadBoard` reset both, but the board's null arrived first: for one frame
     * the tablet saw `board = null` with the PREVIOUS board's `initialLoadComplete = true` and
     * drew "Board not found".
     */
    private data class BoardLoad(val board: Board? = null, val initialLoadComplete: Boolean = false)
    private val _boardLoad = MutableStateFlow(BoardLoad())
    private val _isLoading = MutableStateFlow(true) // Start as loading to avoid showing "Board not found" initially
    private val _error = MutableStateFlow<String?>(null)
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

    /**
     * How many card writes are in flight. It is a COUNTER and not a boolean because they can
     * overlap (mark done and change the color almost at once) and with a boolean the first one to
     * finish would switch the indicator off while the other is still on its way.
     */
    private val _cardWritesInFlight = MutableStateFlow(0)

    /**
     * Is something about the card being saved right now?
     *
     * Every write goes to the server and takes as long as the network takes; the screen used to
     * say nothing meanwhile, so setting a label or a date looked like it had hung.
     */
    val isSavingCard: StateFlow<Boolean> = _cardWritesInFlight
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Launches a card write, counting it as in flight. */
    private fun launchCardWrite(block: suspend () -> Unit): Job = viewModelScope.launch {
        _cardWritesInFlight.update { it + 1 }
        try {
            block()
        } finally {
            _cardWritesInFlight.update { it - 1 }
        }
    }

    private val loadingStacks = mutableSetOf<String>()
    private var currentLoadingBoardId: Int? = null
    private var autoLoadImagesJob: Job? = null

    /**
     * The board load in progress.
     *
     * This VM is a Koin `single` shared between boards, and `loadBoard` did not keep its Job: when
     * switching boards quickly, the previous load stayed alive and its late writes (`_boardLoad`,
     * `_apiLoadComplete`, `_error`) overwrote the new one's. The `currentLoadingBoardId` guard was
     * not enough, because it only avoids relaunching the SAME board.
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

    /**
     * Search inside the board: filters columns and cards by text.
     *
     * It is combined with the existing filters (labels, users, status, date) instead of replacing
     * them: searching "invoice" within "only mine" is exactly what one expects.
     */
    private val _boardSearchQuery = MutableStateFlow("")
    val boardSearchQuery: StateFlow<String> = _boardSearchQuery.asStateFlow()

    private val _filterByTags = MutableStateFlow<Set<Label>>(emptySet())
    private val _filterByUsers = MutableStateFlow<Set<Owner>>(emptySet())
    private val _filterByStatus = MutableStateFlow(CardFilterStatus.ALL)
    private val _filterByDueDate = MutableStateFlow(DueDateFilter.ALL)

    private val showArchivedCards = preferencesUseCase.getShowArchivedCards()
    private val showCardCoverImages = preferencesUseCase.getShowCardCoverImages()
    private val isCompactMode = preferencesUseCase.getCompactMode()

    // --- Intermediate Flows for Clean Architecture ---

    private val filterState: Flow<BoardFilters> = combine(
        _filterByTags,
        _filterByUsers,
        _filterByStatus,
        _filterByDueDate,
        _boardSearchQuery
    ) { tags, users, status, dueDate, searchQuery ->
        BoardFilters(tags, users, status, dueDate, searchQuery)
    }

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
    // `stacks.isNotEmpty()` is not enough. The `stacks` rows arrive from the board sync BEFORE
    // their cards, so when switching boards Room emitted empty columns, this treated them as
    // "ready" and every column drew its "No cards yet": cards that do exist, announced as
    // nonexistent. And since `stacksReady` was already true, no loading indicator was shown
    // anywhere either.
    // A column without cards cannot tell "empty" from "not loaded yet": only the API knows.
    private val loadingState: Flow<LoadingState> = combine(
        _isLoading,
        _error,
        _apiLoadComplete,
        _stacks
    ) { loading, error, apiComplete, stacks ->
        val hasLocalContent = stacks.any { it.cards.isNotEmpty() }
        val stacksReady = hasLocalContent || apiComplete
        LoadingState(loading, error, stacksReady, apiComplete)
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

    val pendingSyncItems: StateFlow<List<com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation>> =
        syncPendingOperationsUseCase.observePendingSyncItems()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    // Combined UI State
    val uiState: StateFlow<BoardUiState> = combine(
        _boardLoad,
        _stacks,
        filterState,
        preferencesState,
        loadingState
    ) { boardLoad, stacks, filters, prefs, loadState ->
        val searchQuery = filters.searchQuery

        // FIX: Only stop loading when we are truly ready (have cards OR API finished)
        // This prevents the "No cards yet" flash when local board exists but stacks haven't emitted yet.
        val effectiveIsLoading = !loadState.stacksReady

        val filteredStacks = stacks.map { stack ->
            stack.copy(
                cards = filterCards(
                    cards = stack.cards,
                    showArchived = prefs.showArchived,
                    filterByTags = filters.tags,
                    filterByUsers = filters.users,
                    filterByStatus = filters.status,
                    filterByDueDate = filters.dueDate
                )
            )
        }.let { searched -> applyBoardSearch(searched, searchQuery) }

        BoardUiState(
            board = boardLoad.board,
            stacks = filteredStacks,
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
            boardSearchQuery = searchQuery,
            hasActiveFilters = hasActiveFilters(
                filters.tags,
                filters.users,
                filters.status,
                filters.dueDate
            ),
            activeFiltersCount = countActiveFilters(
                filters.tags,
                filters.users,
                filters.status,
                filters.dueDate
            ),
            initialLoadComplete = boardLoad.initialLoadComplete,
            stacksReady = loadState.stacksReady
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BoardUiState()
    )

    init {
        // Automatically load images when stacks are populated with cards that need attachments
        observeStacksForAutoImageLoading()
    }

    /**
     * Observes stack changes and automatically triggers image loading for stacks that have
     * cards with attachmentCount > 0 but no attachments loaded yet.
     * This ensures images are loaded even if SwiftUI's onAppear fires before stacks are ready.
     */
    private fun observeStacksForAutoImageLoading() {
        autoLoadImagesJob?.cancel()
        autoLoadImagesJob = viewModelScope.launch {
            _stacks
                .map { stacks ->
                    // Get IDs of stacks that need image loading
                    stacks.filter { stack ->
                        stack.cards.any { card ->
                            (card.attachmentCount ?: 0) > 0 && card.attachments.isNullOrEmpty()
                        }
                    }.map { it.id }.toSet()
                }
                .distinctUntilChanged()
                .collect { stackIdsNeedingImages ->
                    if (stackIdsNeedingImages.isNotEmpty() && showCardCoverImages.value) {
                        logger.d { "🖼️ Auto-loading images for stacks: $stackIdsNeedingImages" }
                        val currentStacks = _stacks.value
                        stackIdsNeedingImages.forEach { stackId ->
                            loadImagesForStackInternal(stackId, currentStacks)
                        }
                    }
                }
        }
    }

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
            // C8 fix: this VM is a Koin `single` shared across boards (both
            // Android and iOS rely on the shared instance), so filter state
            // would bleed from one board into the next. Reset it on every
            // board switch.
            clearAllFilters()
        }

        loadingStacks.clear()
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
                        _isLoading.value = false // We have local data, hide loading
                        logger.d { "📦 Loaded board from local cache: ${localBoard.title}" }
                    }

                    // SECOND: Fetch from API to get latest data (stacks will update reactively)
                    loadBoardUseCase(boardId)
                        .onSuccess {
                            _apiLoadComplete.value = true
                        }
                        .onFailure { error ->
                            // `LoadBoardUseCase` only fails when there is NOTHING of the board
                            // locally. If the error were swallowed whenever the board is in the
                            // list (it always is: that is how it could be opened), its lists
                            // would show empty as if it had no cards.
                            _error.value = if (_boardLoad.value.board == null) error.message else BOARD_NOT_DOWNLOADED
                            logger.e(error) { "Error loading board from API" }
                            _apiLoadComplete.value = true // Mark as complete even on failure
                        }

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
                    _isLoading.value = false
                    _boardLoad.update { it.copy(initialLoadComplete = true) }
                }
            }
        }
    }

    /**
     * Asks the server again for the open board.
     *
     * There was NO way to refresh from inside a board: pull-to-refresh only exists in the board
     * list. Moving cards from the web and not seeing it on the phone until leaving and re-entering
     * was exactly that: `loadBoard` only fires when the pane is mounted, so leaving and entering
     * was the only "refresh" available.
     *
     * A vertical pull-to-refresh does not work here: the kanban already scrolls horizontally and
     * each column vertically, and the gesture would fight with card drag & drop. It is a menu
     * action instead.
     */
    fun refresh() {
        val boardId = _boardId.value ?: return
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                loadBoardUseCase(boardId, forceRefresh = true)
                    .onFailure { error ->
                        logger.e(error) { "Refresh failed for board $boardId" }
                        // Same criterion as in loadBoard: the use case only fails with nothing local.
                        _error.value = null
                        _error.value = BOARD_NOT_DOWNLOADED
                    }
                if (showArchivedCards.value) {
                    loadBoardUseCase.fetchArchivedCards(boardId)
                        .onFailure { error ->
                            logger.e(error) { "Failed to fetch archived cards on refresh" }
                            _error.value = ARCHIVED_NOT_LOADED // the user asked for this refresh
                        }
                }
                observeBoardsUseCase.getBoard(boardId)?.let { fresh -> _boardLoad.update { it.copy(board = fresh) } }
            } finally {
                // If the user switched boards meanwhile, the indicator belongs to the other one:
                // switch it off anyway, otherwise the bar would spin forever.
                _isRefreshing.value = false
            }
        }
    }

    fun loadImagesForStack(stackId: Int) {
        loadImagesForStackInternal(stackId, _stacks.value)
    }

    private fun loadImagesForStackInternal(stackId: Int, stacks: List<Stack>) {
        if (!showCardCoverImages.value) return

        val boardId = _boardId.value ?: return
        val stack = stacks.find { it.id == stackId } ?: return

        // Check if all cards already have their attachments loaded
        val needsLoading = stack.cards.any { card ->
            (card.attachmentCount ?: 0) > 0 && card.attachments.isNullOrEmpty()
        }
        if (!needsLoading) return

        // Use boardId+stackId as key to handle board changes properly
        val loadKey = "$boardId-$stackId"
        if (loadKey in loadingStacks) return
        loadingStacks.add(loadKey)

        viewModelScope.launch {
            // LoadCardImagesUseCase fetches attachments and saves them to DB
            // observeStacks() will automatically emit updated stacks with attachments
            loadCardImagesUseCase(boardId, stackId, stack.cards)
                .onFailure { error ->
                    logger.w { "Failed to load images for stack $stackId: ${error.message}" }
                }
            loadingStacks.remove(loadKey)
        }
    }


    private fun filterCards(
        cards: List<Card>,
        showArchived: Boolean,
        filterByTags: Set<Label>,
        filterByUsers: Set<Owner>,
        filterByStatus: CardFilterStatus,
        filterByDueDate: DueDateFilter
    ): List<Card> {
        return cards.filter { card ->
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

            if (filterByTags.isNotEmpty()) {
                val cardLabelIds = card.labels?.map { it.id }?.toSet() ?: emptySet()
                val filterLabelIds = filterByTags.map { it.id }.toSet()
                if (!cardLabelIds.any { it in filterLabelIds }) {
                    return@filter false
                }
            }

            if (filterByUsers.isNotEmpty()) {
                val cardUserUids =
                    card.assignedUsers?.map { it.participant.uid }?.toSet() ?: emptySet()
                val filterUserUids = filterByUsers.map { it.uid }.toSet()
                if (!cardUserUids.any { it in filterUserUids }) {
                    return@filter false
                }
            }

            when (filterByDueDate) {
                DueDateFilter.NO_DUE_DATE -> {
                    if (!card.duedate.isNullOrEmpty()) {
                        return@filter false
                    }
                }
                DueDateFilter.OVERDUE -> {
                    if (!DateUtils.isOverdue(card.duedate)) return@filter false
                }
                DueDateFilter.TODAY -> {
                    if (!DateUtils.isToday(card.duedate)) return@filter false
                }
                DueDateFilter.WEEK -> {
                    if (!DateUtils.isDueWithinDays(card.duedate, 7)) return@filter false
                }
                DueDateFilter.MONTH -> {
                    if (!DateUtils.isDueWithinDays(card.duedate, 30)) return@filter false
                }
                DueDateFilter.ALL, DueDateFilter.NO_FILTER -> {
                }
            }

            true
        }
    }

    fun createStack(title: String) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.createStack(
                        account = account,
                        boardId = boardId,
                        title = title
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId, forceRefresh = true)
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
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.createCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        title = title,
                        description = description
                    )
                        .onFailure { error ->
                            _error.value = error.message ?: "Error creating card"
                        }
                    // No need to call loadBoardUseCase - optimistic card is already in Room
                    // and observeStacks() will emit the update automatically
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
                val account = sessionUseCase.getCurrentSession()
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
                            logger.w { "Move card failed but saved locally: ${error.message}" }
                        }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error moving card: ${e.message}" }
            }
        }
    }

    /**
     * Reorders a whole list in ONE sequential pass.
     *
     * The iOS reorder sheet fired one `moveCard` per card whose index changed, and each opens its
     * own coroutine. The repository renumbers the WHOLE stack on every call
     * (`CardRepositoryImpl.reorderCard`) reading a state that the others are mutating at the same
     * time, and it also emits one PUT per card with no guaranteed order: with `[A,B,C,D,E]`,
     * moving A to the end meant 5 parallel writes and a different result on every attempt.
     *
     * Here they are applied one by one, **waiting** for the previous one. Each step sees the state
     * already updated by the previous one, so walking the target indices in ascending order
     * converges to the requested order instead of a race. A failure in the middle stops: carrying
     * on placing cards on a stack that is no longer what we thought is worse than stopping.
     */
    fun reorderCardsInStack(stackId: Int, orderedCardIds: List<Int>) {
        val boardId = _boardId.value ?: return
        if (orderedCardIds.isEmpty()) return

        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            orderedCardIds.forEachIndexed { targetIndex, cardId ->
                val result = manageCardsUseCase.moveCard(
                    account = account,
                    boardId = boardId,
                    stackId = stackId,
                    cardId = cardId,
                    newStackId = stackId,
                    position = targetIndex
                )
                if (result.isFailure) {
                    logger.w {
                        "Reorder interrupted at position $targetIndex (card $cardId): " +
                            "${result.exceptionOrNull()?.message}"
                    }
                    return@launch
                }
            }
            _error.value = null
        }
    }

    fun deleteCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.deleteCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId
                    )
                        .onFailure { error ->
                            _error.value = error.message ?: "Error deleting card"
                        }
                    // deleteCard already updates Room (delete or mark PENDING_DELETE)
                    // observeStacks() will emit the update automatically
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun toggleShowArchivedCards() {
        viewModelScope.launch {
            val newValue = !showArchivedCards.value
            preferencesUseCase.setShowArchivedCards(newValue)

            // When enabling "Show archived", fetch archived cards from the server
            // since the regular /stacks endpoint does not return them
            if (newValue) {
                val boardId = _boardId.value ?: return@launch
                loadBoardUseCase.fetchArchivedCards(boardId)
                    .onFailure { error ->
                        logger.e(error) { "Failed to fetch archived cards" }
                        // Without this the switch turned on and no archived card showed up, with
                        // no explanation. Archived cards only come from the server.
                        _error.value = ARCHIVED_NOT_LOADED
                    }
            }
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

    fun updateBoardSearchQuery(query: String) {
        _boardSearchQuery.value = query
    }

    fun clearBoardSearch() {
        _boardSearchQuery.value = ""
    }

    fun clearAllFilters() {
        _boardSearchQuery.value = ""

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

    fun getActiveFiltersCount(): Int {
        return countActiveFilters(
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

    private fun countActiveFilters(
        tags: Set<Label>,
        users: Set<Owner>,
        status: CardFilterStatus,
        dueDate: DueDateFilter
    ): Int {
        var count = 0
        count += tags.size
        count += users.size
        if (status != CardFilterStatus.ALL) count++
        if (dueDate != DueDateFilter.ALL) count++
        return count
    }

    private var titleSaveJob: Job? = null

    fun updateCardTitle(card: Card, newTitle: String) {
        val boardId = _boardId.value ?: return
        // A title is a single line. The parameter keeps its name: Swift calls it by label.
        @Suppress("NAME_SHADOWING") val newTitle = cleanCardTitle(newTitle)

        // Skip empty titles — server rejects blanks and the editable TopAppBar in the
        // detail screen fires onValueChange while the user is clearing the field.
        if (newTitle.isBlank()) return
        // No-op if nothing actually changed (BasicTextField may re-emit the current value
        // on recomposition).
        if (card.title == newTitle) return

        // M3: the editable title fires onValueChange per keystroke, which issued
        // one PUT + DB write per key — and N in-flight PUTs could land out of
        // order, persisting a stale title. Debounce so only the final value
        // (after a typing pause) is saved.
        titleSaveJob?.cancel()
        titleSaveJob = launchCardWrite {
            delay(400)
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // Patch only the title — the repository preserves description / due date /
                    // done / colour / order from the cached card (CARD-PUT-001).
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = card.stackId,
                        cardId = card.id,
                        title = Patch.Set(newTitle)
                    )
                        .onSuccess {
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

    /** [colorHex] is a hex without '#', or null to remove the card's colour. */
    fun setCardColor(card: Card, colorHex: String?) {
        val boardId = _boardId.value ?: return
        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // Patch.Set(colorHex): a null here means "clear the colour", which the
                    // repository must not confuse with "leave it alone".
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = card.stackId,
                        cardId = card.id,
                        color = Patch.Set(colorHex)
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error updating card color"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun toggleCardDone(cardId: Int, stackId: Int, currentlyDone: Boolean) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.toggleCardDone(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            isDone = currentlyDone
                        )
                            .onSuccess {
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

    fun archiveCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.archiveCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId
                        )
                            .onSuccess {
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

    fun unarchiveCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.unarchiveCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error unarchiving card"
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

    fun assignCurrentUserToCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.assignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = account.username
                    )
                        .onSuccess {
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

    fun unassignCurrentUserFromCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.unassignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = account.username
                    )
                        .onSuccess {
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

    fun assignUserToCard(cardId: Int, stackId: Int, user: Owner) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.assignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = user.uid
                    )
                        .onSuccess {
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

    fun unassignUserFromCard(cardId: Int, stackId: Int, userId: String) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.unassignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = userId
                    )
                        .onSuccess {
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

    /**
     * A readable message for label failures.
     *
     * Labels are queued when offline, so getting here is not "you're offline": it means the
     * server said no (shared board without permission). The raw exception text is sometimes
     * null, i.e. **nothing** would be shown.
     */
    private fun labelErrorMessage(error: Throwable, what: String): String {
        val detail = error.message?.takeIf { it.isNotBlank() }
        return if (detail == null) {
            "$what — the server turned it down."
        } else {
            "$what: $detail"
        }
    }

    fun clearError() {
        _error.value = null
    }

    /** For failures the screen detects on its own (loading comments, activity...). */
    fun reportError(message: String) {
        _error.value = message
    }

    fun syncCurrentBoard() {
        val boardId = _boardId.value ?: return
        viewModelScope.launch {
            loadBoardUseCase(boardId, forceRefresh = true)
        }
    }

    fun renameStack(stackId: Int, newTitle: String) {
        val boardId = _boardId.value ?: return
        // The Deck API requires both title and order on PUT requests
        val currentOrder = _stacks.value.find { it.id == stackId }?.order

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.updateStack(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        title = newTitle,
                        order = currentOrder
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId, forceRefresh = true)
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
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val stack = _stacks.value.find { it.id == stackId }
                    if (stack != null) {
                        // The result of each archive must not be dropped. If the server rejects
                        // half of them (permissions on a shared board, a card that no longer
                        // exists) the board reloads and the leftover cards look like an app
                        // quirk. So failures are counted and reported.
                        var failed = 0
                        var lastError: String? = null
                        stack.cards.forEach { card ->
                            if (!card.archived) {
                                manageCardsUseCase.archiveCard(
                                    account = account,
                                    boardId = boardId,
                                    stackId = stackId,
                                    cardId = card.id
                                ).onFailure { e ->
                                    failed++
                                    lastError = e.message
                                }
                            }
                        }
                        loadBoardUseCase(boardId, forceRefresh = true)
                        if (failed > 0) {
                            _error.value = "$failed card(s) couldn't be archived" +
                                (lastError?.let { ": $it" } ?: "")
                        }
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun reorderStacks(reorderedStacks: List<Stack>) {
        val boardId = _boardId.value ?: return
        val currentStacks = _stacks.value

        // With the search active, the board shows a SUBSET of the columns. Numbering that subset
        // 0..n-1 leaves the hidden ones with their old numbers and the order that ends up on the
        // server is neither the previous one nor the one the user just set. Reordering requires
        // seeing the whole board.
        if (reorderedStacks.size != currentStacks.size) {
            _error.value = "Clear the search to reorder lists"
            return
        }

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // The whole order goes to local storage at once BEFORE uploading anything.
                    // Otherwise each PUT saved its response separately and the screen went
                    // through intermediate orders: the column briefly returned to its old place
                    // and then jumped (tablet).
                    manageStacksUseCase.applyLocalOrder(boardId, reorderedStacks.map { it.id })

                    // Upload every column whose `order` is not already its position, not only the
                    // ones that moved: real boards have ties and gaps (0, 0, 999), and a column
                    // that stayed put with its old number could tie with the one arriving.
                    val currentOrderById = currentStacks.associate { it.id to it.order }

                    // Same as above. If a column fails to upload when reordering, the board ends
                    // up in an order that is NOT the one the user just set, and without a message
                    // it looks like the app made up the order by itself.
                    var failed = 0
                    var lastError: String? = null
                    reorderedStacks.forEachIndexed { newOrder, stack ->
                        if (currentOrderById[stack.id] != newOrder) {
                            manageStacksUseCase.updateStack(
                                account = account,
                                boardId = boardId,
                                stackId = stack.id,
                                title = stack.title,
                                order = newOrder
                            ).onFailure { e ->
                                failed++
                                lastError = e.message
                            }
                        }
                    }

                    loadBoardUseCase(boardId, forceRefresh = true)
                    if (failed > 0) {
                        _error.value = "$failed list(s) couldn't be reordered" +
                            (lastError?.let { ": $it" } ?: "")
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
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.deleteStack(
                        account = account,
                        boardId = boardId,
                        stackId = stackId
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId, forceRefresh = true)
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

    fun getAvailableBoards(): Flow<List<Board>> {
        return observeBoardsUseCase.observeAvailableBoards()
    }

    /**
     * Lists of a board, for the move/copy picker. If they cannot be read, that should be reported:
     * silently returning an empty list would make the picker look like a board without columns.
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> {
        return observeBoardsUseCase.getStacksForBoard(boardId)
            .onFailure { e -> _error.value = e.message ?: "Couldn't load the lists for that board" }
            .getOrDefault(emptyList())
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
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.moveCardToBoard(
                        account = account,
                        card = card,
                        sourceBoardId = sourceBoardId,
                        sourceStackId = sourceStackId,
                        targetBoardId = targetBoardId,
                        targetStackId = targetStackId
                    )
                        .onSuccess {
                            // No need to refresh the source board: deleteCard is now
                            // optimistic (marks PENDING_DELETE first → Room flow emits
                            // instantly → UI hides the card). The copy path is also
                            // optimistic in createCard. The board view stays consistent
                            // via observeStacks() without an extra forceRefresh call.
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = "Failed to move card: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error moving card: ${e.message}"
            }
        }
    }

    fun copyCardToBoard(
        card: Card,
        targetBoardId: Int,
        targetStackId: Int
    ) {
        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.copyCardToBoard(
                        account = account,
                        card = card,
                        targetBoardId = targetBoardId,
                        targetStackId = targetStackId
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = "Failed to copy card: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error copying card: ${e.message}"
            }
        }
    }

    /**
     * Throws away a pending change without uploading it.
     *
     * `BoardsListViewModel` has its twin. Used by the pending-changes sheet (`PendingSyncSheet`)
     * to offer discarding on Android.
     */
    fun discardPendingOperation(operation: PendingSyncOperation) {
        viewModelScope.launch {
            syncPendingOperationsUseCase.discardPendingOperation(operation)
                .onSuccess {
                    logger.d { "Discarded pending operation: ${operation.type} for ${operation.entityId}" }
                    _boardId.value?.let { loadBoard(it) }
                }
                .onFailure { error ->
                    _error.value = "Failed to discard: ${error.message}"
                }
        }
    }

    fun syncAll() {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    syncPendingOperationsUseCase.syncPendingOperations(account)
                        .onSuccess { syncedCount ->
                            logger.d { "✅ Synced $syncedCount operations" }
                            // The drain catches the exception of each sub-operation, logs it and
                            // carries on, so syncPendingOperations returns Result.success even if
                            // ALL of them failed. The `synced` counter stays at 0 and nobody
                            // notices: the user closes the dialog believing everything was synced
                            // (for example when the server answers 429 to every queued operation).
                            //
                            // So check the only thing that does not lie: how many operations are
                            // still pending. Bookmarks uses the same criterion.
                            val leftover = syncPendingOperationsUseCase.getPendingSyncCount()
                            if (leftover > 0) {
                                _error.value =
                                    "${countOf(leftover, "change")} could not be synced. They are still queued."
                            }
                            loadBoardUseCase(boardId, forceRefresh = true)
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

    fun getCardById(cardId: Int): Card? {
        return _stacks.value.flatMap { it.cards }.find { it.id == cardId }
    }

    fun updateCardDueDate(cardId: Int, stackId: Int, dueDate: String?) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        // Patch.Set(dueDate): a null here means "clear the due date", which the
                        // repository must not confuse with "leave it alone".
                        manageCardsUseCase.updateCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            dueDate = Patch.Set(dueDate)
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating due date"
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

    fun updateCardStartDate(cardId: Int, stackId: Int, startDate: String?) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // Patch.Set(startDate): a null here means "clear the start date", which the
                    // repository must not confuse with "leave it alone".
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        startDate = Patch.Set(startDate)
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error updating start date"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun updateCardDescription(cardId: Int, stackId: Int, newDescription: String) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.updateCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            description = Patch.Set(newDescription)
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating description"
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


    fun assignLabelToCard(stackId: Int, cardId: Int, labelId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            val account = sessionUseCase.getCurrentSession() ?: return@launchCardWrite
            manageCardsUseCase.assignLabel(account, boardId, stackId, cardId, labelId)
                .onFailure { error ->
                    logger.e(error) { "Failed to assign label" }
                    _error.value = labelErrorMessage(error, "Couldn't add the label")
                }
        }
    }

    fun removeLabelFromCard(stackId: Int, cardId: Int, labelId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            val account = sessionUseCase.getCurrentSession() ?: return@launchCardWrite
            manageCardsUseCase.removeLabel(account, boardId, stackId, cardId, labelId)
                .onFailure { error ->
                    logger.e(error) { "Failed to remove label" }
                    _error.value = labelErrorMessage(error, "Couldn't remove the label")
                }
        }
    }

    suspend fun getCardActivity(cardId: Int): Result<List<Activity>> {
        return manageBoardUseCase.getCardActivity(cardId)
    }

    // Comments operations
    suspend fun getComments(cardId: Int): Result<List<Comment>> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageCommentsUseCase.getComments(account, cardId)
    }

    suspend fun createComment(cardId: Int, message: String, parentId: Int? = null): Result<Comment> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageCommentsUseCase.createComment(account, cardId, message, parentId)
    }

    suspend fun deleteComment(cardId: Int, commentId: Int): Result<Unit> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageCommentsUseCase.deleteComment(account, cardId, commentId)
    }

    // Attachments operations
    suspend fun getAttachments(cardId: Int, stackId: Int): Result<List<Attachment>> {
        val boardId = _boardId.value
            ?: return Result.failure(IllegalStateException("No board loaded"))
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageAttachmentsUseCase.getAttachments(account, boardId, stackId, cardId)
    }

    /**
     * Uploads a file as a card attachment. Introduced for "paste image from the clipboard", but
     * the path works for any file.
     */
    suspend fun uploadAttachment(
        cardId: Int,
        stackId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> {
        val boardId = _boardId.value
            ?: return Result.failure(IllegalStateException("No board loaded"))
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageAttachmentsUseCase.uploadAttachment(
            account = account,
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            fileName = fileName,
            fileData = fileData
        )
    }

    suspend fun deleteAttachment(
        cardId: Int,
        stackId: Int,
        attachmentId: Int,
        type: String = "deck_file"
    ): Result<Unit> {
        val boardId = _boardId.value
            ?: return Result.failure(IllegalStateException("No board loaded"))
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageAttachmentsUseCase.deleteAttachment(account, boardId, stackId, cardId, attachmentId, type)
    }

    companion object {
        /** Archived cards only come from the server. */
        const val ARCHIVED_NOT_LOADED = "Couldn't load the archived cards — they're only on the server. Check your connection."
        /**
         * The board is in the list but its cards were never downloaded, and there is no network.
         * The screen shows it with "Retry".
         */
        const val BOARD_NOT_DOWNLOADED = "This board hasn't been downloaded yet. Connect and try again."
    }
}

/**
 * Applies the board search to the already filtered columns.
 *
 * Rules, designed around what one expects when typing:
 * - If the text matches the **column title**, the whole column is shown: you found the list, you
 *   do not want it to also hide its cards.
 * - Otherwise the column keeps only the cards that match (title or description), and if none
 *   match, the column disappears completely. Showing empty columns while searching is noise.
 * - With no text, nothing is touched.
 */
private fun applyBoardSearch(stacks: List<Stack>, query: String): List<Stack> {
    val needle = query.trim()
    if (needle.isEmpty()) return stacks
    return stacks.mapNotNull { stack ->
        if (stack.title.contains(needle, ignoreCase = true)) {
            stack
        } else {
            val matching = stack.cards.filter { card ->
                card.title.contains(needle, ignoreCase = true) ||
                    card.description?.contains(needle, ignoreCase = true) == true
            }
            if (matching.isEmpty()) null else stack.copy(cards = matching)
        }
    }
}

data class BoardUiState(
    val board: Board? = null,
    val stacks: List<Stack> = emptyList(),
    /**
     * The **unfiltered** columns, for what needs the whole board.
     *
     * The "Reorder lists" sheet must not use `stacks`, which is filtered by the search: with text
     * in the search box it would reorder a subset by numbering it 0..n-1, and the hidden columns
     * would keep their old numbers, so the order ending up on the server would be neither the
     * previous one nor the one the user just set.
     */
    val allStacks: List<Stack> = emptyList(),
    val isLoading: Boolean = true, // Start as true to show loading initially
    val error: String? = null,
    val showArchivedCards: Boolean = false,
    val showCardCoverImages: Boolean = true,
    val isCompactMode: Boolean = false,
    val filterByTags: Set<Label> = emptySet(),
    val filterByUsers: Set<Owner> = emptySet(),
    val filterByStatus: CardFilterStatus = CardFilterStatus.ALL,
    val filterByDueDate: DueDateFilter = DueDateFilter.ALL,
    val hasActiveFilters: Boolean = false,
    /** Board search text (empty = not searching). */
    val boardSearchQuery: String = "",
    /** Reactive filter-badge count (M11): derived in the uiState combine so the
     * badge recomposes when filters change, unlike the plain getter. */
    val activeFiltersCount: Int = 0,
    val initialLoadComplete: Boolean = false,
    val stacksReady: Boolean = false // True when stacks for current board have loaded
)

data class BoardFilters(
    val tags: Set<Label>,
    val users: Set<Owner>,
    val status: CardFilterStatus,
    val dueDate: DueDateFilter,
    /** Board search text; it travels with the filters because it is applied together with them. */
    val searchQuery: String = ""
)

data class BoardPreferences(
    val showArchived: Boolean,
    val showCoverImages: Boolean,
    val isCompact: Boolean
)

data class LoadingState(
    val isLoading: Boolean,
    val error: String?,
    // No `initialLoadComplete` here: it travels with the board in `BoardLoad` (see `_boardLoad`).
    val stacksReady: Boolean,
    val apiLoadComplete: Boolean
)
