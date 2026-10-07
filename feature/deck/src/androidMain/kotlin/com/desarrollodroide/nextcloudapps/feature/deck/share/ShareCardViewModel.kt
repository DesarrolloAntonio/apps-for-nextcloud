package com.desarrollodroide.nextcloudapps.feature.deck.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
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
        val isSaving: Boolean = false,
        val error: String? = null
    ) : ShareCardState

    /** `pending` = sin red: se subirá cuando la app vuelva a sincronizar. */
    data class Saved(val boardTitle: String?, val stackTitle: String?, val pending: Boolean) : ShareCardState
}

/**
 * Crea una tarjeta de Deck con lo que se comparte desde otra app, eligiendo tablero y lista. El
 * título sale del asunto o del texto y la descripción es lo compartido (el enlace, normalmente).
 * Sólo Android; ver `ShareBookmarkViewModel`.
 *
 * Sólo se ofrecen los tableros donde se puede editar: en uno de sólo lectura el servidor rechaza la
 * tarjeta.
 */
class ShareCardViewModel(
    private val shared: SharedText?,
    private val sessionUseCase: SessionUseCase,
    private val observeBoards: ObserveBoardsUseCase,
    private val manageCards: ManageCardsUseCase,
    private val lastBoardId: Int?,
    private val lastStackId: Int?,
    private val remember: (boardId: Int, stackId: Int) -> Unit
) : ViewModel() {

    private val _state = MutableStateFlow<ShareCardState>(ShareCardState.Loading)
    val state: StateFlow<ShareCardState> = _state.asStateFlow()

    private var account: NextcloudAccount? = null
    private var stacksJob: Job? = null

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
            if (boardId != null && boardId != previous) loadStacks(boardId, preferredStackId = lastStackId)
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
                val stacks = list.filter { it.deletedAt == 0 }
                    .sortedBy { it.order }
                    .map { ShareDeckOption(it.id, it.title) }
                updateReady { ready ->
                    if (ready.selectedBoardId != boardId) return@updateReady ready
                    val keep = ready.selectedStackId ?: preferredStackId
                    ready.copy(
                        stacks = stacks,
                        selectedStackId = keep?.takeIf { id -> stacks.any { it.id == id } } ?: stacks.firstOrNull()?.id
                    )
                }
            }
        }
    }

    fun onTitleChange(title: String) = updateReady { it.copy(title = title.take(255), error = null) }

    fun onDescriptionChange(description: String) = updateReady { it.copy(description = description, error = null) }

    fun onBoardSelected(boardId: Int) {
        val ready = _state.value as? ShareCardState.Ready ?: return
        if (ready.selectedBoardId == boardId) return
        updateReady { it.copy(selectedBoardId = boardId, stacks = emptyList(), selectedStackId = null, error = null) }
        loadStacks(boardId, preferredStackId = null)
    }

    fun onStackSelected(stackId: Int) = updateReady { it.copy(selectedStackId = stackId, error = null) }

    fun save() {
        val ready = _state.value as? ShareCardState.Ready ?: return
        val session = account ?: return
        val boardId = ready.selectedBoardId ?: return
        val stackId = ready.selectedStackId ?: return
        if (ready.isSaving) return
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

    private fun updateReady(block: (ShareCardState.Ready) -> ShareCardState.Ready) {
        _state.update { current -> if (current is ShareCardState.Ready) block(current) else current }
    }
}
