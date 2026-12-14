package com.desarrollodroide.nextcloudapps.feature.deck.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.appendSharedText
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A board or a list of the sheet. `color` is the board one, in hex without `#`. */
data class ShareDeckOption(val id: Int, val title: String, val color: String? = null)

/** State of the "Add to Deck" sheet. */
sealed interface ShareCardState {
    data object Loading : ShareCardState
    data object NotSignedIn : ShareCardState
    data object NothingToSave : ShareCardState

    data class Ready(
        val title: String,
        val description: String,
        val boards: List<ShareDeckOption>,
        val selectedBoardId: Int?,
        val stacks: List<ShareDeckOption>,
        val selectedStackId: Int?,
        /** "Add to card": the shared content goes at the end of the description of [selectedCardId]. */
        val appending: Boolean = false,
        /** The cards of the chosen list, for "Add to card". */
        val cards: List<ShareDeckOption> = emptyList(),
        val selectedCardId: Int? = null,
        val isSaving: Boolean = false,
        val error: String? = null
    ) : ShareCardState

    /**
     * `pending` = offline: it will be uploaded when the app syncs again. `cardTitle` only for "Add to
     * card": the card it was added to.
     */
    data class Saved(
        val boardId: Int,
        val stackId: Int,
        val boardTitle: String?,
        val stackTitle: String?,
        val pending: Boolean,
        val cardTitle: String? = null
    ) : ShareCardState
}

/**
 * Creates a Deck card from what is shared from another app, choosing board and list. The title
 * comes from the subject or the text and the description is the shared content (usually the link).
 * Android only; see `ShareBookmarkViewModel`.
 *
 * Only boards where the user can edit are offered: on a read-only one the server rejects the card.
 *
 * With "Add to card" nothing is created: the shared content is appended to the description of an
 * existing card (like "Add to card" in the official Deck app).
 *
 * @param lastBoardId / lastStackId the destination of the last time, or the one of the Direct Share
 *   shortcut the sheet was opened with.
 * @param fetchTitle the page title when only a URL was shared (see `fetchLinkTitle`); `null` in
 *   tests.
 * @param isOnline to report "pending" when adding to a card: the update does not change the id, so
 *   there is no other way to know.
 */
