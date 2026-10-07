package com.desarrollodroide.nextcloudapps.feature.notes.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** «Sin categoría»: en Nextcloud Notes es la cadena vacía. */
const val NO_CATEGORY = ""

/** Estado de la hoja «Save to Notes». */
sealed interface ShareNoteState {
    data object Loading : ShareNoteState
    data object NotSignedIn : ShareNoteState
    data object NothingToSave : ShareNoteState

    data class Ready(
        val title: String,
        val content: String,
        val categories: List<String>,
        val selectedCategory: String,
        val isSaving: Boolean = false,
        val error: String? = null
    ) : ShareNoteState

    /** `pending` = sin red: se subirá cuando la app vuelva a sincronizar. */
    data class Saved(val category: String, val pending: Boolean) : ShareNoteState
}

/**
 * Guarda como nota lo que se comparte desde otra app (un enlace de Chrome, un texto seleccionado),
 * eligiendo antes la categoría. Sólo Android; ver `ShareBookmarkViewModel`.
 *
 * Las categorías salen de las notas que ya hay en el dispositivo: no hace falta red para enseñar la
 * hoja, y la nota se crea en local y, sin red, queda pendiente como cualquier otra.
 */
class ShareNoteViewModel(
    private val shared: SharedText?,
    private val sessionUseCase: SessionUseCase,
    private val getNotes: GetNotesUseCase,
    private val manageNotes: ManageNotesUseCase,
    private val lastCategory: String?,
    private val rememberCategory: (String) -> Unit
) : ViewModel() {

    private val _state = MutableStateFlow<ShareNoteState>(ShareNoteState.Loading)
    val state: StateFlow<ShareNoteState> = _state.asStateFlow()

    private var account: NextcloudAccount? = null

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val content = shared ?: run {
            _state.value = ShareNoteState.NothingToSave
            return
        }
        val session = sessionUseCase.getCurrentSession() ?: run {
            _state.value = ShareNoteState.NotSignedIn
            return
        }
        account = session

        getNotes.observeNotes(session).collect { notes ->
            val categories = notes.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
            _state.update { current ->
                when (current) {
                    is ShareNoteState.Ready -> current.copy(categories = categories)
                    else -> ShareNoteState.Ready(
                        title = content.suggestedTitle(),
                        content = content.text,
                        categories = categories,
                        selectedCategory = lastCategory?.takeIf { it in categories } ?: NO_CATEGORY
                    )
                }
            }
        }
    }

    fun onTitleChange(title: String) = updateReady { it.copy(title = title, error = null) }

    fun onContentChange(content: String) = updateReady { it.copy(content = content, error = null) }

    fun onCategorySelected(category: String) = updateReady { it.copy(selectedCategory = category, error = null) }

    fun save() {
        val ready = _state.value as? ShareNoteState.Ready ?: return
        val session = account ?: return
        if (ready.isSaving) return
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            manageNotes.createNote(
                account = session,
                title = ready.title.trim(),
                content = ready.content,
                category = ready.selectedCategory
            ).onSuccess { note ->
                rememberCategory(ready.selectedCategory)
                // Id temporal negativo = sigue en la cola, sin subir.
                _state.value = ShareNoteState.Saved(ready.selectedCategory, pending = note.id < 0)
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.message ?: "Couldn't save the note") }
            }
        }
    }

    private fun updateReady(block: (ShareNoteState.Ready) -> ShareNoteState.Ready) {
        _state.update { current -> if (current is ShareNoteState.Ready) block(current) else current }
    }
}
