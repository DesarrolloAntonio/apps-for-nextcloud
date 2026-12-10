package com.desarrollodroide.nextcloudapps.feature.notes.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.appendSharedText
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** «Sin categoría»: en Nextcloud Notes es la cadena vacía. */
const val NO_CATEGORY = ""

/** Una nota de la lista de «Add to note». */
data class ShareNoteOption(val id: Int, val title: String)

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
        /** «Add to note»: lo compartido va al final de [selectedNoteId]. */
        val appending: Boolean = false,
        /** Las notas de la categoría elegida que casan con [query], la más reciente primero. */
        val notes: List<ShareNoteOption> = emptyList(),
        val selectedNoteId: Int? = null,
        val query: String = "",
        val isSaving: Boolean = false,
        val error: String? = null
    ) : ShareNoteState

    /**
     * `pending` = sin red: se subirá cuando la app vuelva a sincronizar. `noteTitle` sólo en «Add to
     * note»: la nota a la que se ha añadido.
     */
    data class Saved(val category: String, val pending: Boolean, val noteTitle: String? = null) : ShareNoteState
}

/**
 * Guarda como nota lo que se comparte desde otra app (un enlace de Chrome, un texto seleccionado),
 * eligiendo antes la categoría. Sólo Android; ver `ShareBookmarkViewModel`.
 *
 * Las categorías salen de las notas que ya hay en el dispositivo: no hace falta red para enseñar la
 * hoja, y la nota se crea en local y, sin red, queda pendiente como cualquier otra.
 *
 * Con «Add to note» no se crea nada: lo compartido se añade al final de una nota que ya existe
 * (como «Append to note» de la app oficial de Notes).
 *
 * @param lastCategory la categoría de la última vez, o la del atajo de Direct Share.
 * @param fetchTitle ver `ShareCardViewModel`.
 * @param isOnline ver `ShareCardViewModel`.
 */
class ShareNoteViewModel(
    private val shared: SharedText?,
    private val sessionUseCase: SessionUseCase,
    private val getNotes: GetNotesUseCase,
    private val manageNotes: ManageNotesUseCase,
    private val lastCategory: String?,
    private val rememberCategory: (String) -> Unit,
    private val fetchTitle: (suspend (String) -> String?)? = null,
    private val isOnline: () -> Boolean = { true }
) : ViewModel() {

    private val _state = MutableStateFlow<ShareNoteState>(ShareNoteState.Loading)
    val state: StateFlow<ShareNoteState> = _state.asStateFlow()

    private var account: NextcloudAccount? = null

    /** Todas las notas de la caché; la lista de «Add to note» se filtra de aquí. */
    private var allNotes: List<Note> = emptyList()

    /** Si el usuario ya ha tocado el título: el que llegue de la web no lo pisa. */
    private var titleEdited = false

    /** Si el usuario ya ha elegido categoría: desde ese momento la de la última vez no la pisa. */
    private var categoryPicked = false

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

        fetchTitleIfOnlyUrl(content)
        getNotes.observeNotes(session).collect { notes ->
            allNotes = notes
            val categories = notes.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
            _state.update { current ->
                when (current) {
                    // Guardada: la nota nueva hace que Room emita otra vez, y volver a Ready aquí
                    // cancelaba el cierre de la hoja, que se quedaba abierta con todo por hacer
                    // (medido en el emulador el 2026-10-18).
                    is ShareNoteState.Saved -> current
                    // Hasta que el usuario elige se vuelve a intentar la de la última vez: si Room
                    // arranca vacío, las notas (y su categoría) llegan después y antes se quedaba
                    // «sin categoría» (2026-12-09).
                    is ShareNoteState.Ready -> current.copy(
                        categories = categories,
                        selectedCategory = if (categoryPicked) current.selectedCategory
                        else lastCategory?.takeIf { it in categories } ?: current.selectedCategory
                    )
                    else -> ShareNoteState.Ready(
                        title = content.suggestedTitle(),
                        content = content.text,
                        categories = categories,
                        selectedCategory = lastCategory?.takeIf { it in categories } ?: NO_CATEGORY
                    )
                }.let { if (it is ShareNoteState.Ready) it.withNotes() else it }
            }
        }
    }

    private fun fetchTitleIfOnlyUrl(content: SharedText) {
        val fetch = fetchTitle ?: return
        val url = content.url ?: return
        if (content.subject != null || content.textWithoutUrl.isNotEmpty()) return
        viewModelScope.launch {
            val title = fetch(url) ?: return@launch
            if (!titleEdited) updateReady { it.copy(title = title) }
        }
    }

    /** Las notas de la categoría y la búsqueda, conservando la marcada si sigue en la lista. */
    private fun ShareNoteState.Ready.withNotes(): ShareNoteState.Ready {
        val words = query.trim().lowercase()
        val notes = allNotes
            .filter { it.category == selectedCategory }
            .filter { words.isEmpty() || it.title.lowercase().contains(words) }
            .sortedByDescending { it.modified }
            .map { ShareNoteOption(it.id, it.title.ifBlank { "Untitled" }) }
        return copy(
            notes = notes,
            selectedNoteId = selectedNoteId?.takeIf { id -> notes.any { it.id == id } } ?: notes.firstOrNull()?.id
        )
    }

    fun onTitleChange(title: String) {
        titleEdited = true
        updateReady { it.copy(title = title, error = null) }
    }

    fun onAppendingChange(appending: Boolean) = updateReady { it.copy(appending = appending, error = null) }

    fun onQueryChange(query: String) = updateReady { it.copy(query = query).withNotes() }

    fun onNoteSelected(noteId: Int) = updateReady { it.copy(selectedNoteId = noteId, error = null) }

    fun onContentChange(content: String) = updateReady { it.copy(content = content, error = null) }

    fun onCategorySelected(category: String) = updateReady {
        categoryPicked = true
        it.copy(selectedCategory = category, selectedNoteId = null, error = null).withNotes()
    }

    fun save() {
        val ready = _state.value as? ShareNoteState.Ready ?: return
        val session = account ?: return
        if (ready.isSaving) return
        if (ready.appending) {
            appendToNote(ready, session)
            return
        }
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

    /**
     * «Add to note». Se parte del texto del servidor si hay red —en la caché puede faltar lo último
     * que se escribió desde la web— y si no, del de la caché; el repositorio deja la edición
     * pendiente como cualquier otra.
     */
    private fun appendToNote(ready: ShareNoteState.Ready, session: NextcloudAccount) {
        val noteId = ready.selectedNoteId ?: return
        val cached = allNotes.firstOrNull { it.id == noteId } ?: return
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val current = if (noteId > 0) getNotes.getNote(session, noteId).getOrNull() ?: cached else cached
            manageNotes.updateNote(
                account = session,
                noteId = noteId,
                content = appendSharedText(current.content, ready.content)
            ).onSuccess {
                rememberCategory(ready.selectedCategory)
                _state.value = ShareNoteState.Saved(
                    category = ready.selectedCategory,
                    pending = noteId < 0 || !isOnline(),
                    noteTitle = cached.title.ifBlank { "Untitled" }
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.message ?: "Couldn't update the note") }
            }
        }
    }

    private fun updateReady(block: (ShareNoteState.Ready) -> ShareNoteState.Ready) {
        _state.update { current -> if (current is ShareNoteState.Ready) block(current) else current }
    }
}
