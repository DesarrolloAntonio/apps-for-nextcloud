package com.desarrollodroide.nextcloudapps.feature.deck.share

import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeAuthRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeBoardRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeCardRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.FakeStackRepository
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testAccount
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testBoard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testStack
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.SharedText
import com.desarrollodroide.nextcloudapps.feature.ui.components.share.parseSharedText
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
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
 * The "Add to Deck" sheet that opens when sharing from another app.
 *
 * It lives in `androidUnitTest` and not in `commonTest` because [ShareCardViewModel] is in
 * `androidMain`: iOS shares with its own extension, and commonMain only holds what iOS uses. The
 * fakes are the module's `commonTest` ones, which this source set can see.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareCardViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: FakeBoardRepository
    private lateinit var stackRepo: FakeStackRepository
    private lateinit var cardRepo: FakeCardRepository

    /** What was asked to be remembered as the destination for next time. */
    private val remembered = mutableListOf<Pair<Int, Int>>()

    private val sharedLink: SharedText = parseSharedText("Check this out https://example.com/article", "An article")!!

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository().apply { setSessionState(testAccount(username = "testuser")) }
        boardRepo = FakeBoardRepository()
        stackRepo = FakeStackRepository()
        cardRepo = FakeCardRepository()
        remembered.clear()
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1, title = "Work"))
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, title = "To do", boardId = 1, order = 0))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        shared: SharedText? = sharedLink,
        lastBoardId: Int? = null,
        lastStackId: Int? = null,
        fetchTitle: (suspend (String) -> String?)? = null,
        isOnline: () -> Boolean = { true }
    ) = ShareCardViewModel(
        shared = shared,
        sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList()),
        observeBoards = ObserveBoardsUseCase(authRepo, boardRepo, stackRepo),
        manageCards = ManageCardsUseCase(cardRepo),
        lastBoardId = lastBoardId,
        lastStackId = lastStackId,
        remember = { boardId, stackId -> remembered += boardId to stackId },
        fetchTitle = fetchTitle,
        isOnline = isOnline
    )

    private fun ShareCardViewModel.ready() = assertIs<ShareCardState.Ready>(state.value)

    // MARK: - Startup

    @Test
    fun `with nothing shared there is nothing to save`() = runTest {
        val viewModel = createViewModel(shared = null)

        assertIs<ShareCardState.NothingToSave>(viewModel.state.value)
    }

    @Test
    fun `without a session it asks to sign in and saving creates nothing`() = runTest {
        authRepo.setSessionState(null)
        val viewModel = createViewModel()

        viewModel.save()

        assertIs<ShareCardState.NotSignedIn>(viewModel.state.value)
        assertTrue(cardRepo.createCardCalls.isEmpty())
    }

    @Test
    fun `the title comes from the subject and the description is what was shared`() = runTest {
        val ready = createViewModel().ready()

        assertEquals("An article", ready.title)
        assertEquals("Check this out https://example.com/article", ready.description)
    }

    @Test
    fun `only boards where cards can be created are offered`() = runTest {
        // On a read-only board the server rejects the card, so the board is not even offered.
        val other = Owner("other", "other", "Other")
        boardRepo.boardsFlow.value = listOf(
            testBoard(id = 1, title = "Mine"),
            testBoard(id = 2, title = "Others read-only")
                .copy(owner = other, permissions = Permissions(read = true)),
            testBoard(id = 3, title = "Others editable")
                .copy(owner = other, permissions = Permissions(read = true, edit = true)),
            // The owner always can, even if the permission is not flagged.
            testBoard(id = 4, title = "Mine without permission flag").copy(permissions = Permissions(read = true))
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(1, 3, 4), ready.boards.map { it.id })
    }

    @Test
    fun `whoever signs in with their email is still the owner of their boards`() = runTest {
        authRepo.setSessionState(testAccount(username = "test@example.com").copy(userId = "testuser"))
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1).copy(permissions = Permissions(read = true)))

        assertEquals(listOf(1), createViewModel().ready().boards.map { it.id })
    }

    @Test
    fun `opens on the board and list of the last time`() = runTest {
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1), testBoard(id = 3, title = "Home"))
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, boardId = 3, order = 0),
            testStack(id = 11, boardId = 3, order = 1)
        )

        val ready = createViewModel(lastBoardId = 3, lastStackId = 11).ready()

        assertEquals(3, ready.selectedBoardId)
        assertEquals(11, ready.selectedStackId)
    }

    @Test
    fun `if the last destination is gone it opens the first one`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, order = 0),
            testStack(id = 11, order = 1)
        )

        val ready = createViewModel(lastBoardId = 99, lastStackId = 99).ready()

        assertEquals(1, ready.selectedBoardId)
        assertEquals(10, ready.selectedStackId)
    }

    @Test
    fun `deleted lists are not offered and the rest are in order`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 12, title = "Done", order = 2),
            testStack(id = 10, title = "To do", order = 0),
            testStack(id = 11, title = "Deleted", order = 1).copy(deletedAt = 1_700_000_000)
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(10, 12), ready.stacks.map { it.id })
    }

    // MARK: - Page title

    @Test
    fun `with only a URL the page title replaces the URL`() = runTest {
        val fetched = mutableListOf<String>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/article", null),
            fetchTitle = { url -> fetched += url; "Page title" }
        )

        assertEquals(listOf("https://example.com/article"), fetched)
        assertEquals("Page title", viewModel.ready().title)
    }

    @Test
    fun `if the user already touched the title the web one does not overwrite it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val viewModel = createViewModel(
            shared = parseSharedText("https://example.com/article", null),
            fetchTitle = { gate.await(); "Page title" }
        )

        viewModel.onTitleChange("My own title")
        gate.complete(Unit)

        assertEquals("My own title", viewModel.ready().title)
    }

    @Test
    fun `with a subject the title is not looked up on the web`() = runTest {
        val fetched = mutableListOf<String>()

        val viewModel = createViewModel(fetchTitle = { url -> fetched += url; "Web" })

        assertTrue(fetched.isEmpty())
        assertEquals("An article", viewModel.ready().title)
    }

    // MARK: - Save

    @Test
    fun `save creates the card in the chosen destination and remembers it`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("  Read later  ")
        viewModel.onDescriptionChange("  https://example.com/article  ")

        viewModel.save()

        val (boardId, stackId, request) = cardRepo.createCardCalls.single()
        assertEquals(1, boardId)
        assertEquals(10, stackId)
        assertEquals("Read later", request.title)
        assertEquals("https://example.com/article", request.description)
        assertEquals(listOf(1 to 10), remembered)
        assertEquals(
            ShareCardState.Saved(
                boardId = 1,
                stackId = 10,
                boardTitle = "Work",
                stackTitle = "To do",
                pending = false
            ),
            viewModel.state.value
        )
    }

    @Test
    fun `a blank description is sent as null`() = runTest {
        val viewModel = createViewModel()
        viewModel.onDescriptionChange("   ")

        viewModel.save()

        assertNull(cardRepo.createCardCalls.single().third.description)
    }

    @Test
    fun `a card that comes back with a negative id stays pending`() = runTest {
        // Negative temporary id = still in the queue, not uploaded.
        cardRepo.createCardResult = Result.success(testCard(id = -5))
        val viewModel = createViewModel()

        viewModel.save()

        assertTrue(assertIs<ShareCardState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `an empty title does not reach the server and the error is shown`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("   ")

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiMessage.CARD_TITLE_EMPTY.text(), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(cardRepo.createCardCalls.isEmpty())
        assertTrue(remembered.isEmpty())
    }

    @Test
    fun `on failure the error is shown the sheet stays open and the destination is not remembered`() = runTest {
        cardRepo.createCardResult = Result.failure(IllegalStateException("No permission on this board"))
        val viewModel = createViewModel()

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiText.Raw("No permission on this board"), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty(), "only a destination that worked is remembered")
    }

    @Test
    fun `two quick taps on save create a single card`() = runTest {
        val gate = CompletableDeferred<Unit>()
        cardRepo.createCardGate = gate
        val viewModel = createViewModel()

        viewModel.save()
        viewModel.save()

        assertTrue(viewModel.ready().isSaving)
        gate.complete(Unit)

        assertEquals(1, cardRepo.createCardCalls.size)
        assertIs<ShareCardState.Saved>(viewModel.state.value)
    }

    @Test
    fun `before saving a new boards emission updates the sheet without losing what was typed`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("What was typed")

        boardRepo.boardsFlow.value = boardRepo.boardsFlow.value + testBoard(id = 5, title = "New")

        val ready = viewModel.ready()
        assertEquals(listOf(1, 5), ready.boards.map { it.id })
        assertEquals("What was typed", ready.title)
    }

    @Test
    fun `once saved a late boards emission does not send it back to Ready`() = runTest {
        // The pair of the previous one. Going back to Ready would cancel the closing of the sheet, which would stay
        // open with nothing left to do (see ShareNoteViewModel).
        val viewModel = createViewModel()
        viewModel.save()
        assertIs<ShareCardState.Saved>(viewModel.state.value)

        boardRepo.boardsFlow.value = boardRepo.boardsFlow.value + testBoard(id = 5, title = "New")

        assertIs<ShareCardState.Saved>(viewModel.state.value)
    }

    // MARK: - Changing destination

    @Test
    fun `changing board requests the lists of the new one`() = runTest {
        boardRepo.boardsFlow.value = listOf(testBoard(id = 1), testBoard(id = 3, title = "Home"))
        val viewModel = createViewModel()

        viewModel.onBoardSelected(3)

        assertEquals(3, viewModel.ready().selectedBoardId)
        assertEquals(3, stackRepo.getStacksCalls.last())
    }

    @Test
    fun `choosing another list offers its cards and selects the first one`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(id = 10, order = 0, cards = listOf(testCard(id = 1, title = "From list 10", stackId = 10))),
            testStack(
                id = 11,
                order = 1,
                cards = listOf(
                    testCard(id = 22, title = "Second", stackId = 11, order = 1),
                    testCard(id = 21, title = "First", stackId = 11, order = 0)
                )
            )
        )
        val viewModel = createViewModel()

        viewModel.onStackSelected(11)

        val ready = viewModel.ready()
        assertEquals(listOf(21, 22), ready.cards.map { it.id })
        assertEquals(21, ready.selectedCardId)
    }

    // MARK: - "Add to card"

    @Test
    fun `archived or deleted cards are not offered for adding`() = runTest {
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10,
                cards = listOf(
                    testCard(id = 1, title = "Alive"),
                    testCard(id = 2, title = "Archived", archived = true),
                    testCard(id = 3, title = "Deleted").copy(deletedAt = 1_700_000_000)
                )
            )
        )

        val ready = createViewModel().ready()

        assertEquals(listOf(1), ready.cards.map { it.id })
    }

    @Test
    fun `adding to a card sends what is added and not the description of the device`() = runTest {
        // It may have been rewritten on the web since then, and that would be lost.
        stackRepo.stacksFlow.value = listOf(
            testStack(
                id = 10,
                title = "To do",
                cards = listOf(testCard(id = 7, title = "Readings", description = "Previous notes"))
            )
        )
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(cardRepo.createCardCalls.isEmpty(), "\"Add to card\" does not create any card")
        assertEquals(Triple(1, 10, 7), cardRepo.updateCardTargets.single())
        assertEquals(
            UpdateCardRequest(appendToDescription = "Check this out https://example.com/article"),
            cardRepo.updateCardRequests.single()
        )
        assertEquals(listOf(1 to 10), remembered)
        val saved = assertIs<ShareCardState.Saved>(viewModel.state.value)
        assertEquals("Readings", saved.cardTitle)
        assertFalse(saved.pending)
    }

    @Test
    fun `without network what was added to a card stays pending`() = runTest {
        // The update does not change the id, so without `isOnline` there would be no way to know.
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, cards = listOf(testCard(id = 7))))
        val viewModel = createViewModel(isOnline = { false })
        viewModel.onAppendingChange(true)

        viewModel.save()

        assertTrue(assertIs<ShareCardState.Saved>(viewModel.state.value).pending)
    }

    @Test
    fun `if adding to the card fails the error is shown and the destination is not remembered`() = runTest {
        cardRepo.updateCardResult = Result.failure(IllegalStateException("The card no longer exists"))
        stackRepo.stacksFlow.value = listOf(testStack(id = 10, cards = listOf(testCard(id = 7))))
        val viewModel = createViewModel()
        viewModel.onAppendingChange(true)

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiText.Raw("The card no longer exists"), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty())
    }
}
