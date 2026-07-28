package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ResolveNoteConflictUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * First ViewModel tests of the Notes module (A25 / T1.5 parte 2).
 * Hand-rolled fakes, same style as NewsViewModelTest / BookmarksViewModelTest.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: MinimalFakeNewsRepository
    private lateinit var notesRepo: FakeNotesRepository
    private lateinit var syncManager: FakeNotesSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = MinimalFakeNewsRepository()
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
            sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo),
            settingsRepository = FakeSettingsRepository()
        )
    }

    // ==================== Init / session ====================

    @Test
    fun `init without session sets error`() = runTest {
        val viewModel = createViewModel()

        assertEquals("No active session found", viewModel.uiState.value.error)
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
    fun `sync failure without cache surfaces error`() = runTest {
        setupSession()
        notesRepo.getNotesResult = Result.failure(Exception("No network"))

        val viewModel = createViewModel()

        assertEquals("No network", viewModel.uiState.value.error)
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
        assertEquals("Note updated", state.snackbarMessage)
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
        assertEquals("Note created", viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `saveNote failure keeps editing state so the draft is not lost`() = runTest {
        // Pins the C6 conflict UX: on a 412 the user must keep their edits.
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
            "This note was changed elsewhere. Reload it before saving again.",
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
        assertEquals("Note deleted", state.snackbarMessage)
    }

    @Test
    fun `deleteNote failure shows error snackbar`() = runTest {
        setupSession()
        notesRepo.deleteNoteResult = Result.failure(Exception("Server says no"))
        val viewModel = createViewModel()

        viewModel.deleteNote(1)

        assertEquals("Server says no", viewModel.uiState.value.snackbarMessage)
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
        assertEquals("Note deleted", viewModel.uiState.value.snackbarMessage)

        viewModel.clearSnackbar()

        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `cancelEditing resets edit fields`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T"))

        viewModel.cancelEditing()

        val state = viewModel.uiState.value
        assertFalse(state.isEditing)
        assertEquals("", state.editTitle)
        assertEquals("", state.editContent)
        assertEquals("", state.editCategory)
    }

    // MARK: - COMMON-6: la edición no se convierte en una nota nueva

    @Test
    fun `saving after tapping a sidebar category still UPDATES the note being edited`() = runTest {
        // En el 3-pane de tablet la sidebar está visible a la vez que el editor, así que tocar una
        // categoría mientras se edita es un clic normal. Antes eso ponía selectedNote = null
        // dejando isEditing y el buffer intactos, y saveNote ramificaba por selectedNote: se creaba
        // una nota NUEVA y la original se quedaba con el contenido viejo.
        setupSession()
        val viewModel = createViewModel()

        viewModel.startEditing(testNote(id = 42, title = "Original"))
        viewModel.updateEditTitle("Editado")
        viewModel.selectCategory("Trabajo")   // <- limpia selectedNote
        viewModel.saveNote()

        assertEquals(
            listOf(42), notesRepo.updateNoteCalls.map { it.noteId },
            "no se actualizó la nota que se estaba editando"
        )
        assertTrue(
            notesRepo.createNoteCalls.isEmpty(),
            "se creó una nota NUEVA: la edición se duplicó y la original quedó sin cambios"
        )
    }

    @Test
    fun `saving after toggling the favorites filter still UPDATES the note being edited`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.startEditing(testNote(id = 7, title = "Original"))
        viewModel.updateEditContent("nuevo contenido")
        viewModel.toggleFavoritesFilter()
        viewModel.saveNote()

        assertEquals(listOf(7), notesRepo.updateNoteCalls.map { it.noteId })
        assertTrue(notesRepo.createNoteCalls.isEmpty())
    }

    @Test
    fun `startNewNote still creates, it does not update the previously selected note`() = runTest {
        // La otra cara: una nota nueva NO debe convertirse en un update por tener algo seleccionado.
        setupSession()
        val viewModel = createViewModel()

        viewModel.selectNote(testNote(id = 99))
        viewModel.startNewNote()
        viewModel.updateEditTitle("Nueva")
        viewModel.saveNote()

        assertEquals(1, notesRepo.createNoteCalls.size)
        assertTrue(notesRepo.updateNoteCalls.isEmpty())
    }
}
