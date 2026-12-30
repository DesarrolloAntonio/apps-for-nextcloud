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
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "No category": in Nextcloud Notes it is the empty string. */
const val NO_CATEGORY = ""

/** A note in the "Add to note" list. */
data class ShareNoteOption(val id: Int, val title: String)

/** State of the "Save to Notes" sheet. */
sealed interface ShareNoteState {
    data object Loading : ShareNoteState
    data object NotSignedIn : ShareNoteState
    data object NothingToSave : ShareNoteState

    data class Ready(
        val title: String,
        val content: String,
        val categories: List<String>,
        val selectedCategory: String,
        /** "Add to note": what is shared goes at the end of [selectedNoteId]. */
        val appending: Boolean = false,
        /** The notes of the chosen category that match [query], most recent first. */
        val notes: List<ShareNoteOption> = emptyList(),
        val selectedNoteId: Int? = null,
        val query: String = "",
        val isSaving: Boolean = false,
        val error: UiText? = null
    ) : ShareNoteState

    /**
     * `pending` = offline: it will be uploaded when the app syncs again. `noteTitle` only in "Add to
     * note": the note it was added to.
     */
    data class Saved(val category: String, val pending: Boolean, val noteTitle: String? = null) : ShareNoteState
}

/**
 * Saves as a note what is shared from another app (a Chrome link, a selected text), choosing the category first.
 * Android only; see `ShareBookmarkViewModel`.
 *
 * The categories come from the notes already on the device: no network is needed to show the sheet, and the note is
 * created locally and, offline, stays pending like any other.
 *
 * With "Add to note" nothing is created: what is shared is appended to the end of a note that already exists (like
 * "Append to note" in the official Notes app).
 *
 * @param lastCategory the category from last time, or the one from the Direct Share shortcut.
 * @param fetchTitle see `ShareCardViewModel`.
 * @param isOnline see `ShareCardViewModel`.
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

    /** All the notes in the cache; the "Add to note" list is filtered from here. */
    private var allNotes: List<Note> = emptyList()

    /** Whether the user has already touched the title: the one that arrives from the web does not overwrite it. */
    private var titleEdited = false

    /** Whether the user has already chosen a category: from then on the last-time one does not overwrite it. */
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
                    // Saved: the new note makes Room emit again, and going back to Ready would cancel the closing of
                    // the sheet.
                    is ShareNoteState.Saved -> current
                    // Until the user chooses, the last-time category is tried again: Room can start empty, and the
                    // notes (with their category) arrive later.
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

    /** The notes of the category and the search, keeping the selected one if it is still in the list. */
    private fun ShareNoteState.Ready.withNotes(): ShareNoteState.Ready {
        val words = query.trim().lowercase()
        val notes = allNotes
            .filter { it.category == selectedCategory }
            .filter { words.isEmpty() || it.title.lowercase().contains(words) }
            .sortedByDescending { it.modified }
            .map { ShareNoteOption(it.id, it.title) }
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
                // Negative temporary id = still in the queue, not uploaded.
                _state.value = ShareNoteState.Saved(ready.selectedCategory, pending = note.id < 0)
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.uiText(UiMessage.NOTE_NOT_SAVED)) }
            }
        }
    }

    /**
     * "Add to note". It starts from the server text if there is a network (the cache may lack the
     * latest thing written from the web) and otherwise from the cache one; the repository leaves
     * the edit pending like any other.
     */
    private fun appendToNote(ready: ShareNoteState.Ready, session: NextcloudAccount) {
        val noteId = ready.selectedNoteId ?: return
        val cached = allNotes.firstOrNull { it.id == noteId } ?: return
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val server = if (noteId > 0) getNotes.getNote(session, noteId).getOrNull() else null
            // The cache is looked at again: the editor may have saved something while the server did not answer.
            val current = server ?: getNotes.observeNotes(session).first().firstOrNull { it.id == noteId } ?: cached
            manageNotes.updateNote(
                account = session,
                noteId = noteId,
                content = appendSharedText(current.content, ready.content)
            ).onSuccess {
                rememberCategory(ready.selectedCategory)
                _state.value = ShareNoteState.Saved(
                    category = ready.selectedCategory,
                    pending = noteId < 0 || !isOnline(),
                    noteTitle = cached.title
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.uiText(UiMessage.NOTE_NOT_UPDATED)) }
            }
        }
    }

    private fun updateReady(block: (ShareNoteState.Ready) -> ShareNoteState.Ready) {
        _state.update { current -> if (current is ShareNoteState.Ready) block(current) else current }
    }
}
