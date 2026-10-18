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

/** Un tablero o una lista de la hoja. `color` es el del tablero, en hex sin `#`. */
data class ShareDeckOption(val id: Int, val title: String, val color: String? = null)

/** Estado de la hoja «Add to Deck». */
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
        /** «Add to card»: lo compartido va al final de la descripción de [selectedCardId]. */
        val appending: Boolean = false,
        /** Las tarjetas de la lista elegida, para «Add to card». */
        val cards: List<ShareDeckOption> = emptyList(),
        val selectedCardId: Int? = null,
        val isSaving: Boolean = false,
        val error: String? = null
    ) : ShareCardState

    /**
     * `pending` = sin red: se subirá cuando la app vuelva a sincronizar. `cardTitle` sólo en «Add to
     * card»: la tarjeta a la que se ha añadido.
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
 * Crea una tarjeta de Deck con lo que se comparte desde otra app, eligiendo tablero y lista. El
 * título sale del asunto o del texto y la descripción es lo compartido (el enlace, normalmente).
 * Sólo Android; ver `ShareBookmarkViewModel`.
 *
 * Sólo se ofrecen los tableros donde se puede editar: en uno de sólo lectura el servidor rechaza la
 * tarjeta.
 *
 * Con «Add to card» no se crea nada: lo compartido se añade al final de la descripción de una
 * tarjeta que ya existe (como «Add to card» de la app oficial de Deck).
 *
 * @param lastBoardId / lastStackId el destino de la última vez, o el del atajo de Direct Share con
 *   el que se ha abierto la hoja.
 * @param fetchTitle el título de la página cuando sólo se ha compartido una URL (ver
 *   `fetchLinkTitle`); `null` en los tests.
 * @param isOnline para avisar de «pendiente» al añadir a una tarjeta: la actualización no cambia el
 *   id, así que no hay otra forma de saberlo.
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

    /** Las tarjetas de cada lista del tablero elegido, tal como vienen de la caché. */
    private var cardsByStack: Map<Int, List<Card>> = emptyMap()

    /** Si el usuario ya ha tocado el título: el que llegue de la web no lo pisa. */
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
            // Guardada: no volver a Ready con una emisión tardía (ver ShareNoteViewModel).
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

    /** Sólo una URL y sin asunto: el título sería la URL, así que se intenta el de la página. */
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

    /** Las listas del tablero: primero las de la caché y el servidor las refresca detrás. */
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

    /** Las tarjetas de la lista elegida, conservando la marcada si sigue ahí. */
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
                    // Id temporal negativo = sigue en la cola, sin subir.
                    pending = card.id < 0
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.message ?: "Couldn't create the card") }
            }
        }
    }

    /**
     * «Add to card»: la descripción de la tarjeta con lo compartido al final. Sólo viaja la
     * descripción; el resto lo rellena el repositorio desde la caché (el PUT de Deck es un
     * reemplazo total, CARD-PUT-001).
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
