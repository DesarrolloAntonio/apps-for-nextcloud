package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageCommentsUseCaseTest {

    private lateinit var commentRepository: FakeCommentRepository
    private lateinit var useCase: ManageCommentsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        commentRepository = FakeCommentRepository()
        useCase = ManageCommentsUseCase(commentRepository)
    }

    // ── getComments ──────────────────────────────────────────────────

    @Test
    fun `getComments delegates to repository with default pagination`() = runTest {
        val comments = listOf(testComment(id = 1), testComment(id = 2))
        commentRepository.getCommentsResult = Result.success(comments)

        val result = useCase.getComments(account, cardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    @Test
    fun `getComments when repository fails returns failure`() = runTest {
        commentRepository.getCommentsResult = Result.failure(Exception("Network"))

        val result = useCase.getComments(account, cardId = 1)

        assertTrue(result.isFailure)
    }

    // ── createComment ────────────────────────────────────────────────

    @Test
    fun `createComment with valid message succeeds`() = runTest {
        val result = useCase.createComment(account, cardId = 1, message = "Hello!")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `createComment with blank message returns failure`() = runTest {
        val result = useCase.createComment(account, cardId = 1, message = "   ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(UiMessage.COMMENT_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `createComment with empty message returns failure`() = runTest {
        val result = useCase.createComment(account, cardId = 1, message = "")

        assertTrue(result.isFailure)
    }

    @Test
    fun `createComment with message exceeding 1000 chars returns failure`() = runTest {
        val result = useCase.createComment(account, cardId = 1, message = "A".repeat(1001))

        assertTrue(result.isFailure)
        assertEquals(UiMessage.COMMENT_TOO_LONG.text(1000), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `createComment with message exactly 1000 chars succeeds`() = runTest {
        val result = useCase.createComment(account, cardId = 1, message = "A".repeat(1000))

        assertTrue(result.isSuccess)
    }

    @Test
    fun `createComment passes parentId when provided`() = runTest {
        // The parentId is passed through to the repository.
        // We verify the call doesn't fail when parentId is set.
        val result = useCase.createComment(account, cardId = 1, message = "Reply", parentId = 42)

        assertTrue(result.isSuccess)
    }

    // ── updateComment ────────────────────────────────────────────────

    @Test
    fun `updateComment with valid message succeeds`() = runTest {
        val result = useCase.updateComment(account, cardId = 1, commentId = 5, message = "Updated")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `updateComment with blank message returns failure`() = runTest {
        val result = useCase.updateComment(account, cardId = 1, commentId = 5, message = "  ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `updateComment with message exceeding 1000 chars returns failure`() = runTest {
        val result = useCase.updateComment(
            account, cardId = 1, commentId = 5, message = "A".repeat(1001)
        )

        assertTrue(result.isFailure)
    }

    // ── deleteComment ────────────────────────────────────────────────

    @Test
    fun `deleteComment delegates to repository`() = runTest {
        val result = useCase.deleteComment(account, cardId = 1, commentId = 5)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `deleteComment when repository fails returns failure`() = runTest {
        commentRepository.deleteCommentResult = Result.failure(Exception("Not found"))

        val result = useCase.deleteComment(account, cardId = 1, commentId = 5)

        assertTrue(result.isFailure)
    }
}
