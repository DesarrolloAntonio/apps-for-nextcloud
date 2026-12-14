package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.feature.deck.utils.cleanCardTitle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.GetUpcomingCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class UpcomingCardsUiState(
    val overdueCards: List<Card> = emptyList(),
    val todayCards: List<Card> = emptyList(),
    val tomorrowCards: List<Card> = emptyList(),
    val next7DaysCards: List<Card> = emptyList(),
    val laterCards: List<Card> = emptyList(),
    val noDueDateCards: List<Card> = emptyList(),
    val isLoading: Boolean = true,
    val expandedSections: Set<DateUtils.UpcomingCategory> = DateUtils.UpcomingCategory.entries.toSet(),
    /**
     * Message for the user, or null.
     *
     * Everything done from the ⋮ of *Upcoming* (mark done, assign to me, archive) used to fail
     * **silently**: the error only went to the log, so the card stayed the same with no
     * explanation.
     */
    val actionError: String? = null,
    /**
     * Upcoming fetches the boards one by one and the list used to grow (4 → 32 cards) with no
     * sign that more were coming. While it lasts, a progress bar is shown.
     */
    val isFetchingBoards: Boolean = false
)

class UpcomingCardsViewModel(
    private val getUpcomingCardsUseCase: GetUpcomingCardsUseCase,
    private val sessionUseCase: SessionUseCase,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val observeBoardsUseCase: ObserveBoardsUseCase,
    /** Where the collapsed sections are remembered. Null = in memory only (old tests). */
    private val settingsRepository: com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository? = null
) : ViewModel() {

    private val logger = Logger.withTag("UpcomingCardsViewModel")

    // The collapsed state is remembered (leaving and coming back, process death).
    private val _expandedSections = MutableStateFlow(
        settingsRepository?.getCollapsedUpcomingSections().orEmpty().let { collapsed ->
            DateUtils.UpcomingCategory.entries.filter { it.name !in collapsed }.toSet()
        }
    )
    private val _isLoading = MutableStateFlow(true)
    /** The boards are being fetched one by one; the list keeps growing meanwhile. */
    private val _isFetchingBoards = MutableStateFlow(false)
    /** Message for the last ⋮ action that failed. */
    private val _actionError = MutableStateFlow<String?>(null)

    private val upcomingCardsFlow = getUpcomingCardsUseCase.observeUpcomingCards()
        .onEach { cards ->
            logger.d { "Upcoming cards received: ${cards.size} cards" }
            cards.forEach { card ->
                logger.d { "  - Card: ${card.title}, duedate: ${card.duedate}, archived: ${card.archived}, done: ${card.done}" }
            }
        }

    val uiState: StateFlow<UpcomingCardsUiState> = combine(
        upcomingCardsFlow,
        _expandedSections,
        _isLoading,
        _actionError,
        _isFetchingBoards
    ) { cards, expandedSections, isLoading, actionError, isFetchingBoards ->
        val grouped = cards.groupBy { card ->
            DateUtils.getUpcomingCategory(card.duedate)
        }

        UpcomingCardsUiState(
            overdueCards = grouped[DateUtils.UpcomingCategory.OVERDUE] ?: emptyList(),
            todayCards = grouped[DateUtils.UpcomingCategory.TODAY] ?: emptyList(),
            tomorrowCards = grouped[DateUtils.UpcomingCategory.TOMORROW] ?: emptyList(),
            next7DaysCards = grouped[DateUtils.UpcomingCategory.NEXT_7_DAYS] ?: emptyList(),
            laterCards = grouped[DateUtils.UpcomingCategory.LATER] ?: emptyList(),
            noDueDateCards = grouped[DateUtils.UpcomingCategory.NO_DUE_DATE] ?: emptyList(),
            // Only say "loading" while there is nothing to show: if Room already has cards from
            // a previous visit, they are shown and the download runs in the background.
            isLoading = isLoading && cards.isEmpty(),
            expandedSections = expandedSections,
            actionError = actionError,
            isFetchingBoards = isFetchingBoards
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UpcomingCardsUiState()
    )

    init {
        loadCardsOfEveryBoard()
    }

    /**
     * Fetches the cards of **all** boards when the screen opens.
     *
     * Without this, *Upcoming cards* came up **empty on a fresh install**: the list only observes
     * Room (`observeVisibleCards`), and cards only entered Room when each board was opened one by
     * one. So the screen showed "what you have already downloaded" instead of "what is pending",
     * and it did so with the empty state ("No upcoming cards"), which claims the opposite.
     *
     * The Deck API has no "all my cards" endpoint, so the boards have to be walked. It uses
     * `getStacksForBoard` and **not** `LoadBoardUseCase`: the former only downloads, while the
     * latter also marks the board as available offline, and enrolling every board in offline sync
     * because the user opened a list would be a side effect they did not ask for.
     *
     * It is network work and deliberately sequential: it is N requests, and there is no need to
     * fire them all at once against a self-hosted Nextcloud, which is often short on resources.
     * The list does not wait for it to finish: what is already in Room is shown right away and
     * the rest appears as it arrives.
     */
    private var loadEveryBoardJob: kotlinx.coroutines.Job? = null

    /**
     * On iOS there is one ViewModel for the whole life of the app, so this used to run only at
     * startup: a card deleted on another device stayed in Upcoming until its board was opened.
     * iOS calls it when the screen opens and on pull-to-refresh; Android, on pull-to-refresh.
     */
    fun refresh() {
        if (loadEveryBoardJob?.isActive == true) return
        loadCardsOfEveryBoard()
    }

    private fun loadCardsOfEveryBoard() {
        loadEveryBoardJob = viewModelScope.launch {
            _isFetchingBoards.value = true
            try {
                traerTodosLosTableros()
            } finally {
                _isFetchingBoards.value = false
            }
        }
    }

    private suspend fun traerTodosLosTableros() {
        run {
            val boards = runCatching { observeBoardsUseCase.observeAvailableBoards().first() }
                .getOrElse { e ->
                    logger.e(e) { "Could not read the boards for Upcoming" }
                    _isLoading.value = false
                    return@run
                }
            logger.d { "Upcoming: fetching cards from ${boards.size} boards" }
            for (board in boards) {
                observeBoardsUseCase.getStacksForBoard(board.id)
                    .onFailure { e -> logger.w { "Upcoming: board ${board.id} failed: ${e.message}" } }
            }
            _isLoading.value = false
        }
    }

    fun toggleSection(category: DateUtils.UpcomingCategory) {
        _expandedSections.value = if (_expandedSections.value.contains(category)) {
            _expandedSections.value - category
        } else {
            _expandedSections.value + category
        }
        settingsRepository?.let { repo ->
            val plegadas = DateUtils.UpcomingCategory.entries
                .filter { it !in _expandedSections.value }.map { it.name }.toSet()
            viewModelScope.launch { repo.setCollapsedUpcomingSections(plegadas) }
        }
    }

    suspend fun getBoardIdForStack(stackId: Int): Int {
        return getUpcomingCardsUseCase.getBoardIdForStack(stackId)
    }

    // ===================== Card menu actions =====================
    //
    // The web has a ⋮ menu in *Upcoming cards* with the SAME actions as in a board (change
    // color, details, edit title, assign to me, mark done, move/copy, archive, delete).
    //
    // Wiring it up needs the **board**: every `ManageCardsUseCase` operation takes `boardId` +
    // `stackId`, and a `Card` only carries `stackId`. It is resolved with `getBoardIdForStack`.

    /**
     * Runs an action on a card, resolving its board first.
     *
     * All the actions share the same preamble (session + `boardId`), and none of them refreshes
     * by hand: the list comes from `observeVisibleCards()`, i.e. from Room, so the write
     * re-emits it on its own. Refreshing here would duplicate the request.
     */
    private fun onCard(card: Card, what: String, action: suspend (account: NextcloudAccount, boardId: Int) -> Result<*>) {
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: run {
                logger.w { "$what: no session, ignored" }
                _actionError.value = "$what: you're not signed in"
                return@launch
            }
            val boardId = runCatching { getUpcomingCardsUseCase.getBoardIdForStack(card.stackId) }
                .getOrElse { e ->
                    logger.e(e) { "$what: could not resolve the board of stack ${card.stackId}" }
                    _actionError.value = "$what: couldn't find the card's board"
                    return@launch
                }
            action(account, boardId)
                .onFailure { e ->
                    logger.e(e) { "$what failed for card ${card.id}" }
                    _actionError.value = "$what failed: ${e.message ?: "unknown error"}"
                }
        }
    }

    /** The message has already been shown. */
    fun clearActionError() {
        _actionError.value = null
    }

    fun toggleMarkDone(card: Card) = onCard(card, "Mark as done") { account, boardId ->
        manageCardsUseCase.toggleCardDone(
            account = account,
            boardId = boardId,
            stackId = card.stackId,
            cardId = card.id,
            // `done` is a timestamp, not a boolean: empty = not done.
            isDone = !card.done.isNullOrEmpty()
        )
    }

    fun archiveCard(card: Card) = onCard(card, "Archive") { account, boardId ->
        manageCardsUseCase.archiveCard(account, boardId, card.stackId, card.id)
    }

    fun assignToMe(card: Card) = onCard(card, "Assign to me") { account, boardId ->
        manageCardsUseCase.assignUser(account, boardId, card.stackId, card.id, account.username)
    }

    fun unassignMyself(card: Card) = onCard(card, "Unassign me") { account, boardId ->
        manageCardsUseCase.unassignUser(account, boardId, card.stackId, card.id, account.username)
    }

    fun updateCardTitle(card: Card, newTitle: String) = onCard(card, "Rename") { account, boardId ->
        manageCardsUseCase.updateCard(
            account = account,
            boardId = boardId,
            stackId = card.stackId,
            cardId = card.id,
            title = Patch.Set(cleanCardTitle(newTitle)) // a title is a single line
        )
    }

    fun deleteCard(card: Card) = onCard(card, "Delete") { account, boardId ->
        manageCardsUseCase.deleteCard(account, boardId, card.stackId, card.id)
    }

    fun moveCardToBoard(card: Card, targetBoardId: Int, targetStackId: Int) =
        onCard(card, "Move") { account, boardId ->
            manageCardsUseCase.moveCardToBoard(
                account = account,
                card = card,
                sourceBoardId = boardId,
                sourceStackId = card.stackId,
                targetBoardId = targetBoardId,
                targetStackId = targetStackId
            )
        }

    fun copyCardToBoard(card: Card, targetBoardId: Int, targetStackId: Int) =
        onCard(card, "Copy") { account, _ ->
            manageCardsUseCase.copyCardToBoard(account, card, targetBoardId, targetStackId)
        }

    /** Boards where a card can be moved/copied. */
    fun getAvailableBoards(): Flow<List<Board>> = observeBoardsUseCase.observeAvailableBoards()

    /**
     * Lists of the board chosen in the move/copy dialog.
     *
     * As in `BoardContentViewModel`: if they fail, silently returning an empty list makes the
     * board look like it has no columns. Here the failure is at least reported.
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> =
        observeBoardsUseCase.getStacksForBoard(boardId)
            .onFailure { e ->
                logger.e(e) { "Could not read the lists of board $boardId" }
                // Also show it to the user: otherwise the dialog would show a board without lists.
                _actionError.value = "Couldn't load that board's lists: ${e.message ?: "network error"}"
            }
            .getOrDefault(emptyList())
}
