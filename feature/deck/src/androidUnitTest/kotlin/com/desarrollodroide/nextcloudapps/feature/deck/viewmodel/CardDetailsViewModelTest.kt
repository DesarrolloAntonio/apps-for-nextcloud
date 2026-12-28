package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.domain.repository.deck.attachment.AttachmentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.DeckPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageAttachmentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCommentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.utils.PickedFile
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The files and the comments of an open card, on a network whose answers are given by hand. */
@OptIn(ExperimentalCoroutinesApi::class)
class CardDetailsViewModelTest {

    private val files = SlowAttachments()
    private val comments = SlowComments()
    private val stacks = FakeStackRepository()
    private val picture = PickedFile("photo.jpg", byteArrayOf(1))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** The board with the card open, as the screen leaves it: observed, and with its cards. */
    private fun TestScope.openBoard(): BoardContentViewModel {
        val auth = FakeAuthRepository().apply { setSessionState(testAccount()) }
        val boards = FakeBoardRepository().apply { boardById = testBoard(id = 1) }
        stacks.stacksFlow.value = listOf(testStack(id = 10, boardId = 1, cards = listOf(testCard(id = CARD))))
        val cards = FakeCardRepository()
        val sync = FakeSyncManager()
        val board = BoardContentViewModel(
            sessionUseCase = SessionUseCase(auth, offlineModules = emptyList(), clearWebViewCookies = {}),
            preferencesUseCase = DeckPreferencesUseCase(FakeDeckPreferencesRepository()),
            observeBoardsUseCase = ObserveBoardsUseCase(auth, boards, stacks),
            loadBoardUseCase = LoadBoardUseCase(auth, stacks),
            loadCardImagesUseCase = LoadCardImagesUseCase(auth, files),
            manageCardsUseCase = ManageCardsUseCase(cards),
            manageStacksUseCase = ManageStacksUseCase(stacks),
            syncPendingOperationsUseCase = SyncPendingOperationsUseCase(sync, stacks, cards, boards, comments),
            manageBoardUseCase = ManageBoardUseCase(boards, sync),
            manageCommentsUseCase = ManageCommentsUseCase(comments),
            manageAttachmentsUseCase = ManageAttachmentsUseCase(files)
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { board.uiState.collect {} }
        board.loadBoard(1)
        return board
    }

    private fun open(
        board: BoardContentViewModel,
        savedState: SavedStateHandle = SavedStateHandle(),
        io: CoroutineDispatcher = UnconfinedTestDispatcher()
    ) = CardDetailsViewModel(CARD, boardId = 1, board, savedState, io)

    // region Comments

    @Test
    fun `a reply is sent as a reply even if the comments have not arrived`() = runTest {
        val viewModel = open(openBoard())

        viewModel.changeDraft(CommentDraft("Yes", replyingTo = 7))
        viewModel.sendComment()

        assertEquals(listOf<Pair<String, Int?>>("Yes" to 7), comments.sent)
        assertEquals(CommentDraft(), viewModel.draft)
    }

    @Test
    fun `a rejected reply comes back whole`() = runTest {
        val viewModel = open(openBoard())

        viewModel.changeDraft(CommentDraft("Yes", replyingTo = 7))
        viewModel.sendComment()
        assertTrue(viewModel.isSendingComment.value)
        comments.creation.complete(Result.failure(IllegalStateException()))

        assertEquals(CommentDraft("Yes", replyingTo = 7), viewModel.draft)
        assertEquals(R.string.deck_couldnt_add_the_comment, viewModel.failure.value?.what)
        assertFalse(viewModel.isSendingComment.value)
    }

    @Test
    fun `a rejected comment does not erase the one being written`() = runTest {
        val viewModel = open(openBoard())

        viewModel.changeDraft(CommentDraft("First"))
        viewModel.sendComment()
        viewModel.changeDraft(CommentDraft("Second"))
        comments.creation.complete(Result.failure(IllegalStateException()))

        assertEquals(CommentDraft("Second"), viewModel.draft)
    }

    @Test
    fun `what is being written outlives the process`() = runTest {
        val board = openBoard()
        val savedState = SavedStateHandle()

        open(board, savedState).changeDraft(CommentDraft("Half", replyingTo = 7))

        assertEquals(CommentDraft("Half", replyingTo = 7), open(board, savedState).draft)
    }

    @Test
    fun `the comment that is being answered can be deleted meanwhile`() = runTest {
        val viewModel = open(openBoard())

        viewModel.changeDraft(CommentDraft("Yes", replyingTo = 7))
        viewModel.deleteComment(7)

        assertEquals(CommentDraft("Yes"), viewModel.draft)
    }

    // endregion

    // region Files

    @Test
    fun `a file is read outside the main thread and it already counts as uploading`() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val viewModel = open(openBoard(), io = io)
        var isRead = false

        viewModel.upload {
            isRead = true
            picture
        }

        assertFalse(isRead, "it was read before leaving the main thread")
        assertTrue(viewModel.isUploading.value)
        testScheduler.advanceUntilIdle()
        assertTrue(isRead)
        assertTrue(viewModel.isUploading.value, "it has been read but not uploaded")
        files.upload.complete(Result.success(file(id = 3)))
        testScheduler.advanceUntilIdle()
        assertFalse(viewModel.isUploading.value)
    }

