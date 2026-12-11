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
            sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {}),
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
    fun `las notas que no han subido llegan al estado para marcarlas`() = runTest {
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 1), testNote(id = 2))
        val viewModel = createViewModel()
        assertTrue(viewModel.uiState.value.pendingNoteIds.isEmpty())

        syncManager.pendingNoteIds.value = setOf(2)
        assertEquals(setOf(2), viewModel.uiState.value.pendingNoteIds)

        syncManager.pendingNoteIds.value = emptySet()             // ya subió
        assertTrue(viewModel.uiState.value.pendingNoteIds.isEmpty(), "la marca se queda tras subir")
    }

    @Test
    fun `una nota abierta que se borra en el servidor cierra el editor`() = runTest {
        // Autopass 2026-10-07 (AND-2, medido): nota abierta, app muerta, nota borrada por la API,
        // volver: el editor se restauraba con la nota todavía en Room y, cuando la sincronización la
        // quitaba, se quedaba abierto sobre una nota que ya no existía.
        setupSession()
        val nota = testNote(id = 6010, title = "QA_AP_Nine_N1")
        notesRepo.notesFlow.value = listOf(nota, testNote(id = 2))
        val viewModel = createViewModel()
        viewModel.startEditing(nota)
        assertTrue(viewModel.uiState.value.isEditing)

        notesRepo.notesFlow.value = listOf(testNote(id = 2))      // el pull la quita de Room

        assertFalse(viewModel.uiState.value.isEditing, "el editor sigue abierto sobre una nota borrada")
        assertNull(viewModel.uiState.value.editingNoteId)
        assertNotNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `si se estaba escribiendo en ella el editor NO se cierra`() = runTest {
        // La pareja: con cambios sin guardar, cerrar tiraría lo escrito.
        setupSession()
        val nota = testNote(id = 6010, title = "QA_AP_Nine_N1")
        notesRepo.notesFlow.value = listOf(nota, testNote(id = 2))
        val viewModel = createViewModel()
        viewModel.startEditing(nota)
        viewModel.updateEditContent("algo nuevo")

        notesRepo.notesFlow.value = listOf(testNote(id = 2))

        assertTrue(viewModel.uiState.value.isEditing)
        assertEquals("algo nuevo", viewModel.uiState.value.editContent)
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

    // ── QA-A2-01: una versión que llega del servidor con el editor abierto no se pisa ──

    @Test
    fun `abrir una nota y salir sin tocarla no la escribe - aunque llegue una version nueva`() = runTest {
        // El pull trae v2 mientras la nota está abierta. Antes, «¿hay cambios?» comparaba el búfer
        // (v1) con la fila de Room (ya v2) y al salir subía v1 encima: sin conflicto y sin avisar.
        setupSession()
        val v1 = testNote(id = 5, title = "QA", content = "v1", category = "QA_Cat")
        notesRepo.notesFlow.value = listOf(v1)
        val viewModel = createViewModel()
        viewModel.startEditing(v1)

        notesRepo.notesFlow.value = listOf(v1.copy(content = "v2 del servidor"))
        viewModel.closeEditorSaving()

        assertTrue(
            notesRepo.updateNoteCalls.isEmpty(),
            "no se tocó nada: salir no puede escribir (escribió: ${notesRepo.updateNoteCalls})"
        )
    }

    @Test
    fun `si el usuario SI escribe - salir guarda lo suyo`() = runTest {
        // La pareja negativa: sin ella, «no escribe» pasaría igual con un editor que no guarda nunca.
        setupSession()
        val v1 = testNote(id = 5, title = "QA", content = "v1", category = "QA_Cat")
        notesRepo.notesFlow.value = listOf(v1)
        val viewModel = createViewModel()
        viewModel.startEditing(v1)

        viewModel.updateEditContent("lo que escribe el usuario")
        viewModel.closeEditorSaving()

        val call = notesRepo.updateNoteCalls.single()
        assertEquals("lo que escribe el usuario", call.content)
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
    fun `saving a note that ends in conflict says so instead of Note updated`() = runTest {
        // F9 (QA 2026-11-13): el 412 deja la nota en CONFLICT y el usuario leía «Note updated».
        setupSession()
        notesRepo.conflictsToReturn = listOf(NoteConflict(note = testNote(id = 5), remoteContent = "del servidor"))
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "Old", content = "C"))
        viewModel.updateEditTitle("New title")

        viewModel.saveNote()

        assertEquals(NotesViewModel.NOTA_GUARDADA_EN_CONFLICTO, viewModel.uiState.value.snackbarMessage)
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
    fun `selecting another note while editing moves the editor to it and saves the old one`() = runTest {
        // IOS-2: en el iPad la lista y el editor están vivos a la vez; esto dejaba la lista
        // marcando B y el editor con el texto de A.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "A", content = "texto de A"))
        viewModel.updateEditContent("texto de A editado")

        viewModel.selectNote(testNote(id = 9, title = "B", content = "texto de B"))

        val state = viewModel.uiState.value
        assertEquals(9, state.editingNoteId)
        assertEquals("texto de B", state.editContent)
        // Y lo de A no se ha perdido por el camino.
        assertEquals("texto de A editado", notesRepo.updateNoteCalls.single { it.noteId == 5 }.content)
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

    // --- COMMON-5: autoguardado por inactividad -------------------------------------------------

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
        // El editor sigue abierto: autoguardar no es cerrar.
        assertTrue(viewModel.uiState.value.isEditing)
    }

    @Test
    fun `autosave of a new note creates it once and then keeps updating the same note`() = runTest {
        // El fallo caro sería duplicar: si no se adopta el id que devuelve el create, cada pausa
        // al escribir crearía OTRA nota.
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
        assertEquals(100, notesRepo.updateNoteCalls.single().noteId)
        assertEquals(100, viewModel.uiState.value.editingNoteId)
    }

    @Test
    fun `volver a un valor anterior DESPUES de un autoguardado tambien se guarda`() = runTest {
        // QA-A2-08. «¿Hay cambios?» se compara con lo que el editor abrió (QA-A2-01), pero tras un
        // autoguardado ese origen ya no es lo que hay guardado. Quitar la categoría —se guarda— y
        // devolverla dejaba el buffer igual que al abrir, así que parecía «sin cambios» y no se
        // volvía a escribir: el editor enseñaba «QA_Cat» y el servidor se quedaba sin categoría
        // (medido en el emulador el 2026-09-12).
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T", content = "c", category = "QA_Cat"))

        viewModel.updateEditCategory("")
        advanceTimeBy(2_500)
        runCurrent()
        assertEquals("", notesRepo.updateNoteCalls.single().category)

        viewModel.updateEditCategory("QA_Cat")
        advanceTimeBy(2_500)
        runCurrent()

        assertEquals(2, notesRepo.updateNoteCalls.size, "devolver el valor original es un cambio: hay que guardarlo")
        assertEquals("QA_Cat", notesRepo.updateNoteCalls.last().category)
    }

    @Test
    fun `sin tocar nada el autoguardado no escribe`() = runTest {
        // La pareja negativa: sin esto, «se guarda» pasaría igual con un código que escribiera en
        // cada pausa, que es justo lo que QA-A2-01 arregló (pisar al servidor sin que nadie toque
        // el teclado).
        setupSession()
        val viewModel = createViewModel()
        viewModel.startEditing(testNote(id = 5, title = "T", content = "c", category = "QA_Cat"))

        viewModel.updateEditCategory("QA_Cat")
        advanceTimeBy(2_500)
        runCurrent()

        assertTrue(notesRepo.updateNoteCalls.isEmpty(), "no hay nada que guardar")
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
        // Nada de snackbars mientras se escribe: quien avisa es el botón de guardar.
        assertNull(state.snackbarMessage)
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
    fun `closeEditorSaving cierra el editor y limpia el buffer`() = runTest {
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
    fun `salir del editor GUARDA lo escrito - no lo descarta`() = runTest {
        // La pareja negativa del test de arriba, y el que de verdad importa: sin esto, «el editor
        // se cierra» pasaría igual con la vieja implementación que tiraba el borrador.
        //
        // Regresión de 2026-09-02: la flecha de atrás de Android llamaba a `cancelEditing()`. Con
        // el autoguardado de 2 s eso borraba lo último escrito, y una nota NUEVA tecleada en menos
        // de dos segundos desaparecía entera —ni en Room ni en el servidor—, sin ningún aviso.
        setupSession()
        val viewModel = createViewModel()
        viewModel.startNewNote()
        viewModel.updateEditTitle("Escrita deprisa")

        viewModel.closeEditorSaving()
        runCurrent()

        assertFalse(viewModel.uiState.value.isEditing)
        assertEquals(
            listOf("Escrita deprisa"),
            notesRepo.createNoteCalls,
            "salir del editor tiene que haber CREADO la nota nueva, no tirarla"
        )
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
    fun `startNewNote still creates - it does not update the previously selected note`() = runTest {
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

    // MARK: - AND-3: cambiar de nota AUTOGUARDA el borrador

    @Test
    fun `switching to another note autosaves the pending draft`() = runTest {
        // Antes startEditing pisaba el buffer sin mirar si había una edición en curso: tocar otra
        // nota en la lista descartaba lo escrito, sin aviso y sin forma de recuperarlo.
        setupSession()
        val original = testNote(id = 1, title = "Uno", content = "contenido uno")
        notesRepo.notesFlow.value = listOf(original, testNote(id = 2, title = "Dos"))
        val viewModel = createViewModel()

        viewModel.startEditing(original)
        viewModel.updateEditContent("editado sin guardar")
        viewModel.startEditing(testNote(id = 2, title = "Dos"))

        assertEquals(
            listOf(1), notesRepo.updateNoteCalls.map { it.noteId },
            "el borrador se perdió al cambiar de nota"
        )
        assertEquals("editado sin guardar", notesRepo.updateNoteCalls.first().content)
    }

    @Test
    fun `switching notes without touching anything does not save`() = runTest {
        // Solo navegar entre notas no debe generar escrituras ni marcarlas como modificadas.
        setupSession()
        val a = testNote(id = 1, title = "Uno", content = "c1")
        notesRepo.notesFlow.value = listOf(a, testNote(id = 2, title = "Dos", content = "c2"))
        val viewModel = createViewModel()

        viewModel.startEditing(a)
        viewModel.startEditing(testNote(id = 2, title = "Dos", content = "c2"))

        assertTrue(notesRepo.updateNoteCalls.isEmpty(), "se guardó una nota que nadie tocó")
        assertTrue(notesRepo.createNoteCalls.isEmpty())
    }

    @Test
    fun `re-entering the SAME note keeps the unsaved draft`() = runTest {
        // Volver a tocar la nota que ya se está editando no puede recargarla desde disco.
        setupSession()
        val note = testNote(id = 3, title = "Tres", content = "original")
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()

        viewModel.startEditing(note)
        viewModel.updateEditContent("a medio escribir")
        viewModel.startEditing(note)

        assertEquals("a medio escribir", viewModel.uiState.value.editContent)
        assertTrue(notesRepo.updateNoteCalls.isEmpty())
    }

    @Test
    fun `starting a new note autosaves the draft in progress`() = runTest {
        setupSession()
        val note = testNote(id = 4, title = "Cuatro", content = "c")
        notesRepo.notesFlow.value = listOf(note)
        val viewModel = createViewModel()

        viewModel.startEditing(note)
        viewModel.updateEditTitle("Cuatro editado")
        viewModel.startNewNote()

        assertEquals(listOf(4), notesRepo.updateNoteCalls.map { it.noteId })
        assertEquals("", viewModel.uiState.value.editTitle)
    }

    @Test
    fun `an empty new note is not autosaved when switching away`() = runTest {
        // El servidor rechaza notas con título y contenido vacíos: no hay nada que guardar.
        setupSession()
        notesRepo.notesFlow.value = listOf(testNote(id = 5, title = "Cinco"))
        val viewModel = createViewModel()

        viewModel.startNewNote()
        viewModel.startEditing(testNote(id = 5, title = "Cinco"))

        assertTrue(notesRepo.createNoteCalls.isEmpty(), "se creó una nota vacía al cambiar")
    }
}
