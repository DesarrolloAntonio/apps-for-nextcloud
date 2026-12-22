package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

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
class ManageBookmarksUseCaseTest {

    private lateinit var repository: FakeBookmarksRepository
    private lateinit var useCase: ManageBookmarksUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeBookmarksRepository()
        useCase = ManageBookmarksUseCase(repository)
    }

    // MARK: - createBookmark

    @Test
    fun `createBookmark with valid url calls repository`() = runTest {
        val bookmark = testBookmark(url = "https://kotlin.dev")
        repository.createBookmarkResult = Result.success(bookmark)

        val result = useCase.createBookmark(account, url = "https://kotlin.dev", title = "Kotlin")

        assertTrue(result.isSuccess)
        assertEquals(1, repository.createBookmarkCalls.size)
    }

    @Test
    fun `createBookmark with blank url returns failure`() = runTest {
        val result = useCase.createBookmark(account, url = "")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOOKMARK_URL_EMPTY.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, repository.createBookmarkCalls.size)
    }

    @Test
    fun `createBookmark with invalid url returns failure`() = runTest {
        val result = useCase.createBookmark(account, url = "not-a-url")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOOKMARK_URL_NOT_VALID.text(), result.exceptionOrNull()?.uiText())
        assertEquals(0, repository.createBookmarkCalls.size)
    }

    @Test
    fun `createBookmark with title too long returns failure`() = runTest {
        val longTitle = "a".repeat(1025)

        val result = useCase.createBookmark(account, url = "https://example.com", title = longTitle)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOOKMARK_TITLE_TOO_LONG.text(1024), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `createBookmark propagates repository failure`() = runTest {
        repository.createBookmarkResult = Result.failure(RuntimeException("Server error"))

        val result = useCase.createBookmark(account, url = "https://example.com")

        assertTrue(result.isFailure)
        assertEquals("Server error", result.exceptionOrNull()?.message)
    }

    // MARK: - updateBookmark

    @Test
    fun `updateBookmark with valid data calls repository`() = runTest {
        val updated = testBookmark(title = "Updated")
        repository.updateBookmarkResult = Result.success(updated)

        val result = useCase.updateBookmark(account, bookmarkId = 1, title = "Updated")

        assertTrue(result.isSuccess)
        assertEquals(1, repository.updateBookmarkCalls.size)
    }

    @Test
    fun `updateBookmark with blank url returns failure`() = runTest {
        val result = useCase.updateBookmark(account, bookmarkId = 1, url = "")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOOKMARK_URL_EMPTY.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `updateBookmark with invalid url returns failure`() = runTest {
        val result = useCase.updateBookmark(account, bookmarkId = 1, url = "bad-url")

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOOKMARK_URL_NOT_VALID.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `updateBookmark with title too long returns failure`() = runTest {
        val longTitle = "a".repeat(1025)

        val result = useCase.updateBookmark(account, bookmarkId = 1, title = longTitle)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.BOOKMARK_TITLE_TOO_LONG.text(1024), result.exceptionOrNull()?.uiText())
    }

    // MARK: - deleteBookmark

    @Test
    fun `deleteBookmark calls repository`() = runTest {
        val result = useCase.deleteBookmark(account, bookmarkId = 42)

        assertTrue(result.isSuccess)
        assertEquals(42, repository.deleteBookmarkCalls.first().second)
    }

    // MARK: - quickCreateBookmark

    // MARK: - clickBookmark

    @Test
    fun `clickBookmark delegates to repository`() = runTest {
        val result = useCase.clickBookmark(account, url = "https://clicked.com")

        assertTrue(result.isSuccess)
        assertEquals("https://clicked.com", repository.clickBookmarkCalls.first().second)
    }
}
