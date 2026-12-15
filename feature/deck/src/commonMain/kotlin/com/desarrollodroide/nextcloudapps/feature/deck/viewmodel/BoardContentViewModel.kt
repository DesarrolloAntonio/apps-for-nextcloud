package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.model.deck.cardBoardOrder
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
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
        failure: String,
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

    private fun showError(error: Throwable, failure: String) {
        if (error is CancellationException) return
        logger.w(error) { failure }
        _error.value = error.message?.takeIf { it.isNotBlank() } ?: failure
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
        LoadingState(loading, error, stacksReady)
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
            hasActiveFilters = countActiveFilters(filters) > 0,
            activeFiltersCount = countActiveFilters(filters),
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
                    val loaded = loadBoardUseCase(boardId)
                    // The repositories return the cancellation as one more failure. If another board has been
                    // opened meanwhile, nothing of this one may be shown.
                    ensureActive()
                    loaded.onFailure { error ->
                        // It only fails when there is NOTHING of the board locally: it has to be said, or its
                        // lists would look empty.
                        _error.value = if (_boardLoad.value.board == null) error.message else BOARD_NOT_DOWNLOADED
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
     * A vertical pull-to-refresh does not work here: the board already scrolls horizontally and
     * each column vertically, and the gesture would fight with card drag & drop. It is a menu
     * action instead.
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
                    _error.value = ARCHIVED_NOT_LOADED
                }
                loaded.onFailure { error ->
                    logger.e(error) { "Refresh failed for board $boardId" }
                    _error.value = BOARD_NOT_DOWNLOADED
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

    fun createStack(title: String) = write("Couldn't create the list") { account, boardId ->
        manageStacksUseCase.createStack(account = account, boardId = boardId, title = title)
            .onSuccess { loadBoardUseCase(boardId) }
    }

    fun createCard(stackId: Int, title: String, description: String = "") =
        write("Couldn't create the card") { account, boardId ->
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
        val position = positionInStack(toStackId, card.id, newIndex)
        val current = cardsOf(_stacks.value, toStackId).indexOfFirst { it.id == card.id }
        if (position == current) return

        write("Couldn't move the card") { account, boardId ->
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
     * The position among ALL the cards of the list of one dropped at [visibleIndex] of the ones on screen. With a
     * filter, a search or hidden archived cards they are not the same: the card goes next to its visible neighbor.
     */
    private fun positionInStack(stackId: Int, movedCardId: Int, visibleIndex: Int): Int {
        val all = cardsOf(_stacks.value, stackId).filter { it.id != movedCardId }
        val visible = cardsOf(uiState.value.stacks, stackId).filter { it.id != movedCardId }
        val next = visible.getOrNull(visibleIndex)
        if (next != null) return all.indexOfFirst { it.id == next.id }
        val last = visible.lastOrNull() ?: return all.size
        return all.indexOfFirst { it.id == last.id } + 1
    }

    private fun cardsOf(stacks: List<Stack>, stackId: Int): List<Card> =
        stacks.find { it.id == stackId }?.cards.orEmpty().sortedWith(cardBoardOrder)

    /**
     * Leaves the cards of a list in the order of [orderedCardIds], which are the ones on screen: the ones a filter
     * hides keep their place.
     *
     * One after another and not at once: each call renumbers the whole list, so it has to see the result of the
     * previous one. If one fails it stops, because the rest of the positions would no longer be right.
     */
    fun reorderCardsInStack(stackId: Int, orderedCardIds: List<Int>) {
        val current = cardsOf(_stacks.value, stackId).map { it.id }.toMutableList()
        val visible = orderedCardIds.filter { it in current }
        val next = visible.iterator()
        val target = current.map { if (it in visible) next.next() else it }

        write("Couldn't reorder the cards") { account, boardId ->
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

    fun deleteCard(cardId: Int, stackId: Int) = write("Couldn't delete the card") { account, boardId ->
        manageCardsUseCase.deleteCard(account, boardId, stackId, cardId)
    }

    fun toggleShowArchivedCards() {
        viewModelScope.launch {
            val show = !showArchivedCards.value
            preferencesUseCase.setShowArchivedCards(show)
            if (show) fetchArchivedCards()
        }
    }

    /** The server sends the archived cards apart from the rest, so they are only asked for when they are going to be seen. */
    private suspend fun fetchArchivedCards() {
        val boardId = _boardId.value ?: return
        loadBoardUseCase.fetchArchivedCards(boardId).onFailure { error ->
            logger.e(error) { "Failed to fetch archived cards" }
            if (_boardId.value == boardId) _error.value = ARCHIVED_NOT_LOADED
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
        if (status == CardFilterStatus.ARCHIVED) viewModelScope.launch { fetchArchivedCards() }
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

    private fun countActiveFilters(filters: BoardFilters): Int =
        filters.tags.size + filters.users.size +
            (if (filters.status != CardFilterStatus.ALL) 1 else 0) +
            (if (filters.dueDate != DueDateFilter.ALL) 1 else 0)

    private var titleSaveJob: Job? = null

    /** Saved after a pause in the typing: the field calls this on every key. */
    fun updateCardTitle(card: Card, newTitle: String) {
        titleSaveJob?.cancel()
        val title = cleanCardTitle(newTitle)
        // An empty title is on its way to being another one: the server does not accept it.
        if (title.isBlank() || title == card.title) return
        titleSaveJob = viewModelScope.launch {
            delay(TITLE_SAVE_DELAY_MS)
            updateCard(card.id, card.stackId, "Couldn't save the title", title = Patch.Set(title))
        }
    }

    /** [colorHex] is a hex without '#', or null to remove the card's color. */
    fun setCardColor(card: Card, colorHex: String?) =
        updateCard(card.id, card.stackId, "Couldn't change the color", color = Patch.Set(colorHex))

    fun updateCardDueDate(cardId: Int, stackId: Int, dueDate: String?) =
        updateCard(cardId, stackId, "Couldn't change the due date", dueDate = Patch.Set(dueDate))

    fun updateCardStartDate(cardId: Int, stackId: Int, startDate: String?) =
        updateCard(cardId, stackId, "Couldn't change the start date", startDate = Patch.Set(startDate))

    fun updateCardDescription(cardId: Int, stackId: Int, newDescription: String) =
        updateCard(cardId, stackId, "Couldn't save the description", description = Patch.Set(newDescription))

    /** A `Patch.Set(null)` clears the field; the ones left out stay as they are. */
    private fun updateCard(
        cardId: Int,
        stackId: Int,
        failure: String,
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
        write("Couldn't update the card") { account, boardId ->
            manageCardsUseCase.toggleCardDone(account, boardId, stackId, cardId, isDone = currentlyDone)
        }

    fun archiveCard(cardId: Int, stackId: Int) = write("Couldn't archive the card") { account, boardId ->
        manageCardsUseCase.archiveCard(account, boardId, stackId, cardId)
    }

    fun unarchiveCard(cardId: Int, stackId: Int) = write("Couldn't unarchive the card") { account, boardId ->
        manageCardsUseCase.unarchiveCard(account, boardId, stackId, cardId)
    }

    fun assignCurrentUserToCard(cardId: Int, stackId: Int) = write("Couldn't assign the card") { account, boardId ->
        manageCardsUseCase.assignUser(account, boardId, stackId, cardId, account.username)
    }

    fun unassignCurrentUserFromCard(cardId: Int, stackId: Int) =
        write("Couldn't unassign the card") { account, boardId ->
            manageCardsUseCase.unassignUser(account, boardId, stackId, cardId, account.username)
        }

    fun assignUserToCard(cardId: Int, stackId: Int, user: Owner) =
        write("Couldn't assign the card") { account, boardId ->
            manageCardsUseCase.assignUser(account, boardId, stackId, cardId, user.uid)
        }

    fun unassignUserFromCard(cardId: Int, stackId: Int, userId: String) =
        write("Couldn't unassign the card") { account, boardId ->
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
        // The Deck API requires both title and order on PUT requests
        val currentOrder = _stacks.value.find { it.id == stackId }?.order
        write("Couldn't rename the list") { account, boardId ->
            manageStacksUseCase.updateStack(
                account = account,
                boardId = boardId,
                stackId = stackId,
                title = newTitle,
                order = currentOrder
            ).onSuccess { loadBoardUseCase(boardId) }
        }
    }

    fun archiveAllCardsInStack(stackId: Int) = write("Couldn't archive the cards") { account, boardId ->
        val results = cardsOf(_stacks.value, stackId).filterNot { it.archived }
            .map { card -> manageCardsUseCase.archiveCard(account, boardId, stackId, card.id) }
        loadBoardUseCase(boardId)
        summary(results, "card(s) couldn't be archived")
    }

    /** One failure for a batch: how many failed and why the last one did. */
    private fun summary(results: List<Result<*>>, what: String): Result<*> {
        val failed = results.filter { it.isFailure }
        if (failed.isEmpty()) return Result.success(Unit)
        val reason = failed.last().exceptionOrNull()?.message?.let { ": $it" }.orEmpty()
        return Result.failure<Unit>(IllegalStateException("${failed.size} $what$reason"))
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

        write("Couldn't reorder the lists") { account, _ ->
            // The whole order goes to local storage at once BEFORE uploading anything. Otherwise each PUT would
            // save its response separately and the screen would go through intermediate orders.
            manageStacksUseCase.applyLocalOrder(boardId, reorderedStacks.map { it.id })

            // Upload every column whose `order` is not already its position, not only the ones that moved: real
            // boards have ties and gaps (0, 0, 999).
            val currentOrderById = currentStacks.associate { it.id to it.order }
            val results = reorderedStacks.mapIndexedNotNull { newOrder, stack ->
                if (currentOrderById[stack.id] == newOrder) return@mapIndexedNotNull null
                manageStacksUseCase.updateStack(
                    account = account,
                    boardId = boardId,
                    stackId = stack.id,
                    title = stack.title,
                    order = newOrder
                )
            }
            loadBoardUseCase(boardId)
            summary(results, "list(s) couldn't be reordered")
        }
    }

    fun deleteStack(stackId: Int) = write("Couldn't delete the list") { account, boardId ->
        manageStacksUseCase.deleteStack(account = account, boardId = boardId, stackId = stackId)
            .onSuccess { loadBoardUseCase(boardId) }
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

    fun moveCardToBoard(card: Card, sourceStackId: Int, targetBoardId: Int, targetStackId: Int) =
        write("Couldn't move the card") { account, _ ->
            manageCardsUseCase.moveCardToBoard(
                account = account,
                card = card,
                sourceStackId = sourceStackId,
                targetBoardId = targetBoardId,
                targetStackId = targetStackId
            )
        }

    fun copyCardToBoard(card: Card, targetBoardId: Int, targetStackId: Int) =
        write("Couldn't copy the card") { account, _ ->
            manageCardsUseCase.copyCardToBoard(
                account = account,
                card = card,
                targetBoardId = targetBoardId,
                targetStackId = targetStackId
            )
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
        write("Couldn't sync") { account, boardId ->
            _isLoading.value = true
            try {
                syncPendingOperationsUseCase.syncPendingOperations(account).onSuccess {
                    loadBoardUseCase(boardId)
                    // The drain carries on when an operation fails, so its result is a success even if none went up.
                    // What is still in the queue is the only thing that tells.
                    val leftover = syncPendingOperationsUseCase.getPendingSyncCount()
                    if (leftover > 0) {
                        _error.value = "${countOf(leftover, "change")} could not be synced. They are still queued."
                    }
                }
            } finally {
                _isLoading.value = false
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
        write("Couldn't add the label") { account, boardId ->
            manageCardsUseCase.assignLabel(account, boardId, stackId, cardId, labelId)
        }

    fun removeLabelFromCard(stackId: Int, cardId: Int, labelId: Int) =
        write("Couldn't remove the label") { account, boardId ->
            manageCardsUseCase.removeLabel(account, boardId, stackId, cardId, labelId)
        }

    /** Runs in this scope: leaving the card must not cancel halfway something the user has already sent. */
    private suspend fun <T> finishing(block: suspend () -> Result<T>): Result<T> =
        viewModelScope.async { block() }.await()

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
        return finishing { manageCommentsUseCase.createComment(account, cardId, message, parentId) }
    }

    suspend fun deleteComment(cardId: Int, commentId: Int): Result<Unit> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return finishing { manageCommentsUseCase.deleteComment(account, cardId, commentId) }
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
        return finishing {
            manageAttachmentsUseCase.uploadAttachment(
                account = account,
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                fileName = fileName,
                fileData = fileData
            )
        }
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
        return finishing {
            manageAttachmentsUseCase.deleteAttachment(account, boardId, stackId, cardId, attachmentId, type)
        }
    }

    companion object {
        private const val TITLE_SAVE_DELAY_MS = 400L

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
    val stacksReady: Boolean
)
