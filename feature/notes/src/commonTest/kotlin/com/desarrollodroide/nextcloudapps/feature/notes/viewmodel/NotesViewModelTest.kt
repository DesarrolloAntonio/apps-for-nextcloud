package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
import com.desarrollodroide.nextcloudapps.domain.sync.RefusedNoteChange
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ResolveNoteConflictUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ViewModel tests of the Notes module.
 * Hand-rolled fakes, same style as NewsViewModelTest / BookmarksViewModelTest.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var notesRepo: FakeNotesRepository
    private lateinit var syncManager: FakeNotesSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        notesRepo = FakeNotesRepository()
        syncManager = FakeNotesSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun setupSession() {
        authRepo.currentSession = testAccount()
    }

    private fun createViewModel(): NotesViewModel {
        return NotesViewModel(
            getNotesUseCase = GetNotesUseCase(notesRepo),
            manageNotesUseCase = ManageNotesUseCase(notesRepo),
            syncNotesUseCase = SyncNotesUseCase(syncManager),
            resolveNoteConflictUseCase = ResolveNoteConflictUseCase(notesRepo),
            sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {}),
            settingsRepository = FakeSettingsRepository()
        )
    }

    // ==================== Init / session ====================

    @Test
    fun `init without session sets error`() = runTest {
        val viewModel = createViewModel()

        assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `init observes cached notes and derives sorted categories`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = "work"),
            testNote(id = 2, category = "home"),
            testNote(id = 3, category = "work"),
            testNote(id = 4, category = "")
        )

        val viewModel = createViewModel()

        assertEquals(4, viewModel.uiState.value.allNotes.size)
        assertEquals(listOf("home", "work"), viewModel.uiState.value.categories)
    }

    @Test
    fun `notes that have not been uploaded reach the state so they can be marked`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 1), testNote(id = 2))
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.pendingNoteIds.isEmpty())

        syncManager.pendingNoteIds.value = setOf(2)
        assertEquals(setOf(2), viewModel.uiState.value.pendingNoteIds)

        syncManager.pendingNoteIds.value = emptySet()             // uploaded now
        assertTrue(viewModel.uiState.value.pendingNoteIds.isEmpty(), "the mark stays after uploading")
    }

    @Test
    fun `an open note that is deleted on the server closes the editor`() = runTest {
        // The editor can be restored with the note still in Room (the app was killed and the note deleted meanwhile).
        // When the sync removes it, the editor must not stay open over a note that does not exist.
        setupSession()
        val note = testNote(id = 6010, title = "Open note")
        notesRepo.notesFlow.value = listOf(note, testNote(id = 2))
        val viewModel = createViewModel()
        viewModel.startEditing(note)
        assertTrue(viewModel.uiState.value.isEditing)

        notesRepo.notesFlow.value = listOf(testNote(id = 2))      // the pull removes it from Room

        assertFalse(viewModel.uiState.value.isEditing, "the editor is still open over a deleted note")
        assertNull(viewModel.uiState.value.editingNoteId)
        assertNotNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `if the user was typing in it the editor does NOT close`() = runTest {
        // The pair: with unsaved changes, closing would throw away what was typed.
        setupSession()
        val note = testNote(id = 6010, title = "Open note")
        notesRepo.notesFlow.value = listOf(note, testNote(id = 2))
        val viewModel = createViewModel()
        viewModel.startEditing(note)
        viewModel.updateEditContent("something new")

        notesRepo.notesFlow.value = listOf(testNote(id = 2))

        assertTrue(viewModel.uiState.value.isEditing)
        assertEquals("something new", viewModel.uiState.value.editContent)
    }

    @Test
    fun `sync failure without cache surfaces error`() = runTest {
        setupSession()
        notesRepo.getNotesResult = Result.failure(Exception("No network"))

        val viewModel = createViewModel()

        assertEquals(UiText.Raw("No network"), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `sync failure with cached notes keeps error null`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 1))
        notesRepo.getNotesResult = Result.failure(Exception("No network"))

        val viewModel = createViewModel()

        assertNull(viewModel.uiState.value.error)
        assertEquals(1, viewModel.uiState.value.allNotes.size)
    }

    @Test
    fun `an error that has been read does not come back with the next change`() = runTest {
        setupSession()
        notesRepo.getNotesResult = Result.failure(Exception("No network"))
        val viewModel = createViewModel()
        assertEquals(UiText.Raw("No network"), viewModel.uiState.value.error)

        viewModel.clearError()
        viewModel.startNewNote()
        viewModel.updateEditTitle("Written without network")

        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `opening the screen again loads what has changed on the server`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        assertEquals(1, notesRepo.getNotesCalls.size)

        viewModel.onScreenOpened()

        assertEquals(2, notesRepo.getNotesCalls.size)
    }

    @Test
    fun `opening the screen does not repeat a load that is still running`() = runTest {
        // The first time, the ViewModel is created by the screen that opens.
        setupSession()
        notesRepo.getNotesGate = CompletableDeferred()
        val viewModel = createViewModel()

        viewModel.onScreenOpened()

        assertEquals(1, notesRepo.getNotesCalls.size)
    }

    // ==================== Filters / sort ====================

    @Test
    fun `selectCategory filters notes and clears selection`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = "work"),
            testNote(id = 2, category = "home")
        )
        val viewModel = createViewModel()
        viewModel.selectNote(testNote(id = 2, category = "home"))

        viewModel.selectCategory("work")

        val state = viewModel.uiState.value
        assertEquals(listOf(1), state.notes.map { it.id })
        assertNull(state.selectedNote)
        assertFalse(state.showFavoritesOnly)
    }

    @Test
    fun `selectCategory empty string shows only uncategorized notes`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = "work"),
            testNote(id = 2, category = ""),
            testNote(id = 3, category = "home"),
            testNote(id = 4, category = "")
        )
        val viewModel = createViewModel()

        viewModel.selectCategory("")

        // Only the two notes with no category, and the title chips must not list ""
        assertEquals(listOf(2, 4), viewModel.uiState.value.notes.map { it.id }.sorted())
        assertEquals(listOf("home", "work"), viewModel.uiState.value.categories)
    }

    @Test
    fun `toggleFavoritesFilter shows only favorites and clears category`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, favorite = true),
            testNote(id = 2, favorite = false)
        )
        val viewModel = createViewModel()
        viewModel.selectCategory("work")

        viewModel.toggleFavoritesFilter()

        val state = viewModel.uiState.value
        assertEquals(listOf(1), state.notes.map { it.id })
        assertNull(state.selectedCategory)
        assertTrue(state.showFavoritesOnly)
    }

    @Test
    fun `updateSearchQuery filters by title content and category`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, title = "Shopping list", content = "milk"),
            testNote(id = 2, title = "Other", content = "buy MILK now"),
            testNote(id = 3, title = "Unrelated", content = "nothing", category = "milkshake"),
            testNote(id = 4, title = "Nope", content = "nope")
        )
        val viewModel = createViewModel()

        viewModel.updateSearchQuery("milk")

        assertEquals(listOf(1, 2, 3), viewModel.uiState.value.notes.map { it.id }.sorted())
    }

    @Test
    fun `default sort is last modified descending`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, modified = 100),
            testNote(id = 2, modified = 300),
            testNote(id = 3, modified = 200)
        )

        val viewModel = createViewModel()

        assertEquals(listOf(2, 3, 1), viewModel.uiState.value.notes.map { it.id })
    }

    @Test
    fun `updateSortBy title ascending sorts case-insensitively`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, title = "banana"),
            testNote(id = 2, title = "Apple"),
            testNote(id = 3, title = "cherry")
        )
        val viewModel = createViewModel()

        viewModel.updateSortBy(NoteSortBy.TITLE_ASC)

        assertEquals(listOf(2, 1, 3), viewModel.uiState.value.notes.map { it.id })
    }

    // ==================== Editing / save ====================

    @Test
    fun `startEditing populates edit fields`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        val note = testNote(id = 5, title = "T", content = "C", category = "work")

        viewModel.startEditing(note)

        val state = viewModel.uiState.value
        assertTrue(state.isEditing)
        assertEquals(note, state.selectedNote)
        assertEquals("T", state.editTitle)
        assertEquals("C", state.editContent)
        assertEquals("work", state.editCategory)
    }

    @Test
    fun `startNewNote defaults category to selected category`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "work"))
        val viewModel = createViewModel()
        viewModel.selectCategory("work")

        viewModel.startNewNote()

        val state = viewModel.uiState.value
        assertTrue(state.isEditing)
        assertNull(state.selectedNote)
        assertEquals("work", state.editCategory)
    }

    // ── A version that arrives from the server while the editor is open is not overwritten ──

    @Test
    fun `opening a note and leaving without touching it does not write it - even if a new version arrives`() = runTest {
        // The pull brings v2 while the note is open. Comparing the editor (v1) with the Room row (already v2) would
        // look like a change, and leaving would upload v1 on top: no conflict, no warning.
        setupSession()
        val v1 = testNote(id = 5, title = "Title", content = "v1", category = "Cat")
        notesRepo.notesFlow.value = listOf(v1)
        val viewModel = createViewModel()
        viewModel.startEditing(v1)

        notesRepo.notesFlow.value = listOf(v1.copy(content = "v2 from the server"))
        viewModel.closeEditorSaving()

        assertTrue(
            notesRepo.updateNoteCalls.isEmpty(),
            "nothing was touched: leaving must not write (wrote: ${notesRepo.updateNoteCalls})"
        )
    }

    @Test
    fun `if the user DOES type - leaving saves their text`() = runTest {
        // The negative pair: without it, "does not write" would also pass with an editor that never saves.
        setupSession()
        val v1 = testNote(id = 5, title = "Title", content = "v1", category = "Cat")
        notesRepo.notesFlow.value = listOf(v1)
        val viewModel = createViewModel()
        viewModel.startEditing(v1)

        viewModel.updateEditContent("what the user types")
        viewModel.closeEditorSaving()

        val call = notesRepo.updateNoteCalls.single()
        assertEquals("what the user types", call.content)
    }

    @Test
    fun `saveNote updates existing note with edited fields`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "Old", content = "C", category = "work"))
        viewModel.updateEditTitle("New title")

        viewModel.saveNote()

        val call = notesRepo.updateNoteCalls.single()
        assertEquals(5, call.noteId)
        assertEquals("New title", call.title)
        assertEquals("C", call.content)
        assertEquals("work", call.category)
        val state = viewModel.uiState.value
        assertFalse(state.isEditing)
        assertEquals(UiMessage.NOTE_UPDATED.text(), state.snackbarMessage)
    }

    @Test
    fun `saving a note that ends in conflict says so instead of Note updated`() = runTest {
        // The 412 leaves the note in CONFLICT, so "Note updated" would be false.
        setupSession()
        notesRepo.conflictsToReturn = listOf(NoteConflict(note = testNote(id = 5), remoteContent = "from the server"))
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "Old", content = "C"))
        viewModel.updateEditTitle("New title")

        viewModel.saveNote()

        assertEquals(UiMessage.NOTE_SAVED_IN_CONFLICT.text(), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `saveNote creates new note when none selected`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()
        viewModel.updateEditTitle("Brand new")

        viewModel.saveNote()

        assertEquals(listOf("Brand new"), notesRepo.createNoteCalls)
        assertTrue(notesRepo.updateNoteCalls.isEmpty())
        assertEquals(UiMessage.NOTE_CREATED.text(), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `saving a new note that the autosave has already written leaves it selected`() = runTest {
        // There is nothing left to save. Without the note, the reader would open on "No note selected".
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()
        viewModel.updateEditTitle("Brand new")
        advanceTimeBy(2_500)
        runCurrent()

        viewModel.saveNote()

        val state = viewModel.uiState.value
        assertFalse(state.isEditing)
        assertEquals("Brand new", state.selectedNote?.title)
        assertEquals(1, notesRepo.createNoteCalls.size)
    }

    @Test
    fun `selecting another note while editing moves the editor to it and saves the old one`() = runTest {
        // On the iPad the list and the editor are alive at the same time.
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 5), testNote(id = 9, title = "B", content = "text of B"))
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "A", content = "text of A"))
        viewModel.updateEditContent("text of A edited")

        viewModel.selectNote(testNote(id = 9, title = "B", content = "text of B"))

        val state = viewModel.uiState.value
        assertEquals(9, state.editingNoteId)
        assertEquals("text of B", state.editContent)
        // And A's text has not been lost along the way.
        assertEquals("text of A edited", notesRepo.updateNoteCalls.single { it.noteId == 5 }.content)
    }

    @Test
    fun `selecting a note without an open editor is just a read-only selection`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.selectNote(testNote(id = 5))

        val state = viewModel.uiState.value
        assertEquals(5, state.selectedNote?.id)
        assertFalse(state.isEditing)
        assertTrue(notesRepo.updateNoteCalls.isEmpty())
    }

    @Test
    fun `reading a note also asks whether it can be written`() = runTest {
        // The list says that every note can be written; only the detail tells the read-only ones apart.
        setupSession()
        val note = testNote(id = 5)
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()

        viewModel.selectNote(note)
        assertEquals(listOf(5), notesRepo.getNoteCalls)
        notesRepo.notesFlow.value = listOf(note.copy(readonly = true))

        assertEquals(true, viewModel.uiState.value.selectedNote?.readonly)
    }

    @Test
    fun `what the server refused is told once even if the queue was drained with Notes closed`() = runTest {
        setupSession()
        syncManager.refusedChanges.value = listOf(
            RefusedNoteChange("Shopping", RefusedNoteChange.Kind.EDIT_KEPT_IN_COPY),
            RefusedNoteChange("Holidays", RefusedNoteChange.Kind.DELETE)
        )

        val viewModel = createViewModel()

        assertEquals(
            UiText.Lines(
                listOf(UiMessage.NOTE_KEPT_IN_COPY.text("Shopping"), UiMessage.NOTE_DELETE_REFUSED.text("Holidays"))
            ),
            viewModel.uiState.value.snackbarMessage
        )
        assertTrue(syncManager.refusedChanges.value.isEmpty())
    }

    // --- Autosave after inactivity ------------------------------------------------------------

    @Test
    fun `autosave writes the draft after a typing pause`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T", content = "old", category = "work"))

        viewModel.updateEditContent("written but never saved by hand")
        advanceTimeBy(2_500)
        runCurrent()

        val call = notesRepo.updateNoteCalls.single()
        assertEquals(5, call.noteId)
        assertEquals("written but never saved by hand", call.content)
        // The editor stays open: autosaving is not closing.
        assertTrue(viewModel.uiState.value.isEditing)
    }

    @Test
    fun `autosave of a new note creates it once and then keeps updating the same note`() = runTest {
        // If the id of the saved note is not adopted, each typing pause would create ANOTHER note.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()

        viewModel.updateEditTitle("Draft")
        advanceTimeBy(2_500)
        runCurrent()
        assertEquals(1, notesRepo.createNoteCalls.size)

        viewModel.updateEditTitle("Draft grown")
        advanceTimeBy(2_500)
        runCurrent()

        assertEquals(1, notesRepo.createNoteCalls.size)
        val id = notesRepo.notesFlow.value.single().id
        assertEquals(id, notesRepo.updateNoteCalls.single().noteId)
        assertEquals(id, viewModel.uiState.value.editingNoteId)
    }

    // ── The note changes underneath the open editor ──

    @Test
    fun `a new note that is uploaded while it is open keeps being saved in the same note`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()
        viewModel.updateEditContent("first line")
        advanceTimeBy(2_500)
        runCurrent()
        val temporary = notesRepo.notesFlow.value.single()

        // The upload gives it its real id.
        notesRepo.uploadedIds[temporary.id] = 700
        notesRepo.notesFlow.value = listOf(temporary.copy(id = 700))
        assertEquals(700, viewModel.uiState.value.editingNoteId)

        viewModel.updateEditContent("first line and second")
        viewModel.closeEditorSaving()

        assertEquals(listOf("first line and second"), notesRepo.notesFlow.value.map { it.content })
        assertEquals(700, notesRepo.notesFlow.value.single().id)
    }

    @Test
    fun `a title left blank is not filled while editing - and a save does not undo the one of the server`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()
        viewModel.updateEditContent("only a body")
        advanceTimeBy(2_500)
        runCurrent()
        val temporary = notesRepo.notesFlow.value.single()

        notesRepo.uploadedIds[temporary.id] = 700
        notesRepo.notesFlow.value = listOf(temporary.copy(id = 700, title = "New note (2)"))

        assertEquals("", viewModel.uiState.value.editTitle)
        viewModel.updateEditContent("only a body and more")
        viewModel.closeEditorSaving()
        // The same title on both sides: the repository only writes what differs.
        assertEquals("", notesRepo.savedDrafts.last().opened?.title)
        assertEquals("", notesRepo.savedDrafts.last().draft.title)
    }

    @Test
    fun `the title is not changed under the fingers by the one that the server gives`() = runTest {
        setupSession()
        val note = testNote(id = 5, title = "Shopping")
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()
        viewModel.startEditing(note)
        viewModel.updateEditTitle("Weekly ")
        advanceTimeBy(2_500)
        runCurrent()

        // Without the space, which cannot be at the end of the name of a file.
        notesRepo.notesFlow.value = listOf(note.copy(title = "Weekly"))

        assertEquals("Weekly ", viewModel.uiState.value.editTitle)
        // Another title does get there.
        notesRepo.notesFlow.value = listOf(note.copy(title = "Monthly"))
        assertEquals("Monthly", viewModel.uiState.value.editTitle)
    }

    @Test
    fun `a note restored on the server is not taken for the one that took its place`() = runTest {
        setupSession()
        val restored = testNote(id = 7, content = "v1")
        notesRepo.uploadedIds[7] = 107
        notesRepo.notesFlow.value = listOf(restored, testNote(id = 107, content = "v2"))
        val viewModel = createViewModel()
        viewModel.startEditing(restored)

        notesRepo.notesFlow.value = listOf(restored.copy(favorite = true), testNote(id = 107, content = "v2"))

        assertEquals(7 to "v1", viewModel.uiState.value.let { it.editingNoteId to it.editContent })
        assertEquals(7, viewModel.uiState.value.selectedNote?.id)
    }

    @Test
    fun `a newer text reaches the open editor if nothing was being typed`() = runTest {
        setupSession()
        val v1 = testNote(id = 5, content = "v1")
        notesRepo.notesFlow.value = listOf(v1)
        val viewModel = createViewModel()
        viewModel.startEditing(v1)

        notesRepo.notesFlow.value = listOf(v1.copy(content = "v1 and the link shared from the browser"))

        assertEquals("v1 and the link shared from the browser", viewModel.uiState.value.editContent)
        // One more letter starts from there, so nothing is lost.
        viewModel.updateEditContent("v1 and the link shared from the browser!")
        viewModel.closeEditorSaving()
        assertEquals("v1 and the link shared from the browser", notesRepo.savedDrafts.single().opened?.content)
    }

    @Test
    fun `a newer text does NOT touch what is being typed - and saving says where it started from`() = runTest {
        setupSession()
        val v1 = testNote(id = 5, content = "v1")
        notesRepo.notesFlow.value = listOf(v1)
        val viewModel = createViewModel()
        viewModel.startEditing(v1)
        viewModel.updateEditContent("v1 plus mine")

        notesRepo.notesFlow.value = listOf(v1.copy(content = "v2 from the web"))

        assertEquals("v1 plus mine", viewModel.uiState.value.editContent)
        viewModel.closeEditorSaving()
        // With it the repository knows that the note changed meanwhile and leaves both in conflict.
        assertEquals("v1", notesRepo.savedDrafts.single().opened?.content)
    }

    @Test
    fun `opening another note does not wait for the upload of the previous one`() = runTest {
        setupSession()
        val a = testNote(id = 5, content = "a")
        val b = testNote(id = 6, content = "b")
        notesRepo.notesFlow.value = listOf(a, b)
        val viewModel = createViewModel()
        viewModel.startEditing(a)
        viewModel.updateEditContent("a edited")
        syncManager.pushGate = CompletableDeferred()

        viewModel.closeEditorSaving()
        viewModel.startEditing(b)

        assertEquals(6, viewModel.uiState.value.editingNoteId)
        assertEquals("b", viewModel.uiState.value.editContent)
        assertEquals("a edited", notesRepo.notesFlow.value.single { it.id == 5 }.content)
    }

    @Test
    fun `a note is still found by the id it had before it was uploaded`() = runTest {
        // The question about deleting it keeps the id, and the upload can end while it is open.
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = -5, title = "Offline"))
        val viewModel = createViewModel()
        assertEquals(-5, viewModel.currentNote(-5)?.id)

        notesRepo.uploadedIds[-5] = 80
        notesRepo.notesFlow.value = listOf(testNote(id = 80, title = "Offline"))

        assertEquals(80, viewModel.currentNote(-5)?.id)
        assertNull(viewModel.currentNote(7), "a note that is not there cannot be found")
    }

    @Test
    fun `changing the category from the list does not open the editor`() = runTest {
        setupSession()
        val note = testNote(id = 5, category = "work")
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()

        viewModel.setCategory(note, "home")

        assertEquals("home", notesRepo.notesFlow.value.single().category)
        assertFalse(viewModel.uiState.value.isEditing)
    }

    @Test
    fun `a load cancelled by another one does not say that it could not sync`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 5))
        val viewModel = createViewModel()
        notesRepo.getNotesGate = CompletableDeferred()

        viewModel.refresh()
        viewModel.refresh()

        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `going back to a previous value AFTER an autosave is also saved`() = runTest {
        // After an autosave, what the editor opened with is no longer what is stored. Compared with that, putting the
        // category back would look like "no changes": the editor would show "Cat" and the server would be left
        // without a category.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T", content = "c", category = "Cat"))

        viewModel.updateEditCategory("")
        advanceTimeBy(2_500)
        runCurrent()
        assertEquals("", notesRepo.updateNoteCalls.single().category)

        viewModel.updateEditCategory("Cat")
        advanceTimeBy(2_500)
        runCurrent()

        assertEquals(2, notesRepo.updateNoteCalls.size, "going back to the original value is a change: save it")
        assertEquals("Cat", notesRepo.updateNoteCalls.last().category)
    }

    @Test
    fun `without touching anything the autosave does not write`() = runTest {
        // The negative pair: without this, "it saves" would also pass with code that writes on every pause,
        // overwriting the server without anyone touching the keyboard.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T", content = "c", category = "Cat"))

        viewModel.updateEditCategory("Cat")
        advanceTimeBy(2_500)
        runCurrent()

        assertTrue(notesRepo.updateNoteCalls.isEmpty(), "there is nothing to save")
    }

    @Test
    fun `typing again before the pause elapses does not write twice`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5))

        viewModel.updateEditContent("half")
        advanceTimeBy(1_000)
        runCurrent()
        viewModel.updateEditContent("half written")
        advanceTimeBy(2_500)
        runCurrent()

        assertEquals("half written", notesRepo.updateNoteCalls.single().content)
    }

    @Test
    fun `a failed autosave keeps the draft in the editor and stays quiet`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5))
        notesRepo.updateNoteResult = Result.failure(Exception("boom"))

        viewModel.updateEditContent("important draft")
        advanceTimeBy(2_500)
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.isEditing)
        assertEquals("important draft", state.editContent)
        // No snackbars while typing: the save button is what reports.
        assertNull(state.snackbarMessage)
    }

    @Test
    fun `saveNote failure keeps editing state so the draft is not lost`() = runTest {
        // Pins the conflict UX: on a 412 the user must keep their edits.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5))
        viewModel.updateEditContent("important draft")
        notesRepo.updateNoteResult = Result.failure(
            Exception("This note was changed elsewhere. Reload it before saving again.")
        )

        viewModel.saveNote()

        val state = viewModel.uiState.value
        assertTrue(state.isEditing)
        assertEquals("important draft", state.editContent)
        assertEquals(
            UiText.Raw("This note was changed elsewhere. Reload it before saving again."),
            state.snackbarMessage
        )
    }

    // ==================== Delete / favorite ====================

    @Test
    fun `deleteNote removes note locally and shows snackbar`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 1), testNote(id = 2))
        val viewModel = createViewModel()

        viewModel.deleteNote(1)

        assertEquals(listOf(1), notesRepo.deleteNoteCalls)
        val state = viewModel.uiState.value
        assertEquals(listOf(2), state.allNotes.map { it.id })
        assertNull(state.selectedNote)
        assertEquals(UiMessage.NOTE_DELETED.text(), state.snackbarMessage)
    }

    @Test
    fun `deleteNote failure shows error snackbar`() = runTest {
        setupSession()
        notesRepo.deleteNoteResult = Result.failure(Exception("Server says no"))
        val viewModel = createViewModel()

        viewModel.deleteNote(1)

        assertEquals(UiText.Raw("Server says no"), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `toggleFavorite updates selected note when it is the same note`() = runTest {
        setupSession()
        val note = testNote(id = 5, favorite = false)
        val viewModel = createViewModel()
        viewModel.selectNote(note)

        viewModel.toggleFavorite(note)

        val call = notesRepo.updateNoteCalls.single()
        assertEquals(5, call.noteId)
        assertEquals(true, call.favorite)
        assertEquals(true, viewModel.uiState.value.selectedNote?.favorite)
    }

    // ==================== Misc ====================

    @Test
    fun `clearSnackbar resets message`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.deleteNote(1)
        assertEquals(UiMessage.NOTE_DELETED.text(), viewModel.uiState.value.snackbarMessage)

        viewModel.clearSnackbar()

        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `closeEditorSaving closes the editor and clears the buffer`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T"))

        viewModel.closeEditorSaving()
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.isEditing)
        assertNull(state.editingNoteId)
        assertEquals("", state.editTitle)
        assertEquals("", state.editContent)
        assertEquals("", state.editCategory)
    }

    @Test
    fun `leaving the editor SAVES what was typed - it does not discard it`() = runTest {
        // The negative pair of the test above, and the one that really matters: without this, "the editor closes"
        // would also pass by throwing the draft away. Here the autosave has not run yet, so a new note would vanish
        // entirely.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()
        viewModel.updateEditTitle("Written in a hurry")

        viewModel.closeEditorSaving()
        runCurrent()

        assertFalse(viewModel.uiState.value.isEditing)
        assertEquals(
            listOf("Written in a hurry"),
            notesRepo.createNoteCalls,
            "leaving the editor must have CREATED the new note, not thrown it away"
        )
    }

    // MARK: - Editing does not turn into a new note

    @Test
    fun `saving after tapping a sidebar category still UPDATES the note being edited`() = runTest {
        // Tapping a category sets `selectedNote = null` while the editor is still open. If saving branched on it, a
        // NEW note would be created and the original would keep the old content.
        setupSession()
        val viewModel = createViewModel()

        viewModel.startEditing(testNote(id = 42, title = "Original"))
        viewModel.updateEditTitle("Edited")
        viewModel.selectCategory("Work")   // <- clears selectedNote
        viewModel.saveNote()

        assertEquals(
            listOf(42), notesRepo.updateNoteCalls.map { it.noteId },
            "the note being edited was not updated"
        )
        assertTrue(
            notesRepo.createNoteCalls.isEmpty(),
            "a NEW note was created: the edit was duplicated and the original was left unchanged"
        )
    }

    @Test
    fun `saving after toggling the favorites filter still UPDATES the note being edited`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.startEditing(testNote(id = 7, title = "Original"))
        viewModel.updateEditContent("new content")
        viewModel.toggleFavoritesFilter()
        viewModel.saveNote()

        assertEquals(listOf(7), notesRepo.updateNoteCalls.map { it.noteId })
        assertTrue(notesRepo.createNoteCalls.isEmpty())
    }

    @Test
    fun `startNewNote still creates - it does not update the previously selected note`() = runTest {
        // The other side: a new note must NOT become an update just because something is selected.
        setupSession()
        val viewModel = createViewModel()

        viewModel.selectNote(testNote(id = 99))
        viewModel.startNewNote()
        viewModel.updateEditTitle("Fresh")
        viewModel.saveNote()

        assertEquals(1, notesRepo.createNoteCalls.size)
        assertTrue(notesRepo.updateNoteCalls.isEmpty())
    }

    // MARK: - Switching notes AUTOSAVES the draft

    @Test
    fun `switching to another note autosaves the pending draft`() = runTest {
        // Without saving first, tapping another note in the list would discard what was typed, with no way to recover
        // it.
        setupSession()
        val original = testNote(id = 1, title = "One", content = "content one")
        notesRepo.notesFlow.value = listOf(original, testNote(id = 2, title = "Two"))
        val viewModel = createViewModel()

        viewModel.startEditing(original)
        viewModel.updateEditContent("edited without saving")
        viewModel.startEditing(testNote(id = 2, title = "Two"))

        assertEquals(
            listOf(1), notesRepo.updateNoteCalls.map { it.noteId },
            "the draft was lost when switching notes"
        )
        assertEquals("edited without saving", notesRepo.updateNoteCalls.first().content)
    }

    @Test
    fun `switching notes without touching anything does not save`() = runTest {
        // Just navigating between notes must not generate writes or mark them as modified.
        setupSession()
        val a = testNote(id = 1, title = "One", content = "c1")
        notesRepo.notesFlow.value = listOf(a, testNote(id = 2, title = "Two", content = "c2"))
        val viewModel = createViewModel()

        viewModel.startEditing(a)
        viewModel.startEditing(testNote(id = 2, title = "Two", content = "c2"))

        assertTrue(notesRepo.updateNoteCalls.isEmpty(), "a note nobody touched was saved")
        assertTrue(notesRepo.createNoteCalls.isEmpty())
    }

    @Test
    fun `re-entering the SAME note keeps the unsaved draft`() = runTest {
        // Tapping again the note that is already being edited must not reload it from disk.
        setupSession()
        val note = testNote(id = 3, title = "Three", content = "original")
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()

        viewModel.startEditing(note)
        viewModel.updateEditContent("half typed")
        viewModel.startEditing(note)

        assertEquals("half typed", viewModel.uiState.value.editContent)
        assertTrue(notesRepo.updateNoteCalls.isEmpty())
    }

    @Test
    fun `starting a new note autosaves the draft in progress`() = runTest {
        setupSession()
        val note = testNote(id = 4, title = "Four", content = "c")
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()

        viewModel.startEditing(note)
        viewModel.updateEditTitle("Four edited")
        viewModel.startNewNote()

        assertEquals(listOf(4), notesRepo.updateNoteCalls.map { it.noteId })
        assertEquals("", viewModel.uiState.value.editTitle)
    }

    @Test
    fun `an empty new note is not autosaved when switching away`() = runTest {
        // The server rejects notes with empty title and content: there is nothing to save.
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 5, title = "Five"))
        val viewModel = createViewModel()

        viewModel.startNewNote()
        viewModel.startEditing(testNote(id = 5, title = "Five"))

        assertTrue(notesRepo.createNoteCalls.isEmpty(), "an empty note was created when switching"
)
    }
}