    @Test
    fun `the file appears when it is uploaded though the tab was opened before`() = runTest {
        val viewModel = open(openBoard())

        viewModel.upload { picture }
        // The tab is opened again, as when the device is turned.
        viewModel.openFiles()
        files.list.complete(Result.success(listOf(file(id = 1))))
        files.upload.complete(Result.success(file(id = 3)))

        assertEquals(listOf(1, 3), viewModel.files.value.items.map { it.id })
    }

    @Test
    fun `an answer from before the upload does not take the new file away`() = runTest {
        val viewModel = open(openBoard())

        viewModel.openFiles()
        viewModel.upload { picture }
        files.upload.complete(Result.success(file(id = 3)))
        files.list.complete(Result.success(listOf(file(id = 1))))

        assertEquals(listOf(1, 3), viewModel.files.value.items.map { it.id })
    }

    @Test
    fun `leaving the card does not stop the upload`() = runTest {
        val viewModel = open(openBoard(), io = StandardTestDispatcher(testScheduler))
        val screen = ViewModelStore().apply { put("card", viewModel) }

        viewModel.upload { picture }
        screen.clear()
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("photo.jpg"), files.uploaded)
    }

    @Test
    fun `a file goes to the board of its card even if another one is opened while it is read`() = runTest {
        val board = openBoard()
        val viewModel = open(board, io = StandardTestDispatcher(testScheduler))

        viewModel.upload { picture }
        stacks.stacksFlow.value = listOf(testStack(id = 20, boardId = 2))
        board.loadBoard(2)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(Triple(1, 10, CARD)), files.destinations)
        assertNull(viewModel.failure.value)
    }

    @Test
    fun `a file that cannot be read is said and nothing is uploaded`() = runTest {
        val viewModel = open(openBoard())

        viewModel.upload { null }
        assertEquals(CardFailure(null, R.string.deck_couldnt_read_that_file), viewModel.failure.value)
        viewModel.clearFailure()
        viewModel.upload { throw SecurityException() }
        assertEquals(CardFailure(null, R.string.deck_couldnt_read_that_file), viewModel.failure.value)

        assertTrue(files.uploaded.isEmpty())
        assertFalse(viewModel.isUploading.value)
    }

    @Test
    fun `the files of Deck and the shared ones have their own numbers`() = runTest {
        val viewModel = open(openBoard())
        val shared = file(id = 1, type = "file")
        files.list.complete(Result.success(listOf(file(id = 1), shared)))
        viewModel.openFiles()

        viewModel.deleteFile(shared)

        assertEquals(listOf(1 to "file"), files.deleted)
        assertEquals(listOf(file(id = 1)), viewModel.files.value.items)
    }

    @Test
    fun `when it cannot be asked for again what there was stays`() = runTest {
        val viewModel = open(openBoard())
        files.list.complete(Result.success(listOf(file(id = 1))))
        viewModel.openFiles()
        files.list = CompletableDeferred()

        viewModel.openFiles()
        assertFalse(viewModel.files.value.showsSpinner)
        files.list.complete(Result.failure(IllegalStateException()))

        assertEquals(listOf(1), viewModel.files.value.items.map { it.id })
        assertTrue(viewModel.files.value.loadFailed)
        assertNull(viewModel.failure.value)
    }

    // endregion

    private companion object {
        const val CARD = 5
    }
}

private fun file(id: Int, type: String = "deck_file") = Attachment(
    id = id,
    cardId = 5,
    type = type,
    data = "$type $id",
    lastModified = 0,
    createdAt = 0,
    createdBy = "testuser"
)

private class SlowAttachments(
    private val fake: FakeAttachmentRepository = FakeAttachmentRepository()
) : AttachmentRepository by fake {
    var list = CompletableDeferred<Result<List<Attachment>>>()
    val upload = CompletableDeferred<Result<Attachment>>()
    val uploaded = mutableListOf<String>()
    /** The board, the list and the card of each one of [uploaded]. */
    val destinations = mutableListOf<Triple<Int, Int, Int>>()
    val deleted = mutableListOf<Pair<Int, String>>()

    override suspend fun getAttachments(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) =
        list.await()

    override suspend fun uploadAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> {
        uploaded += fileName
        destinations += Triple(boardId, stackId, cardId)
        return upload.await()
    }

    override suspend fun deleteAttachment(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        attachmentId: Int,
        type: String
    ): Result<Unit> {
        deleted += attachmentId to type
        return Result.success(Unit)
    }
}

private class SlowComments(
    private val fake: FakeCommentRepository = FakeCommentRepository()
) : CommentRepository by fake {
    val creation = CompletableDeferred<Result<Comment>>()
    val sent = mutableListOf<Pair<String, Int?>>()

    override suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int?
    ): Result<Comment> {
        sent += message to parentId
        return creation.await()
    }
}
