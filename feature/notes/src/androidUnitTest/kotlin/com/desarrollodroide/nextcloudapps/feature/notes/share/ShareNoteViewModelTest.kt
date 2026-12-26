package com.desarrollodroide.nextcloudapps.feature.notes.share

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.FakeAuthRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.FakeNotesRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.MinimalFakeBoardRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.MinimalFakeNewsRepository
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.testAccount
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.testNote
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The "Save to Notes" sheet that opens when sharing from another app.
 *
 * It lives in `androidUnitTest` and not in `commonTest` because [ShareNoteViewModel] is in `androidMain`:
 * iOS shares with its own extension, and commonMain only holds what iOS uses. The fakes are the
 * ones from the module's `commonTest`, which this source set can see.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareNoteViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var notesRepo: FakeNotesRepository

    /** The categories that were asked to be remembered for next time. */
    private val remembered = mutableListOf<String>()

    private val sharedLink: SharedText = parseSharedText("Look at this https://example.com/article", "An article")!!

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository().apply { currentSession = testAccount() }
        notesRepo = FakeNotesRepository()
        remembered.clear()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        shared: SharedText? = sharedLink,
        lastCategory: String? = null,
        fetchTitle: (suspend (String) -> String?)? = null,
        isOnline: () -> Boolean = { true }
    ) = ShareNoteViewModel(
        shared = shared,
        sessionUseCase = SessionUseCase(authRepo, MinimalFakeBoardRepository(), MinimalFakeNewsRepository()),
        getNotes = GetNotesUseCase(notesRepo),
        manageNotes = ManageNotesUseCase(notesRepo),
        lastCategory = lastCategory,
        rememberCategory = { remembered += it },
        fetchTitle = fetchTitle,
        isOnline = isOnline
    )

    private fun ShareNoteViewModel.ready() = assertIs<ShareNoteState.Ready>(state.value)

    // MARK: - Startup

    @Test
    fun `with nothing shared there is nothing to save`() = runTest {
        assertIs<ShareNoteState.NothingToSave>(createViewModel(shared = null).state.value)
    }

    @Test
    fun `without a session it asks to sign in and saving creates nothing`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.save()

        assertIs<ShareNoteState.NotSignedIn>(viewModel.state.value)
        assertTrue(notesRepo.createNoteCalls.isEmpty())
    }

    @Test
    fun `the title comes from the subject and the content is what was shared`() = runTest {
        val ready = createViewModel().ready()

        assertEquals("An article", ready.title)
        assertEquals("Look at this https://example.com/article", ready.content)
    }

    @Test
    fun `categories come from the notes without repeats or blanks and in alphabetical order`() = runTest {
        // Offline: the categories are those of the notes already on the device.
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = "work"),
            testNote(id = 2, category = ""),
            testNote(id = 3, category = "Home"),
            testNote(id = 4, category = "work"),
            testNote(id = 5, category = "alpha")
        )

        val ready = createViewModel().ready()

        assertEquals(listOf("alpha", "Home", "work"), ready.categories)
    }

    @Test
    fun `opens on the category from last time`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Home"))

        assertEquals("Home", createViewModel(lastCategory = "Home").ready().selectedCategory)
    }

    @Test
    fun `if the category from last time no longer exists it opens with no category`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Home"))

        assertEquals(NO_CATEGORY, createViewModel(lastCategory = "Deleted").ready().selectedCategory)
    }

    @Test
    fun `with no notes at opening the category from last time is chosen when they arrive`() = runTest {
        // Room starts empty and the notes arrive later (first sync). The last-time category has to be looked for on
        // every emission, not only on the first one.
        val viewModel = createViewModel(lastCategory = "Home")

        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Home"))

        assertEquals("Home", viewModel.ready().selectedCategory)
    }

    @Test
    fun `the category the user picks is not overwritten by the last-time one when the notes arrive`() = runTest {
        // The pair of the previous one: once the user has chosen, the user's choice wins.
        val viewModel = createViewModel(lastCategory = "Home")
        viewModel.onCategorySelected("Work")

        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Home"), testNote(id = 2, category = "Work"))

        assertEquals("Work", viewModel.ready().selectedCategory)
    }

    // MARK: - Page title

    @Test
    fun `with only a URL the page title replaces the URL`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val fetched = mutableListOf<String>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/article", null),
            fetchTitle = { url -> fetched += url; gate.await(); "Page title" }
        )
        assertEquals("https://example.com/article", viewModel.ready().title)

        gate.complete(Unit)

        assertEquals(listOf("https://example.com/article"), fetched)
        assertEquals("Page title", viewModel.ready().title)
    }

    @Test
    fun `if the user has already touched the title the web one does not overwrite it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/article", null),
            fetchTitle = { gate.await(); "Page title" }
        )

        viewModel.onTitleChange("Mine")
        gate.complete(Unit)

        assertEquals("Mine", viewModel.ready().title)
    }

    // MARK: - Save

    @Test
    fun `saving creates the note in the chosen category and remembers it`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 1, category = "Home"))
        val viewModel = createViewModel()
        viewModel.onCategorySelected("Home")
        viewModel.onTitleChange("  Read later  ")

        viewModel.save()

        assertEquals(
            Triple("Read later", "Look at this https://example.com/article", "Home"),
            notesRepo.createNoteArgs.single()
        )
        assertEquals(listOf("Home"), remembered)
        assertEquals(ShareNoteState.Saved(category = "Home", pending = false), viewModel.state.value)
    }

    @Test
    fun `a note that comes back with a negative id stays pending`() = runTest {
        // Negative temporary id = still in the queue, not uploaded.
        notesRepo.createNoteResult = Result.success(testNote(id = -3))
        val viewModel = createViewModel()

        viewModel.save()

        assertTrue(assertIs<ShareNoteState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `without title or content it does not reach the repository and the error shows`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("  ")
        viewModel.onContentChange("")

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiMessage.NOTE_EMPTY.text(), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(notesRepo.createNoteCalls.isEmpty())
        assertTrue(remembered.isEmpty())
    }

    @Test
    fun `if it fails the error shows the sheet stays open and the category is not remembered`() = runTest {
        notesRepo.createNoteResult = Result.failure(IllegalStateException("Disk full"))
        val viewModel = createViewModel()

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiText.Raw("Disk full"), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty(), "only a category that worked is remembered")
    }

    @Test
    fun `before saving a Room emission updates the categories without losing what was typed`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("Typed text")

        notesRepo.notesFlow.value = listOf(testNote(id = 9, category = "Fresh"))

        val ready = viewModel.ready()
        assertEquals(listOf("Fresh"), ready.categories)
        assertEquals("Typed text", ready.title)
    }

    @Test
    fun `once saved the Room re-emission for the new note does not send it back to Ready`() = runTest {
        // The pair of the previous one: the new note makes Room emit again, and going back to Ready would cancel the
        // closing of the sheet.
        val viewModel = createViewModel()
        viewModel.save()
        assertIs<ShareNoteState.Saved>(viewModel.state.value)

        notesRepo.notesFlow.value = listOf(testNote(id = 100, title = "An article"))

        assertIs<ShareNoteState.Saved>(viewModel.state.value)
    }

    // MARK: - "Add to note"

    @Test
    fun `the list to append to is the one of the chosen category and the most recent first`() = runTest {
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, title = "Old", category = "", modified = 100L),
            testNote(id = 2, title = "New", category = "", modified = 300L),
            testNote(id = 3, title = "", category = "", modified = 200L),
            testNote(id = 4, title = "From Home", category = "Home", modified = 999L)
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(2, 3, 1), ready.notes.map { it.id })
        assertEquals("", ready.notes[1].title)
        assertEquals(2, ready.selectedNoteId)
    }

    @Test
    fun `changing category changes the list and selects its first note`() = runTest {
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, category = ""),
            testNote(id = 4, category = "Home")
        )
        val viewModel = createViewModel()

        viewModel.onCategorySelected("Home")

        assertEquals(listOf(4), viewModel.ready().notes.map { it.id })
        assertEquals(4, viewModel.ready().selectedNoteId)
    }

    @Test
    fun `searching filters by title and keeps the selected one if it is still in the list`() = runTest {
        notesRepo.notesFlow.value = listOf(
            testNote(id = 1, title = "Shopping list", modified = 300L),
            testNote(id = 2, title = "Ideas", modified = 200L),
            testNote(id = 3, title = "Monthly shopping", modified = 100L)
        )
        val viewModel = createViewModel()
        viewModel.onNoteSelected(3)

        viewModel.onQueryChange("  SHOPPING ")

        assertEquals(listOf(1, 3), viewModel.ready().notes.map { it.id })
        assertEquals(3, viewModel.ready().selectedNoteId)
    }

    @Test
    fun `appending to a note starts from the server text and only changes the content`() = runTest {
        // The cache may lack the latest thing written from the web: if there is a network, the
        // server wins. Starting from the cache would erase that.
        notesRepo.notesFlow.value = listOf(testNote(id = 5, title = "Readings", content = "the cache one"))
        notesRepo.getNoteResult = Result.success(testNote(id = 5, title = "Readings", content = "the server one"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertEquals(listOf(5), notesRepo.getNoteCalls)
        assertTrue(notesRepo.createNoteCalls.isEmpty(), "\"Add to note\" does not create any note")
        val update = notesRepo.updateNoteCalls.single()
        assertEquals(5, update.noteId)
        assertEquals("the server one\n\nLook at this https://example.com/article", update.content)
        assertNull(update.title)
        assertNull(update.category)
        assertNull(update.favorite)
        assertEquals(listOf(NO_CATEGORY), remembered)
        assertEquals(
            ShareNoteState.Saved(category = NO_CATEGORY, pending = false, noteTitle = "Readings"),
            viewModel.state.value
        )
    }

    @Test
    fun `if the server does not answer it appends to the cache text`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 5, content = "the cache one"))
        notesRepo.getNoteResult = Result.failure(IllegalStateException("No network"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertEquals(
            "the cache one\n\nLook at this https://example.com/article",
            notesRepo.updateNoteCalls.single().content
        )
    }

    @Test
    fun `what the editor saves while the server does not answer is not lost`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 5, content = "before"))
        notesRepo.getNoteResult = Result.failure(IllegalStateException("No network"))
        notesRepo.duringGetNote = { notesRepo.notesFlow.value = listOf(testNote(id = 5, content = "just typed")) }
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertEquals(
            "just typed\n\nLook at this https://example.com/article",
            notesRepo.updateNoteCalls.single().content
        )
    }

    @Test
    fun `a local note not uploaded is not requested from the server and stays pending`() = runTest {
        // Negative id = the note does not exist on the server yet: asking it makes no sense.
        notesRepo.notesFlow.value = listOf(testNote(id = -2, title = "Not uploaded", content = "local"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(notesRepo.getNoteCalls.isEmpty())
        assertEquals("local\n\nLook at this https://example.com/article", notesRepo.updateNoteCalls.single().content)
        assertTrue(assertIs<ShareNoteState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `offline the text appended to a note stays pending`() = runTest {
        // The update does not change the id, so without `isOnline` there would be no way to know.
        notesRepo.notesFlow.value = listOf(testNote(id = 5))
        val viewModel = createViewModel(isOnline = { false })
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(assertIs<ShareNoteState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `if appending to the note fails the error shows and the category is not remembered`() = runTest {
        notesRepo.notesFlow.value = listOf(testNote(id = 5))
        notesRepo.updateNoteResult = Result.failure(IllegalStateException("The note no longer exists"))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiText.Raw("The note no longer exists"), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty())
    }
}
