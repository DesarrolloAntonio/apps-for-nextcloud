package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ResolveNoteConflictUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotesViewModel(
    private val getNotesUseCase: GetNotesUseCase,
    private val manageNotesUseCase: ManageNotesUseCase,
    private val syncNotesUseCase: SyncNotesUseCase,
    private val resolveNoteConflictUseCase: ResolveNoteConflictUseCase,
    private val sessionUseCase: SessionUseCase,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val logger = Logger.withTag("NotesViewModel")

    /** Serializes the editor operations: save, autosave and switching notes. */
    private val editorMutex = Mutex()

    /** Autosave after inactivity. It is rescheduled with every keystroke. */
    private var autosaveJob: Job? = null

    /**
     * The list style is seeded **up front**, without waiting for the flow to emit.
     *
     * `getNotesListStyle()` is a `StateFlow` that is born with the value read from disk, so
     * `.value` is correct from the first instant. Starting on the default `COMPACT` and letting
     * the collector fix it one frame later had a very visible effect on the iPhone: whoever had
     * *Sidebar* saved saw **the Compact screen first** and then the switch to Sidebar. Since each
     * style has its own button bar, the navigation bar animated the width change: it stretched and
     * shrank when entering the section. Notes was the only one doing it because it is the only one
     * whose root view is chosen by a persisted setting.
     */
    private val _uiState = MutableStateFlow(
        NotesUiState(listStyle = settingsRepository.getNotesListStyle().value)
    )
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadNotesJob: Job? = null
    private var observeJob: Job? = null
    private var pendingCountJob: Job? = null
    private var pendingIdsJob: Job? = null
    private var conflictsJob: Job? = null

    /**
     * What the editor had WHEN IT WAS OPENED (title, content, category).
     *
     * "Are there changes?" used to be computed by comparing the buffer with the **current** Room
     * row. If a pull with a new server version comes in while the note is open, that comparison
     * turns the old buffer text into a "change" and, on leaving, the app **uploads the old text
     * on top of the new one**, with no conflict and no warning, because the `If-Match` travels with
     * the etag that just arrived. Comparing against what was opened, touching nothing writes nothing.
     */
    private var draftAtOpen: Triple<String, String, String>? = null

    /** Serializes the session resolution: [init] and an early pull-to-refresh may both ask for it at
     *  the same time, and without this each one would register its own set of Room observers. */
    private val accountMutex = Mutex()

    init {
        observeListStyle()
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

    /**
     * The saved style, **without waiting for any flow**.
     *
     * The Swift wrapper's `init` needs it: until now it built a dummy `NotesUiState` by hand with
     * `COMPACT`, and only adopted the Kotlin state when the observer fired, one frame later. Since
     * `listStyle` **chooses the screen**, whoever had *Sidebar* saved saw Compact first (6 buttons
     * in the bar) and then the switch to Sidebar (3): the navigation bar animated the width change
     * and was seen stretching and shrinking on entry.
     *
     * It is exposed as a method and not by reading `uiState.value` from Swift on purpose: without
     * SKIE, a Kotlin `StateFlow` reaches Swift as a protocol whose `value` is not typed, and that
     * attempt **broke the Xcode build**. A method that returns an exported enum crosses without
     * surprises.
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
        viewModelScope.launch {
            if (ensureAccount() == null) {
                _uiState.update { it.copy(isLoading = false, error = "No active session found") }
            } else {
                syncFromNetwork()
            }
        }
    }

    /**
     * The active account, resolving it if we did not have it yet, and starting the Room observers
     * the first time.
     *
     * This used to live only in `init`, so any input that arrived before the session was resolved
     * (pull-to-refresh right after opening) found `currentAccount` null and **returned without
     * doing or saying anything**: the pull gesture did not even start the spinner.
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
                        categories = categories
                    )
                }
                closeEditorIfNoteNoLongerExists(cachedNotes)
                applyFilters()
            }
        }
    }

    /**
     * The open note is deleted somewhere else (the web, another device) and the sync removes it
     * from Room. The editor used to stay open over a note that no longer existed (when coming back
     * from a process death, for example).
     *
     * It only closes if there is nothing typed and unsaved: with changes, closing would throw the
     * text away; there, saving creates it again, which is the lesser evil. Also not while
     * `isLoading` (that is our own delete, which already closes the editor), nor for temporary ids
     * (they are reconciled, they do not disappear).
     */
    private fun closeEditorIfNoteNoLongerExists(notes: List<Note>) {
        val state = _uiState.value
        val id = state.editingNoteId ?: return
        if (!state.isEditing || id <= 0 || state.isLoading) return
        if (notes.any { it.id == id } || state.hasUnsavedChanges()) return
        autosaveJob?.cancel()
        draftAtOpen = null
        _uiState.update {
            it.copy(
                isEditing = false,
                editingNoteId = null,
                selectedNote = if (it.selectedNote?.id == id) null else it.selectedNote,
                editTitle = "",
                editContent = "",
                editCategory = "",
                snackbarMessage = NOTE_DELETED_ON_SERVER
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

    /**
     * Resolve a deferred 412 conflict on a note. The conflict-resolution UI is
     * still pending, but the capability is wired so a tray can call this with the user's choice.
     */
    fun resolveConflict(noteId: Int, resolution: NoteConflictResolution) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            // The app was blocking itself. `saveNote` and the autosave run under `editorMutex`;
            // this **did not take it**, so resolving a conflict could overlap with an autosave of the
            // SAME note: one write takes the file lock on the server and the other gets a **423
            // Locked**. The user saw it as a note impossible to resolve for hours, while the web edited
            // it without any problem, so the lock was not the server's, it was ours.
            //
            // And the pending autosave is cancelled: otherwise two seconds later it writes the note
            // that was just resolved again and may resurrect the conflict.
            autosaveJob?.cancel()
            _uiState.update { it.copy(resolvingConflictId = noteId, resolveConflictError = null) }
            editorMutex.withLock {
                resolveNoteConflictUseCase(account, noteId, resolution)
                .onFailure { error ->
                    logger.e(error) { "Failed to resolve conflict for note $noteId" }
                    val message = errorMessage(
                        error,
                        "Couldn't resolve the conflict",
                        isConflictResolution = true
                    )
                    // In both places: the snackbar for when the tray is already closed, and the own
                    // field to draw it INSIDE the sheet, which is where the user is looking when pressing
                    // one of the three buttons.
                    _uiState.update {
                        it.copy(snackbarMessage = message, resolveConflictError = message)
                    }
                }
            }
            // Whatever happens, the row stops spinning. If it went well, the conflict disappears from
            // the list by itself; if it went wrong, the row is still there but with its buttons
            // tappable again and the snackbar telling what happened.
            _uiState.update { it.copy(resolvingConflictId = null) }
            // Room observer + conflict flow reflect the resolved state automatically.
        }
    }

    fun loadNotes() {
        syncFromNetwork(isRefresh = false)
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
                        error = if (it.allNotes.isEmpty()) "No active session found" else it.error,
                        snackbarMessage = if (it.allNotes.isEmpty()) it.snackbarMessage
                            else "No active session found"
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
                            else (error.message ?: "Failed to load notes"),
                        // Keeping the cache is fine; saying nothing about it is not. Without this,
                        // pulling the list offline said absolutely nothing. Same criterion as
                        // Bookmarks and Deck (snackbar) and as News (banner): warn without covering
                        // the cached content, which is what the user still wants to read.
                        snackbarMessage = if (hasCachedData) {
                            "Couldn't sync — showing saved notes"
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

    fun selectNote(note: Note?) {
        // With the editor OPEN, this only moved `selectedNote`. On the iPad the three
        // columns are alive at the same time, so tapping another row left the list marking B, the
        // NavigationStack recreated for B and the editor showing the text of A: the user believed
        // they were editing B. (That saving would also write over B is already prevented by branching
        // on `editingNoteId`; this is what was left: the screen had to tell the truth.)
        //
        // While editing, switching notes behaves as on Android: it autosaves and moves the editor to the
        // new note. Without an open editor, it is the usual read selection.
        val editing = _uiState.value.isEditing
        when {
            !editing -> _uiState.update { it.copy(selectedNote = note) }
            note != null -> startEditing(note)
            else -> viewModelScope.launch {
                editorMutex.withLock {
                    commitDraftIfDirty()
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            selectedNote = null,
                            editingNoteId = null,
                            editTitle = "",
                            editContent = "",
                            editCategory = ""
                        )
                    }
                }
            }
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

    fun toggleFavoritesFilter() {
        _uiState.update {
            it.copy(
                showFavoritesOnly = !it.showFavoritesOnly,
                selectedCategory = null,
                selectedNote = null
            )
        }
        applyFilters()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    /**
     * Does the editor buffer have unsaved changes?
     *
     * For an existing note, compared with what is in [allNotes]. For a new note, only if
     * the user has typed something: otherwise there is nothing to save and the server also rejects
     * notes with empty title and content.
     */
    private fun NotesUiState.hasUnsavedChanges(): Boolean {
        if (!isEditing) return false
        val origin = draftAtOpen
        return if (origin == null) {
            // New note: there is only something to save if the user typed.
            editTitle.isNotBlank() || editContent.isNotBlank()
        } else {
            val (originTitle, originContent, originCategory) = origin
            editTitle != originTitle ||
                editContent != originContent ||
                editCategory != originCategory
        }
    }

    /**
     * Switching notes AUTOSAVES the draft instead of throwing it away.
     *
     * `startEditing` used to overwrite editTitle/editContent without checking for an edit in progress, so
     * tapping another note in the list discarded what was typed without warning. It was decided to autosave (and not
     * ask) because the repository is already offline-first (saving is cheap and works offline),
     * it is what Nextcloud Notes and Apple Notes do, and in the tablet 3-pane layout the list is always
     * visible: a dialog on every note switch would be unbearable.
     *
     * The [editorMutex] serializes this with the rest of the editor operations so that a quick
     * note switch does not overtake the save it just triggered.
     */
    private suspend fun commitDraftIfDirty() {
        val state = _uiState.value
        if (!state.hasUnsavedChanges()) return
        persistDraft(state).onSuccess {
            // What was saved becomes the starting point: if nothing else is touched, leaving does not
            // write again.
            draftAtOpen = Triple(state.editTitle, state.editContent, state.editCategory)
        }.onFailure { error ->
            logger.w(error) { "Could not autosave the draft when switching notes" }
            _uiState.update {
                it.copy(snackbarMessage = "Couldn't save your changes: ${error.message}")
            }
        }
    }

    fun startEditing(note: Note) {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                val state = _uiState.value
                // Re-entering the SAME note must not overwrite what was already being typed.
                if (state.isEditing && state.editingNoteId == note.id) {
                    _uiState.update { it.copy(selectedNote = note) }
                    return@withLock
                }
                commitDraftIfDirty()
                draftAtOpen = Triple(note.title, note.content, note.category)
                _uiState.update {
                    it.copy(
                        isEditing = true,
                        selectedNote = note,
                        // The identity of what is being edited is fixed HERE and is not deduced again
                        // from selectedNote, which changes with the list selection.
                        editingNoteId = note.id,
                        editTitle = note.title,
                        editContent = note.content,
                        editCategory = note.category
                    )
                }
            }
        }
    }

    fun startNewNote() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                commitDraftIfDirty()
                draftAtOpen = null
                _uiState.update {
                    it.copy(
                        isEditing = true,
                        selectedNote = null,
                        editingNoteId = null,
                        editTitle = "",
                        editContent = "",
                        editCategory = it.selectedCategory ?: ""
                    )
                }
            }
        }
    }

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
     * Autosave after [AUTOSAVE_DEBOUNCE_MS] without typing.
     *
     * The draft used to exist only in memory: if the system killed the process (and on
     * Android it does so as soon as the app goes to the background with low RAM) everything typed
     * since the last "save" press was lost. The autosave when switching notes did not cover
     * that case because nobody switched notes.
     *
     * Writing is cheap and works offline: the repository is offline-first, so this is a
     * local `upsert` + a push that is queued by itself.
     */
    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            editorMutex.withLock { autosaveNow() }
        }
    }

    /**
     * One autosave cycle. It runs under [editorMutex].
     *
     * The delicate case is the NEW note: the first autosave CREATES it, and if we do not adopt the id that
     * the server returns, the next cycle would create it again, and the next one again: a
     * duplicated note for every typing pause. That is why the result is stored in `editingNoteId`, and only
     * if the user is still on that same new note (if in the meantime they switched notes or closed the
     * editor, the state is no longer ours and is not touched).
     */
    private suspend fun autosaveNow() {
        val state = _uiState.value
        if (!state.hasUnsavedChanges()) return
        persistDraft(state).fold(
            onSuccess = { savedNote ->
                // What was saved becomes the starting point, like in
                // `commitDraftIfDirty`. Without this the origin stayed as the snapshot from when the
                // note was OPENED, so going back to a previous value (removing the category and putting it back,
                // deleting a sentence and rewriting it) looked like "no changes" and was NOT saved: the
                // editor showed one thing and the server had another (seen with the
                // category).
                draftAtOpen = Triple(state.editTitle, state.editContent, state.editCategory)
                if (state.editingNoteId == null) {
                    _uiState.update {
                        if (it.isEditing && it.editingNoteId == null) {
                            it.copy(editingNoteId = savedNote.id, selectedNote = savedNote)
                        } else {
                            it
                        }
                    }
                }
            },
            onFailure = { error ->
                // Silently: the autosave must not interrupt the person who is typing. What
                // could not be written stays in the buffer and is retried on the next change, when
                // switching notes or when pressing save, which does report it.
                logger.w(error) { "Autosave failed; the draft stays in the editor" }
            }
        )
    }

    /**
     * Leaving the editor **saving**, not discarding.
     *
     * On the iPhone the editor is a stacked screen, and the natural way to go back is the gesture of
     * dragging from the edge. That gesture used to discard the draft, so everything typed was
     * thrown away without asking and without any warning: the user went back to the list and their
     * note was as before. Nobody reads "go back" as "discard what I typed",
     * neither Apple Notes nor Nextcloud Notes does.
     *
     * **It is the ONLY way out of the editor.** There used to be a `cancelEditing()` that
     * emptied the buffer without saving, hooked to the iOS "Cancel" button and to the Android back arrow;
     * it was removed because with the 2 s autosave it cancelled nothing (what was typed was already
     * in Room and on the server) and instead it did destroy a new note typed in under two
     * seconds. Neither Apple Notes nor the Nextcloud web has "Cancel": they have undo.
     */
    fun closeEditorSaving() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                commitDraftIfDirty()
                draftAtOpen = null
                _uiState.update {
                    it.copy(
                        isEditing = false,
                        editingNoteId = null,
                        editTitle = "",
                        editContent = "",
                        editCategory = ""
                    )
                }
            }
            // Outside the mutex on purpose: it is a network call and must not block the editor.
            pushPending()
        }
    }

    /**
     * Uploads to the server whatever is in the queue, **without reloading the list**.
     *
     * The only `push` there was lived inside `loadNotes`, so everything written (create, edit,
     * delete) stayed in Room until something reloaded the list. Deleting
     * a note from the editor left it `PENDING_DELETE` indefinitely while **online**,
     * and it only went away on pull-to-refresh. Nothing was lost, but if you close the app after
     * writing, your note is not on the server (nor on your other devices) until the next time
     * you open Notes.
     *
     * It is called when **leaving the editor** and when **deleting**, not on every autosave cycle: uploading every
     * 2 s while typing is exactly what causes the server's `423 Locked` errors.
     */
    private fun pushPending() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            syncNotesUseCase.push(account)
                .onFailure { logger.d(it) { "Could not push right now; it stays in the queue" } }
        }
    }


    /**
     * Writes the editor buffer to the repository. It is the ONLY write path of the editor: it is
     * used both by the save button and by the autosave when switching notes, so that the two
     * behave the same (it branches on `editingNoteId`, never on `selectedNote`).
     */
    private suspend fun persistDraft(state: NotesUiState): Result<Note> {
        val account = currentAccount
            ?: return Result.failure(IllegalStateException("No active session"))
        val editingId = state.editingNoteId
        return if (editingId != null) {
            manageNotesUseCase.updateNote(
                account = account,
                noteId = editingId,
                title = state.editTitle,
                content = state.editContent,
                category = state.editCategory
            )
        } else {
            manageNotesUseCase.createNote(
                account = account,
                title = state.editTitle,
                content = state.editContent,
                category = state.editCategory
            )
        }
    }

    fun saveNote() {
        if (currentAccount == null) return
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                val state = _uiState.value
                // With nothing to write, "save" means closing the editor. It matters for the empty NEW
                // note: createNote rejects it ("Note must have a title or content"), so
                // pressing the button the screen itself offered returned an error. iOS already
                // disabled the button in that case; Android did not.
                if (!state.hasUnsavedChanges()) {
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            editingNoteId = null,
                            editTitle = "",
                            editContent = "",
                            editCategory = ""
                        )
                    }
                    return@withLock
                }
                _uiState.update { it.copy(isLoading = true, isSavingNote = true) }

                persistDraft(state).onSuccess { savedNote ->
                    draftAtOpen = null
                    // A 412 leaves the edit saved on the phone and the note in
                    // CONFLICT (the repository returns success on purpose so as not to lose the text), and
                    // even so "Note updated" was shown. We check whether it ended up in conflict.
                    val inConflict = currentAccount?.let { conflictAccount ->
                        resolveNoteConflictUseCase.observeConflicts(conflictAccount).first()
                            .any { it.note.id == savedNote.id }
                    } ?: false
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            selectedNote = savedNote,
                            editingNoteId = null,
                            editTitle = "",
                            editContent = "",
                            editCategory = "",
                            isLoading = false,
                            isSavingNote = false,
                            snackbarMessage = when {
                                inConflict -> SAVED_IN_CONFLICT_MESSAGE
                                state.editingNoteId != null -> "Note updated"
                                else -> "Note created"
                            }
                        )
                    }
                    // Room observer will pick up the change automatically
                }.onFailure { error ->
                    logger.e(error) { "Failed to save note" }
                    // isEditing stays TRUE on purpose. The screen uses that transition
                    // to decide whether to navigate back, so on the error path the editor stays
                    // open with what was typed instead of losing it.
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSavingNote = false,
                            snackbarMessage = errorMessage(error, "Couldn't save the note")
                        )
                    }
                }
            }
        }
    }

    fun deleteNote(noteId: Int) {
        val account = currentAccount ?: return
        // Same reason as in resolveConflict: deleting while the editor has a pending autosave
        // on THAT note means two writes at the same time on the same file (one takes the
        // lock on the server and the other gets a 423 Locked), and the update may also arrive
        // AFTER the delete. On the tablet the list is next to the editor, so deleting the note
        // you are typing in is a normal gesture, not a rare case.
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                val editorOpen = _uiState.value.editingNoteId == noteId
                _uiState.update { it.copy(isLoading = true, showDeleteDialog = false) }
                manageNotesUseCase.deleteNote(account, noteId)
                    .onSuccess {
                        // Optimistic soft-delete: observeVisibleNotes already hides PENDING_DELETE
                        // rows, so the Room observer drops it from the list — no manual list
                        // surgery, and no need to cancel the sync (anti-clobber protects non-SYNCED
                        // rows from the pull).
                        _uiState.update {
                            val base = it.copy(
                                selectedNote = if (it.selectedNote?.id == noteId) null
                                    else it.selectedNote,
                                isLoading = false,
                                snackbarMessage = "Note deleted"
                            )
                            // The editor only closes if what was deleted is what was open: on the
                            // tablet you delete from the list while editing ANOTHER note, and closing
                            // the editor there threw away someone else's draft. And when it does close, the
                            // whole buffer is cleared: leaving editingNoteId/editTitle alive with
                            // isEditing=false was an impossible state that, by accident, kept the autosave from
                            // resurrecting the note.
                            if (editorOpen) {
                                base.copy(
                                    isEditing = false,
                                    editingNoteId = null,
                                    editTitle = "",
                                    editContent = "",
                                    editCategory = ""
                                )
                            } else {
                                base
                            }
                        }
                    }
                    .onFailure { error ->
                        logger.e(error) { "Failed to delete note" }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                snackbarMessage = errorMessage(error, "Couldn't delete the note")
                            )
                        }
                    }
            }
            // The delete is optimistic: the row stays PENDING_DELETE and without this it stayed that way until
            // the next pull-to-refresh, with the note still alive on the server.
            pushPending()
        }
    }

    /**
     * A message that can be read, not the exception's.
     *
     * `HttpException` carries the client's raw text ("Failed to update note 3413: 423 Locked")
     * and that is what the user saw. A 423 is a transient lock of the
     * file on the server and is already retried below; if it still gets here, it has to be said
     * in plain words, making clear that their change has not been lost.
     */
    private fun errorMessage(
        error: Throwable,
        fallback: String,
        isConflictResolution: Boolean = false
    ): String {
        // Only the codes the user cannot understand by themselves are translated. For everything
        // else the original message is kept: saying "could not delete" and swallowing the
        // reason the server gave is worse than the problem being fixed.
        return when ((error as? HttpException)?.statusCode) {
            // Mind the nuance: on a normal save the note stays PENDING_UPDATE and the
            // SyncManager retries it by itself, so "it will sync" is true. When **resolving a
            // conflict** it is not: the note stays in CONFLICT and nobody retries it, so the user has
            // to be asked to try again. Promising it will sync would be lying.
            423 -> if (isConflictResolution) {
                "The note is locked on the server right now. Nothing was lost — try again in a moment."
            } else {
                "The note is locked on the server right now. Your change is saved here and will sync."
            }
            412 -> "The note changed on the server. Check the sync conflicts."
            // 403: it is not a transient problem nor a version clash: you do not have permission to
            // write that file (a note shared with you as read-only, for example).
            // Retrying will never help, so it has to be said as it is instead of dumping the
            // server's "403 Forbidden". Seen with a note shared read-only:
            // all three options in the tray failed and the user could not see why.
            403 -> "You don't have permission to edit this note — it's shared with you as read-only."
            else -> error.message ?: fallback
        }
    }

    /**
     * Mark/unmark favorite. Runs under [editorMutex] **without cancelling the autosave**.
     *
     * `updateNote` in the repository reads the local row, copies it with the new field and writes it
     * whole: two concurrent updates on the same note read the SAME starting row and the
     * second returns the content to the state it was in; the star ate what had just been
     * written. Taking the lock puts them in line. And the autosave is deliberately not cancelled: queued
     * behind the lock it runs anyway, so the star does not cost the draft.
     */
    fun toggleFavorite(note: Note) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            editorMutex.withLock {
                manageNotesUseCase.toggleFavorite(account, note)
                    .onSuccess { updatedNote ->
                        if (_uiState.value.selectedNote?.id == note.id) {
                            _uiState.update { it.copy(selectedNote = updatedNote) }
                        }
                        // Room observer will pick up the change automatically
                    }
                    .onFailure { error ->
                        logger.e(error) { "Failed to toggle favorite" }
                        _uiState.update {
                            it.copy(
                                snackbarMessage = errorMessage(error, "Couldn't update the note")
                            )
                        }
                    }
            }
        }
    }

    fun showDeleteDialog(show: Boolean) {
        _uiState.update { it.copy(showDeleteDialog = show) }
    }

    fun showCategoryDialog(show: Boolean) {
        _uiState.update { it.copy(showCategoryDialog = show) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        /** The notice of [closeEditorIfNoteNoLongerExists]; the screen uses it to go back to the list. */
        const val NOTE_DELETED_ON_SERVER = "This note was deleted on the server"
        /** Saved on the phone, but the server had another version. */
        const val SAVED_IN_CONFLICT_MESSAGE = "Saved on this device — it also changed on the server. Resolve the conflict"

        /**
         * Pause in typing that triggers the autosave. 2 s is what Nextcloud Notes and
         * Google Keep use: short enough that a process death loses at most one
         * sentence, long enough not to write to disk on every keystroke.
         */
        private const val AUTOSAVE_DEBOUNCE_MS = 2_000L
    }

}