class ShareCardViewModel(
    private val shared: SharedText?,
    private val sessionUseCase: SessionUseCase,
    private val observeBoards: ObserveBoardsUseCase,
    private val manageCards: ManageCardsUseCase,
    private val lastBoardId: Int?,
    private val lastStackId: Int?,
    private val remember: (boardId: Int, stackId: Int) -> Unit,
    private val fetchTitle: (suspend (String) -> String?)? = null,
    private val isOnline: () -> Boolean = { true }
) : ViewModel() {

    private val _state = MutableStateFlow<ShareCardState>(ShareCardState.Loading)
    val state: StateFlow<ShareCardState> = _state.asStateFlow()

    private var account: NextcloudAccount? = null
    private var stacksJob: Job? = null

    /** The cards of each list of the chosen board, as they come from the cache. */
    private var cardsByStack: Map<Int, List<Card>> = emptyMap()

    /** Whether the user has already touched the title: the one coming from the web does not overwrite it. */
    private var titleEdited = false

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val content = shared ?: run {
            _state.value = ShareCardState.NothingToSave
            return
        }
        val session = sessionUseCase.getCurrentSession() ?: run {
            _state.value = ShareCardState.NotSignedIn
            return
        }
        account = session

        observeBoards.observeAvailableBoards().collect { all ->
            val boards = all.filter { it.canAddCards(session.username) }
                .map { ShareDeckOption(it.id, it.title, it.color) }
            val current = _state.value
            // Saved: do not go back to Ready with a late emission (see ShareNoteViewModel).
            if (current is ShareCardState.Saved) return@collect
            val previous = (current as? ShareCardState.Ready)?.selectedBoardId
            val boardId = (previous ?: lastBoardId)?.takeIf { id -> boards.any { it.id == id } }
                ?: boards.firstOrNull()?.id
            _state.value = when (current) {
                is ShareCardState.Ready -> current.copy(boards = boards, selectedBoardId = boardId)
                else -> ShareCardState.Ready(
                    title = content.suggestedTitle(),
                    description = content.text,
                    boards = boards,
                    selectedBoardId = boardId,
                    stacks = emptyList(),
                    selectedStackId = null
                )
            }
            if (current !is ShareCardState.Ready) fetchTitleIfOnlyUrl(content)
            if (boardId != null && boardId != previous) loadStacks(boardId, preferredStackId = lastStackId)
        }
    }

    /** Only a URL and no subject: the title would be the URL, so the page title is tried instead. */
    private fun fetchTitleIfOnlyUrl(content: SharedText) {
        val fetch = fetchTitle ?: return
        val url = content.url ?: return
        if (content.subject != null || content.textWithoutUrl.isNotEmpty()) return
        viewModelScope.launch {
            val title = fetch(url) ?: return@launch
            if (!titleEdited) updateReady { it.copy(title = title.take(255)) }
        }
    }

    private fun Board.canAddCards(username: String): Boolean =
        permissions.edit || owner.uid == username

    /** The board lists: the cached ones first, and the server refreshes them afterwards. */
    private fun loadStacks(boardId: Int, preferredStackId: Int?) {
        stacksJob?.cancel()
        stacksJob = viewModelScope.launch {
            launch { observeBoards.getStacksForBoard(boardId) }
            observeBoards.observeStacks(boardId).collect { list ->
                val visible = list.filter { it.deletedAt == 0 }.sortedBy { it.order }
                cardsByStack = visible.associate { stack ->
                    stack.id to stack.cards.filter { !it.archived && it.deletedAt == 0 }.sortedBy { it.order }
                }
                val stacks = visible.map { ShareDeckOption(it.id, it.title) }
                updateReady { ready ->
                    if (ready.selectedBoardId != boardId) return@updateReady ready
                    val keep = ready.selectedStackId ?: preferredStackId
                    val stackId = keep?.takeIf { id -> stacks.any { it.id == id } } ?: stacks.firstOrNull()?.id
                    ready.copy(stacks = stacks, selectedStackId = stackId).withCards()
                }
            }
        }
    }

    /** The cards of the chosen list, keeping the selected one if it is still there. */
    private fun ShareCardState.Ready.withCards(): ShareCardState.Ready {
        val cards = cardsByStack[selectedStackId].orEmpty().map { ShareDeckOption(it.id, it.title) }
        return copy(
            cards = cards,
            selectedCardId = selectedCardId?.takeIf { id -> cards.any { it.id == id } } ?: cards.firstOrNull()?.id
        )
    }

    fun onTitleChange(title: String) {
        titleEdited = true
        updateReady { it.copy(title = title.take(255), error = null) }
    }

    fun onAppendingChange(appending: Boolean) = updateReady { it.copy(appending = appending, error = null) }

    fun onCardSelected(cardId: Int) = updateReady { it.copy(selectedCardId = cardId, error = null) }

    fun onDescriptionChange(description: String) = updateReady { it.copy(description = description, error = null) }

    fun onBoardSelected(boardId: Int) {
        val ready = _state.value as? ShareCardState.Ready ?: return
        if (ready.selectedBoardId == boardId) return
        updateReady {
            it.copy(
                selectedBoardId = boardId,
                stacks = emptyList(),
                selectedStackId = null,
                cards = emptyList(),
                selectedCardId = null,
                error = null
            )
        }
        loadStacks(boardId, preferredStackId = null)
    }

    fun onStackSelected(stackId: Int) = updateReady {
        it.copy(selectedStackId = stackId, selectedCardId = null, error = null).withCards()
    }

    fun save() {
        val ready = _state.value as? ShareCardState.Ready ?: return
        val session = account ?: return
        val boardId = ready.selectedBoardId ?: return
        val stackId = ready.selectedStackId ?: return
        if (ready.isSaving) return
        if (ready.appending) {
            appendToCard(ready, session, boardId, stackId)
            return
        }
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            manageCards.createCard(
                account = session,
                boardId = boardId,
                stackId = stackId,
                title = ready.title.trim(),
                description = ready.description.trim().ifEmpty { null }
            ).onSuccess { card ->
                remember(boardId, stackId)
                _state.value = ShareCardState.Saved(
                    boardId = boardId,
                    stackId = stackId,
                    boardTitle = ready.boards.firstOrNull { it.id == boardId }?.title,
                    stackTitle = ready.stacks.firstOrNull { it.id == stackId }?.title,
                    // Negative temporary id = still in the queue, not uploaded.
                    pending = card.id < 0
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.message ?: "Couldn't create the card") }
            }
        }
    }

    /**
     * "Add to card": the card description with the shared content at the end. Only the description
     * is sent; the repository fills in the rest from the cache (the Deck PUT replaces the whole card).
     */
    private fun appendToCard(ready: ShareCardState.Ready, session: NextcloudAccount, boardId: Int, stackId: Int) {
        val cardId = ready.selectedCardId ?: return
        val card = cardsByStack[stackId]?.firstOrNull { it.id == cardId } ?: return
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            manageCards.updateCard(
                account = session,
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                description = Patch.Set(appendSharedText(card.description, ready.description))
            ).onSuccess {
                remember(boardId, stackId)
                _state.value = ShareCardState.Saved(
                    boardId = boardId,
                    stackId = stackId,
                    boardTitle = ready.boards.firstOrNull { it.id == boardId }?.title,
                    stackTitle = ready.stacks.firstOrNull { it.id == stackId }?.title,
                    pending = cardId < 0 || !isOnline(),
                    cardTitle = card.title
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.message ?: "Couldn't update the card") }
            }
        }
    }

    private fun updateReady(block: (ShareCardState.Ready) -> ShareCardState.Ready) {
        _state.update { current -> if (current is ShareCardState.Ready) block(current) else current }
    }
}
