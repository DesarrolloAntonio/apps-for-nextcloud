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
class ManageAttachmentsUseCaseTest {

    private lateinit var attachmentRepository: FakeAttachmentRepository
    private lateinit var useCase: ManageAttachmentsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        attachmentRepository = FakeAttachmentRepository()
        useCase = ManageAttachmentsUseCase(attachmentRepository)
    }

    // ── getAttachments ───────────────────────────────────────────────

    @Test
    fun `getAttachments delegates to repository`() = runTest {
        val attachments = listOf(testAttachment(id = 1), testAttachment(id = 2))
        attachmentRepository.getAttachmentsResult = Result.success(attachments)

        val result = useCase.getAttachments(account, boardId = 1, stackId = 10, cardId = 5)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    @Test
    fun `getAttachments when repository fails returns failure`() = runTest {
        attachmentRepository.getAttachmentsResult = Result.failure(Exception("Error"))

        val result = useCase.getAttachments(account, boardId = 1, stackId = 10, cardId = 5)

        assertTrue(result.isFailure)
    }

    // ── uploadAttachment ─────────────────────────────────────────────

    @Test
    fun `uploadAttachment with valid data succeeds`() = runTest {
        val result = useCase.uploadAttachment(
            account, boardId = 1, stackId = 10, cardId = 5,
            fileName = "report.pdf", fileData = byteArrayOf(1, 2, 3)
        )

        assertTrue(result.isSuccess)
    }

    @Test
    fun `uploadAttachment with blank fileName returns failure`() = runTest {
        val result = useCase.uploadAttachment(
            account, boardId = 1, stackId = 10, cardId = 5,
            fileName = "   ", fileData = byteArrayOf(1, 2, 3)
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(UiMessage.FILE_NAME_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `uploadAttachment with empty fileName returns failure`() = runTest {
        val result = useCase.uploadAttachment(
            account, boardId = 1, stackId = 10, cardId = 5,
            fileName = "", fileData = byteArrayOf(1, 2, 3)
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `uploadAttachment with empty fileData returns failure`() = runTest {
        val result = useCase.uploadAttachment(
            account, boardId = 1, stackId = 10, cardId = 5,
            fileName = "file.txt", fileData = byteArrayOf()
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(UiMessage.FILE_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `uploadAttachment when repository fails returns failure`() = runTest {
        attachmentRepository.uploadAttachmentResult = Result.failure(Exception("Upload failed"))

        val result = useCase.uploadAttachment(
            account, boardId = 1, stackId = 10, cardId = 5,
            fileName = "file.txt", fileData = byteArrayOf(1, 2, 3)
        )

        assertTrue(result.isFailure)
    }

    // ── deleteAttachment ─────────────────────────────────────────────

    @Test
    fun `deleteAttachment delegates to repository`() = runTest {
        val result = useCase.deleteAttachment(
            account, boardId = 1, stackId = 10, cardId = 5, attachmentId = 42
        )

        assertTrue(result.isSuccess)
    }

    @Test
    fun `deleteAttachment when repository fails returns failure`() = runTest {
        attachmentRepository.deleteAttachmentResult = Result.failure(Exception("Not found"))

        val result = useCase.deleteAttachment(
            account, boardId = 1, stackId = 10, cardId = 5, attachmentId = 42
        )

        assertTrue(result.isFailure)
    }
}
