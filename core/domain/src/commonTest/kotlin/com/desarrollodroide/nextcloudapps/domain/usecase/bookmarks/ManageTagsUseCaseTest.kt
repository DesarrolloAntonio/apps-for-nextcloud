package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageTagsUseCaseTest {

    private lateinit var repository: FakeBookmarksRepository
    private lateinit var useCase: ManageTagsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeBookmarksRepository()
        useCase = ManageTagsUseCase(repository)
    }

    // MARK: - getTags

    @Test
    fun `getTags delegates to repository`() = runTest {
        repository.getTagsResult = Result.success(listOf("kotlin", "android"))

        val result = useCase.getTags(account)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    // MARK: - observeTags

    @Test
    fun `observeTags returns flow from repository`() = runTest {
        repository.observeTagsFlow = flowOf(listOf("tag1", "tag2"))

        val result = useCase.observeTags(account).first()

        assertEquals(2, result.size)
    }

    // MARK: - deleteTag

    @Test
    fun `deleteTag with valid tag calls repository`() = runTest {
        val result = useCase.deleteTag(account, tag = "old-tag")

        assertTrue(result.isSuccess)
        assertEquals("old-tag", repository.deleteTagCalls.first().second)
    }

    @Test
    fun `deleteTag with blank tag returns failure`() = runTest {
        val result = useCase.deleteTag(account, tag = "")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.TAG_EMPTY.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, repository.deleteTagCalls.size)
    }

    // MARK: - renameTag

    @Test
    fun `renameTag with valid tags calls repository`() = runTest {
        val result = useCase.renameTag(account, oldTag = "old", newTag = "new")

        assertTrue(result.isSuccess)
        val call = repository.renameTagCalls.first()
        assertEquals("old", call.second)
        assertEquals("new", call.third)
    }

    @Test
    fun `renameTag with blank old tag returns failure`() = runTest {
        val result = useCase.renameTag(account, oldTag = "", newTag = "new")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.TAG_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `renameTag with blank new tag returns failure`() = runTest {
        val result = useCase.renameTag(account, oldTag = "old", newTag = "")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.TAG_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `renameTag with same tags returns failure`() = runTest {
        val result = useCase.renameTag(account, oldTag = "same", newTag = "same")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.TAG_SAME.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `renameTag with new tag too long returns failure`() = runTest {
        val result = useCase.renameTag(account, oldTag = "old", newTag = "a".repeat(256))

        assertTrue(result.isFailure)
        assertEquals(UiMessage.TAG_TOO_LONG.text(255), result.exceptionOrNull()?.uiText())
    }

    // MARK: - getBookmarksByTag

    // MARK: - getBookmarksByMultipleTags

    // MARK: - addTagsToBookmark

    @Test
    fun `addTagsToBookmark merges with existing tags`() = runTest {
        val existing = testBookmark(id = 1, tags = listOf("existing"))
        repository.getBookmarkResult = Result.success(existing)
        repository.updateBookmarkResult = Result.success(existing)

        val result = useCase.addTagsToBookmark(account, bookmarkId = 1, tags = listOf("new"))

        assertTrue(result.isSuccess)
        val updateCall = repository.updateBookmarkCalls.first()
        val requestTags = updateCall.third.tags!!
        assertTrue(requestTags.contains("existing"))
        assertTrue(requestTags.contains("new"))
    }

    @Test
    fun `addTagsToBookmark with empty tags returns failure`() = runTest {
        val result = useCase.addTagsToBookmark(account, bookmarkId = 1, tags = emptyList())

        assertTrue(result.isFailure)
        assertEquals(UiMessage.TAG_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `addTagsToBookmark propagates getBookmark failure`() = runTest {
        repository.getBookmarkResult = Result.failure(RuntimeException("Not found"))

        val result = useCase.addTagsToBookmark(account, bookmarkId = 999, tags = listOf("tag"))

        assertTrue(result.isFailure)
    }

    // MARK: - removeTagsFromBookmark
}
