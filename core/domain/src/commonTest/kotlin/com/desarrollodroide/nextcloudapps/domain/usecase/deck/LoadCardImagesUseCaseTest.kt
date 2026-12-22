package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.ExtendedData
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
class LoadCardImagesUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var attachmentRepository: FakeAttachmentRepository
    private lateinit var useCase: LoadCardImagesUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        attachmentRepository = FakeAttachmentRepository()
        useCase = LoadCardImagesUseCase(authRepository, attachmentRepository)
    }

    @Test
    fun `invoke without session returns failure`() = runTest {
        authRepository.currentSession = null

        val result = useCase(boardId = 1, stackId = 10, cards = listOf(testCard()))

        assertTrue(result.isFailure)
        assertEquals(UiMessage.NOT_SIGNED_IN.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `invoke with empty cards list returns empty map`() = runTest {
        val result = useCase(boardId = 1, stackId = 10, cards = emptyList())

        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!.isEmpty())
    }

    @Test
    fun `invoke skips cards with zero attachmentCount`() = runTest {
        val cards = listOf(
            testCard(id = 1, attachmentCount = 0),
            testCard(id = 2, attachmentCount = null)
        )

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!.isEmpty())
        // Should NOT have called getAttachments for any card
        assertTrue(attachmentRepository.getAttachmentsCalls.isEmpty())
    }

    @Test
    fun `invoke skips cards that already have attachments loaded`() = runTest {
        val cards = listOf(
            testCard(id = 1, attachmentCount = 2, attachments = listOf(testAttachment()))
        )

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!.isEmpty())
        // Should NOT have called getAttachments since attachments already loaded
        assertTrue(attachmentRepository.getAttachmentsCalls.isEmpty())
    }

    @Test
    fun `invoke fetches attachments for cards with attachmentCount gt 0 and empty attachments`() = runTest {
        val cards = listOf(
            testCard(id = 5, attachmentCount = 2, attachments = null)
        )
        val imageAttachment = testAttachment(id = 1, cardId = 5, mimetype = "image/png")
        attachmentRepository.getAttachmentsResult = Result.success(listOf(imageAttachment))

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        assertTrue(result.isSuccess)
        val map = result.getOrNull()!!
        assertEquals(1, map.size)
        assertTrue(5 in map)
        assertEquals(1, map[5]!!.size)
    }

    @Test
    fun `invoke filters only image mimetypes`() = runTest {
        val cards = listOf(
            testCard(id = 5, attachmentCount = 3, attachments = null)
        )
        val attachments = listOf(
            testAttachment(id = 1, cardId = 5, mimetype = "image/png"),
            testAttachment(id = 2, cardId = 5, mimetype = "application/pdf"),
            testAttachment(id = 3, cardId = 5, mimetype = "image/jpeg")
        )
        attachmentRepository.getAttachmentsResult = Result.success(attachments)

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        assertTrue(result.isSuccess)
        val images = result.getOrNull()!![5]!!
        assertEquals(2, images.size)
        assertTrue(images.all { it.extendedData?.mimetype?.startsWith("image/") == true })
    }

    @Test
    fun `invoke with no image attachments does not add card to map`() = runTest {
        val cards = listOf(
            testCard(id = 5, attachmentCount = 1, attachments = null)
        )
        val attachments = listOf(
            testAttachment(id = 1, cardId = 5, mimetype = "application/pdf")
        )
        attachmentRepository.getAttachmentsResult = Result.success(attachments)

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!.isEmpty())
    }

    @Test
    fun `invoke handles attachment fetch failure gracefully per card`() = runTest {
        val cards = listOf(
            testCard(id = 5, attachmentCount = 1, attachments = null)
        )
        attachmentRepository.getAttachmentsResult = Result.failure(Exception("Network"))

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        // Should still return success with empty map (failure is logged, not propagated)
        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!.isEmpty())
    }

    @Test
    fun `invoke with attachment without extendedData filters it out`() = runTest {
        val cards = listOf(
            testCard(id = 5, attachmentCount = 1, attachments = null)
        )
        val attachmentWithoutExtData = Attachment(
            id = 1, cardId = 5, type = "deck_file", data = "file",
            lastModified = 1000, createdAt = 1000, createdBy = "user",
            deletedAt = 0, extendedData = null
        )
        attachmentRepository.getAttachmentsResult = Result.success(listOf(attachmentWithoutExtData))

        val result = useCase(boardId = 1, stackId = 10, cards = cards)

        assertTrue(result.isSuccess)
        // extendedData?.mimetype?.startsWith("image/") == true → false for null extendedData
        assertTrue(result.getOrNull()!!.isEmpty())
    }
}
