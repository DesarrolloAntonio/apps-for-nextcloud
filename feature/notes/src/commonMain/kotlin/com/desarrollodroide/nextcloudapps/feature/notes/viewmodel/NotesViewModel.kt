package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.sync.RefusedNoteChange
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ResolveNoteConflictUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.isDraftBlank
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.model.notes.NoteTitle
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class NotesViewModel(
    private val getNotesUseCase: GetNotesUseCase,
    private val manageNotesUseCase: ManageNotesUseCase,
    private val syncNotesUseCase: SyncNotesUseCase,
    private val resolveNoteConflictUseCase: ResolveNoteConflictUseCase,
    private val sessionUseCase: SessionUseCase,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val logger = Logger.withTag("NotesViewModel")

    /**
     * Serializes the editor operations: save, autosave and switching notes. It is never held during a request: saving
     * writes on the device and the upload goes apart, so another note can be opened at once.
     */
    private val editorMutex = Mutex()

    /** Autosave after inactivity. It is rescheduled with every keystroke. */
    private var autosaveJob: Job? = null

    /**
     * The list style is seeded **up front**, without waiting for the flow to emit: `getNotesListStyle()` is a
     * `StateFlow` born with the value read from disk, so `.value` is correct from the first instant.
     *
     * It chooses the root view. Starting on the default `COMPACT` would show the Compact screen for one frame to
     * whoever has *Sidebar* saved, and since each style has its own buttons, the navigation bar of the iPhone would
     * animate the change.
     */
    private val _uiState = MutableStateFlow(
        NotesUiState(listStyle = settingsRepository.getNotesListStyle().value)
    )
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    /** It resolves the session and then starts the first load, which is [loadNotesJob] from there on. */
    private var firstLoadJob: Job? = null
    private var loadNotesJob: Job? = null
    private var observeJob: Job? = null
    private var pendingCountJob: Job? = null
    private var pendingIdsJob: Job? = null
    private var conflictsJob: Job? = null

    /**
     * What the editor started from, or has saved since. Null for a new note that has not been saved yet.
     *
     * "Are there changes?" is answered against this and not against the row in Room: a newer version that arrives from
     * the server would turn the old text of the editor into a "change", and it would be uploaded on top.
     */
    private var savedDraft: NoteDraft? = null

    private fun NotesUiState.draft() = NoteDraft(editTitle, editContent, editCategory)

    private fun Note.draft() = NoteDraft(title, content, category)

    private fun NotesUiState.withDraft(draft: NoteDraft) =
        copy(editTitle = draft.title, editContent = draft.content, editCategory = draft.category)

    private fun NotesUiState.withTextFromOutside(draft: NoteDraft) =
        withDraft(draft).copy(editorTextVersion = editorTextVersion + 1)

    private fun NotesUiState.withoutEditor() =
        copy(isEditing = false, editingNoteId = null).withDraft(NoteDraft("", "", ""))

    /** Serializes the session resolution: [init] and an early pull-to-refresh may both ask for it at
     *  the same time, and without this each one would register its own set of Room observers. */
    private val accountMutex = Mutex()

    init {
        observeListStyle()
        observeRefusedChanges()
        loadCurrentAccount()
    }

    /** Reflect the persisted phone list style (Compact/Sidebar) into the UI state. */
    private fun observeListStyle() {
        viewModelScope.launch {
            settingsRepository.getNotesListStyle().collect { style ->
                _uiState.update { it.copy(listStyle = style) }
            }
        }
    }

    /** What the server did not accept is already undone in the list, so the user has to know why. */
    private fun observeRefusedChanges() {
        viewModelScope.launch {
            syncNotesUseCase.refusedChanges.filter { it.isNotEmpty() }.collect { refused ->
                _uiState.update { it.copy(snackbarMessage = UiText.Lines(refused.map { change -> change.message() })) }
                syncNotesUseCase.refusedChangesShown(refused)
            }
        }
    }

    private fun RefusedNoteChange.message(): UiText = when (kind) {
        RefusedNoteChange.Kind.EDIT -> UiMessage.NOTE_READ_ONLY.text()
        RefusedNoteChange.Kind.EDIT_KEPT_IN_COPY -> UiMessage.NOTE_KEPT_IN_COPY.text(title)
        RefusedNoteChange.Kind.DELETE -> UiMessage.NOTE_DELETE_REFUSED.text(title)
    }

    /**
     * The saved style, **without waiting for any flow**, for the `init` of the Swift wrapper: it builds its first
     * `NotesUiState` by hand and has to start on the right screen (see [_uiState]).
     *
     * It is a method because without SKIE a Kotlin `StateFlow` reaches Swift as a protocol whose `value` is not
     * typed. One that returns an exported enum crosses without surprises.
     */
    fun currentListStyle(): NotesListStyle = _uiState.value.listStyle

    /** Persist the phone list style; the observer above updates the UI state. */
    fun setNotesListStyle(style: NotesListStyle) {
        viewModelScope.launch { settingsRepository.setNotesListStyle(style) }
    }

    private fun loadCurrentAccount() {
        // Set loading immediately so the UI shows a spinner instead of the empty
        // state while Room emits its first (possibly empty) snapshot and the
        // network sync hasn't started yet.
        _uiState.update { it.copy(isLoading = true) }
        firstLoadJob = viewModelScope.launch {
            if (ensureAccount() == null) {
                _uiState.update { it.copy(isLoading = false, error = UiMessage.NOT_SIGNED_IN.text()) }
            } else {
                syncFromNetwork()
            }
        }
    }

    /**
     * The active account, resolving it if it is not known yet, and starting the Room observers the first time.
     *
     * [init] is not the only one that needs it: a pull-to-refresh right after opening can arrive before the session
     * is resolved, and with no account it would do nothing.
     */
    private suspend fun ensureAccount(): NextcloudAccount? = accountMutex.withLock {
        currentAccount?.let { return@withLock it }
        val account = sessionUseCase.getCurrentSession() ?: return@withLock null
        currentAccount = account
        // 1. Start observing Room (SOT) - reactive updates
        observeNotesFromRoom(account)
        // 2. Observe offline-first sync state (pending + conflicts)
        observeSyncCounts(account)
        account
    }

    private fun observeNotesFromRoom(account: NextcloudAccount) {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            getNotesUseCase.observeNotes(account).collect { cachedNotes ->
                logger.d { "Room emitted ${cachedNotes.size} notes" }
                val categories = cachedNotes.map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                _uiState.update {
                    it.copy(
                        allNotes = cachedNotes,
                        categories = categories,
                        selectedNote = it.selectedNote?.let { selected -> cachedNotes.follow(selected.id) ?: selected }
                    )
                }
                followOpenNote(cachedNotes)
                applyFilters()
            }
        }
    }

    /** The note called [noteId] as it is now, or null if it is not there any more. For what is open over the list. */
    fun currentNote(noteId: Int): Note? = _uiState.value.allNotes.follow(noteId)

    /** The note called [noteId], also if it has another id since it was uploaded. */
    private fun List<Note>.follow(noteId: Int): Note? = find { it.id == noteId }
        ?: manageNotesUseCase.uploadedNoteId(noteId)?.let { id -> find { it.id == id } }

    /**
     * Keeps the editor on the note it has open when the note changes underneath: it gets its real id once uploaded, a
     * newer text arrives from the server or from the share sheet, or it is deleted elsewhere.
     *
     * What is typed and not saved is never touched. With it, a newer text becomes a conflict when saving, and a
     * deleted note is created again.
     */
    private fun followOpenNote(notes: List<Note>) {
        val state = _uiState.value
        val openedId = state.editingNoteId ?: return
        if (!state.isEditing) return
        val note = notes.follow(openedId)
        val id = note?.id ?: manageNotesUseCase.uploadedNoteId(openedId) ?: openedId
        if (note == null) {
            // A temporary id is about to get its real one.
            if (id > 0 && !state.hasUnsavedChanges()) closeEditorOfDeletedNote(id)
            return
        }
        val saved = savedDraft
        // The title stays as it was written while editing: the one the server makes of it ("New note (2)" for none,
        // without the space that has just been typed at the end) would have to be erased to go on.
        val current = note.draft().let {
            val asWritten = saved != null && NoteTitle.comesFrom(it.title, written = saved.title)
            if (asWritten) it.copy(title = saved.title) else it
        }
        val newer = current.takeIf { !state.hasUnsavedChanges() && it != saved }
        if (newer == null) {
            _uiState.update { it.copy(editingNoteId = id) }
        } else {
            savedDraft = newer
            _uiState.update { it.copy(editingNoteId = id).withTextFromOutside(newer) }
        }
    }

    private fun closeEditorOfDeletedNote(noteId: Int) {
        autosaveJob?.cancel()
        savedDraft = null
        _uiState.update {
            it.withoutEditor().copy(
                selectedNote = if (it.selectedNote?.id == noteId) null else it.selectedNote,
                snackbarMessage = UiMessage.NOTE_DELETED_ON_SERVER.text()
            )
        }
    }

    private fun observeSyncCounts(account: NextcloudAccount) {
        // Cancel before re-registering, like observeNotesFromRoom: if it is ever called again with
        // another account, two live collectors on the same state overwrite each other.
        pendingCountJob?.cancel()
        pendingCountJob = viewModelScope.launch {
            syncNotesUseCase.observePendingSyncCount(account).collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
        }
        pendingIdsJob?.cancel()
        pendingIdsJob = viewModelScope.launch {
            syncNotesUseCase.observePendingNoteIds(account).collect { ids ->
                _uiState.update { it.copy(pendingNoteIds = ids) }
            }
        }
        conflictsJob?.cancel()
        conflictsJob = viewModelScope.launch {
            resolveNoteConflictUseCase.observeConflicts(account).collect { conflicts ->
                _uiState.update { it.copy(conflicts = conflicts, conflictCount = conflicts.size) }
            }
        }
    }

    /** Resolves a deferred 412 conflict on a note with the option chosen in the tray. */
    fun resolveConflict(noteId: Int, resolution: NoteConflictResolution) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(resolvingConflictId = noteId, resolveConflictError = null) }
            // "Mine" is also what has just been typed.
            if (_uiState.value.editingNoteId == noteId) {
                autosaveJob?.cancel()
                editorMutex.withLock { saveDraftIfDirty() }
            }
            resolveNoteConflictUseCase(account, noteId, resolution).onFailure { error ->
                logger.e(error) { "Failed to resolve conflict for note $noteId" }
                val message = errorMessage(error, UiMessage.CONFLICT_NOT_RESOLVED, isConflictResolution = true)
                // In both places: the snackbar for when the tray is already closed, and the own field to draw it
                // INSIDE the sheet, which is where the user is looking.
                _uiState.update { it.copy(snackbarMessage = message, resolveConflictError = message) }
            }
            // If it went well, the conflict disappears from the list by itself.
            _uiState.update { it.copy(resolvingConflictId = null) }
            // Keeping both leaves the copy in the queue.
            upload()
        }
    }

    fun loadNotes() {
        syncFromNetwork(isRefresh = false)
    }

    /**
     * The screen opens. Where this ViewModel outlives the screen (iOS), `init` only loads the first time, and what
     * changed on the server since then would not show up until a pull-to-refresh.
     */
    fun onScreenOpened() {
        if (firstLoadJob?.isActive == true || loadNotesJob?.isActive == true) return
        loadNotes()
    }

    /** Pull-to-refresh entry point: drives [NotesUiState.isRefreshing] instead of
     *  [NotesUiState.isLoading], so the pull spinner (not the full-screen loader) shows. */
    fun refresh() {
        syncFromNetwork(isRefresh = true)
    }

    private fun syncFromNetwork(isRefresh: Boolean = false) {
        loadNotesJob?.cancel()
        loadNotesJob = viewModelScope.launch {
            _uiState.update {
                if (isRefresh) it.copy(isRefreshing = true, error = null)
                else it.copy(isLoading = true, error = null)
            }

            val account = ensureAccount() ?: run {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (it.allNotes.isEmpty()) UiMessage.NOT_SIGNED_IN.text() else it.error,
                        snackbarMessage = if (it.allNotes.isEmpty()) it.snackbarMessage
                            else UiMessage.NOT_SIGNED_IN.text()
                    )
                }
                return@launch
            }

            // Offline-first: drain any queued create/update/delete first so the server has our
            // local changes before we read back the merged state.
            syncNotesUseCase.push(account)

            getNotesUseCase(account = account).onSuccess {
                // Room observer will pick up the cached data automatically
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            }.onFailure { error ->
                val hasCachedData = _uiState.value.allNotes.isNotEmpty()
                if (hasCachedData) {
                    logger.d { "Network failed, showing cached notes" }
                } else {
                    logger.e(error) { "Failed to load notes" }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (hasCachedData) null
                            else error.uiText(UiMessage.NOTES_NOT_LOADED),
                        // Keeping the cache is fine; saying nothing about it is not. It warns without covering the
                        // cached content, which is what the user still wants to read, like the other sections.
                        snackbarMessage = if (hasCachedData) {
                            UiMessage.SHOWING_SAVED_NOTES.text()
                        } else {
                            it.snackbarMessage
                        }
                    )
                }
            }
        }
    }

    private fun applyFilters() {
        val state = _uiState.value
        var filtered = state.allNotes

        // selectedCategory: null = all notes, "" = uncategorized (notes with no
        // category), any other value = that exact category.
        when (state.selectedCategory) {
            null -> { /* all notes */ }
            "" -> filtered = filtered.filter { it.category.isBlank() }
            else -> filtered = filtered.filter { it.category == state.selectedCategory }
        }
        if (state.showFavoritesOnly) {
            filtered = filtered.filter { it.favorite }
        }
        if (state.searchQuery.isNotBlank()) {
            val query = state.searchQuery.lowercase()
            filtered = filtered.filter { note ->
                note.title.lowercase().contains(query) ||
                    note.content.lowercase().contains(query) ||
                    note.category.lowercase().contains(query)
            }
        }

        val sorted = when (state.sortBy) {
            NoteSortBy.LAST_MODIFIED -> filtered.sortedByDescending { it.modified }
            NoteSortBy.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            NoteSortBy.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
        }
        _uiState.update { it.copy(notes = sorted) }
    }

    fun updateSortBy(sortBy: NoteSortBy) {
        _uiState.update { it.copy(sortBy = sortBy) }
        applyFilters()
    }

    fun updateViewMode(viewMode: NoteViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }

    /**
     * Without an open editor it is the reading selection. With it (on the iPad the columns are alive at the same
     * time), the editor moves to the new note, saving the one it had.
     */
    fun selectNote(note: Note?) {
        val editing = _uiState.value.isEditing
        when {
            !editing -> {
                _uiState.update { it.copy(selectedNote = note) }
                // Reading offers to edit, so whether it can be written has to be known here too.
                note?.let { refreshFromServer(it.id) }
            }
            note != null -> startEditing(note)
            else -> closeEditor { it.copy(selectedNote = null) }
        }
    }

    fun selectCategory(category: String?) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                showFavoritesOnly = false,
                selectedNote = null
            )
        }
        applyFilters()
    }

    fun toggleFavoritesFilter() = showFavorites(!_uiState.value.showFavoritesOnly)

    fun showFavorites(only: Boolean) {
        _uiState.update { it.copy(showFavoritesOnly = only, selectedCategory = null, selectedNote = null) }
        applyFilters()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    /** Does the editor have something that is not saved? An empty new note does not: the server rejects it. */
    private fun NotesUiState.hasUnsavedChanges(): Boolean {
        if (!isEditing) return false
        return savedDraft?.let { it != draft() } ?: !isDraftBlank
    }

    /**
     * Saves what is in the editor on the device, if there is something. Every way out of a note goes through here:
     * nobody reads "back" or tapping another note as "discard what I typed". Under [editorMutex].
     */
    private suspend fun saveDraftIfDirty(): Result<Note?> {
        val state = _uiState.value
        if (!state.hasUnsavedChanges()) return Result.success(null)
        val account = currentAccount ?: return Result.failure(NotPossibleException(UiMessage.NOT_SIGNED_IN))
        val draft = state.draft()
        // It only writes on the device, but leaving the screen cancels this scope and it cannot stop halfway.
        return withContext(NonCancellable) {
            manageNotesUseCase.saveDraft(
                account = account,
                noteId = state.editingNoteId,
                draft = draft,
                opened = savedDraft
            ).onSuccess { saved ->
                savedDraft = draft
                // A new note has its id from here on, or the next save would create another one.
                _uiState.update {
                    if (it.isEditing && it.editingNoteId == state.editingNoteId) it.copy(editingNoteId = saved.id)
                    else it
                }
            }
        }
    }

    /** Opens the editor on [note], or on a new one if it is null, saving the one it had. */
    private fun moveEditor(note: Note?) {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                saveDraftIfDirty().onFailure { reportSaveFailure(it) }
                savedDraft = note?.draft()
                _uiState.update {
                    // The identity of what is being edited is fixed HERE and is not deduced from selectedNote, which
                    // changes with the selection of the list.
                    it.copy(
                        isEditing = true,
                        editorSession = it.editorSession + 1,
                        editingNoteId = note?.id,
                        selectedNote = note
                    ).withTextFromOutside(note?.draft() ?: NoteDraft("", "", it.selectedCategory.orEmpty()))
                }
            }
            upload()
        }
    }

    fun startEditing(note: Note) {
        // Re-entering the SAME note must not overwrite what is being typed.
        if (_uiState.value.isEditing && _uiState.value.editingNoteId == note.id) {
            _uiState.update { it.copy(selectedNote = note) }
            return
        }
        moveEditor(note)
        refreshFromServer(note.id)
    }

    /**
     * The row may be old (the list is still syncing), and only the detail says whether the note can be written. What
     * arrives goes through Room: to the editor with [followOpenNote], and to the note that is being read.
     */
    private fun refreshFromServer(noteId: Int) {
        val account = currentAccount ?: return
        if (noteId <= 0) return
        viewModelScope.launch { getNotesUseCase.getNote(account, noteId) }
    }

    fun startNewNote() = moveEditor(note = null)

    fun updateEditTitle(title: String) {
        _uiState.update { it.copy(editTitle = title) }
        scheduleAutosave()
    }

    fun updateEditContent(content: String) {
        _uiState.update { it.copy(editContent = content) }
        scheduleAutosave()
    }

    fun updateEditCategory(category: String) {
        _uiState.update { it.copy(editCategory = category) }
        scheduleAutosave()
    }

    /**
     * Autosave after [AUTOSAVE_DEBOUNCE_MS] without typing: the system can kill the app at any moment, and what is
     * only in memory would be lost. If it fails it stays quiet, so as not to interrupt whoever is typing: the next
     * save tries again and does report it.
     */
    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            editorMutex.withLock { saveDraftIfDirty() }
                // Apart from this job, which the next key cancels.
                .onSuccess { viewModelScope.launch { upload() } }
                .onFailure { logger.w(it) { "Autosave failed; the draft stays in the editor" } }
        }
    }

    /** Leaving the editor: it saves, it does not discard. */
    fun closeEditorSaving() = closeEditor()

    private fun closeEditor(then: (NotesUiState) -> NotesUiState = { it }) {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                saveDraftIfDirty().onFailure { reportSaveFailure(it) }
                savedDraft = null
                _uiState.update { then(it.withoutEditor()) }
            }
            upload()
        }
    }

    /** The button: the same as leaving, but if it cannot be saved the editor stays open with the text. */
    fun saveNote() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            val noteId = _uiState.value.editingNoteId
            val saved = editorMutex.withLock {
                saveDraftIfDirty().onSuccess { saved ->
                    savedDraft = null
                    _uiState.update {
                        it.withoutEditor().copy(
                            // With nothing left to save, it may still be a new note that the autosave has written.
                            selectedNote = saved ?: it.selectedNote
                                ?: it.allNotes.find { note -> note.id == it.editingNoteId },
                            snackbarMessage = when {
                                saved == null -> it.snackbarMessage
                                noteId != null -> UiMessage.NOTE_UPDATED.text()
                                else -> UiMessage.NOTE_CREATED.text()
                            }
                        )
                    }
                }.onFailure { reportSaveFailure(it) }.getOrNull()
            } ?: return@launch
            upload()
            reportConflictOnSave(saved.id)
        }
    }

    private fun reportSaveFailure(error: Throwable) {
        logger.w(error) { "Could not save the draft" }
        _uiState.update { it.copy(snackbarMessage = errorMessage(error, UiMessage.NOTE_NOT_SAVED)) }
    }

    /** The note was saved on the device and the upload found that it also changed on the server. */
    private suspend fun reportConflictOnSave(savedId: Int) {
        val account = currentAccount ?: return
        val id = manageNotesUseCase.uploadedNoteId(savedId) ?: savedId
        if (resolveNoteConflictUseCase.observeConflicts(account).first().any { it.note.id == id }) {
            _uiState.update { it.copy(snackbarMessage = UiMessage.NOTE_SAVED_IN_CONFLICT.text()) }
        }
    }

    /** Uploads whatever is in the queue, without reloading the list. What cannot go up now stays queued. */
    private suspend fun upload() {
        val account = currentAccount ?: return
        syncNotesUseCase.push(account).onFailure { logger.d(it) { "Could not upload right now; it stays in the queue" } }
    }

    fun deleteNote(noteId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            editorMutex.withLock {
                _uiState.update { it.copy(isLoading = true, showDeleteDialog = false) }
                // Only if it is the one that is open: on a tablet another one can be deleted from the list.
                if (_uiState.value.editingNoteId == noteId) {
                    autosaveJob?.cancel()
                    savedDraft = null
                    _uiState.update { it.withoutEditor() }
                }
            }
            // It hides the note at once and Room takes it off the list.
            manageNotesUseCase.deleteNote(account, noteId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            selectedNote = if (it.selectedNote?.id == noteId) null else it.selectedNote,
                            isLoading = false,
                            snackbarMessage = UiMessage.NOTE_DELETED.text()
                        )
                    }
                }
                .onFailure { error ->
                    logger.e(error) { "Failed to delete note" }
                    _uiState.update {
                        it.copy(isLoading = false, snackbarMessage = errorMessage(error, UiMessage.NOTE_NOT_DELETED))
                    }
                }
            upload()
        }
    }

    /**
     * A message that can be read, not the exception's: `HttpException` carries the client's raw text ("Failed to
     * update note 3413: 423 Locked").
     *
     * A 423 is a transient lock of the file on the server, and the repository already retries it. If it still gets
     * here, it has to be said in plain words, making clear that the change has not been lost.
     */
    private fun errorMessage(
        error: Throwable,
        fallback: UiMessage,
        isConflictResolution: Boolean = false
    ): UiText {
        // Only the codes the user cannot understand are translated. For everything else the original message is kept:
        // saying "could not delete" and swallowing the reason the server gave would be worse.
        return when ((error as? HttpException)?.statusCode) {
            // Mind the nuance: on a normal save the note stays PENDING_UPDATE and the
            // SyncManager retries it by itself, so "it will sync" is true. When **resolving a
            // conflict** it is not: the note stays in CONFLICT and nobody retries it, so the user has
            // to be asked to try again. Promising it will sync would be lying.
            423 -> if (isConflictResolution) {
                UiMessage.NOTE_LOCKED_IN_CONFLICT.text()
            } else {
                UiMessage.NOTE_LOCKED.text()
            }
            412 -> UiMessage.NOTE_CHANGED_ON_SERVER.text()
            // No permission to write that file (a note shared with you as read-only, for example). Retrying will
            // never help, so it is said as it is.
            403 -> UiMessage.NOTE_READ_ONLY.text()
            else -> error.uiText(fallback)
        }
    }

    fun toggleFavorite(note: Note) = changeNote { account -> manageNotesUseCase.toggleFavorite(account, note) }

    /** From the list, without opening the note. */
    fun setCategory(note: Note, category: String) = changeNote { account ->
        manageNotesUseCase.setCategory(account, note.id, category)
    }

    /** A change of one field. Under [editorMutex] because saving writes the whole row: two at once lose one. */
    private fun changeNote(change: suspend (NextcloudAccount) -> Result<Note>) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            editorMutex.withLock {
                change(account)
                    .onSuccess { updated ->
                        _uiState.update { if (it.selectedNote?.id == updated.id) it.copy(selectedNote = updated) else it }
                    }
                    .onFailure { error ->
                        logger.e(error) { "Failed to change the note" }
                        _uiState.update { it.copy(snackbarMessage = errorMessage(error, UiMessage.NOTE_NOT_UPDATED)) }
                    }
            }
            upload()
        }
    }

    fun showDeleteDialog(show: Boolean) {
        _uiState.update { it.copy(showDeleteDialog = show) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    /** The error has been read. Where it is an alert, every later change of state would bring it back. */
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        /**
         * Pause in typing that triggers the autosave. 2 s is what Nextcloud Notes and
         * Google Keep use: short enough that a process death loses at most one
         * sentence, long enough not to write to disk on every keystroke.
         */
        private const val AUTOSAVE_DEBOUNCE_MS = 2_000L
    }

}
