package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GetBookmarksUseCaseTest {

    private lateinit var repository: FakeBookmarksRepository
    private lateinit var useCase: GetBookmarksUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeBookmarksRepository()
        useCase = GetBookmarksUseCase(repository)
    }

    // MARK: - invoke

    @Test
    fun `invoke returns bookmarks from repository`() = runTest {
        val bookmarks = listOf(testBookmark(id = 1), testBookmark(id = 2))
        repository.getBookmarksResult = Result.success(bookmarks)

        val result = useCase(account)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    @Test
    fun `invoke passes default parameters correctly`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase(account)

        assertEquals(1, repository.getBookmarksCalls.size)
        val call = repository.getBookmarksCalls.first()
        assertEquals(-1, call.folder)
        assertEquals(0, call.page)
        assertEquals(30, call.limit)
        assertEquals("lastmodified", call.sortBy)
        assertEquals(emptyList(), call.tags)
        assertEquals(emptyList(), call.search)
    }

    @Test
    fun `invoke passes custom parameters correctly`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase(
            account = account,
            folder = 5,
            tags = listOf("kotlin", "android"),
            page = 2,
            limit = 50,
            sortBy = "title",
            search = "test query"
        )

        val call = repository.getBookmarksCalls.first()
        assertEquals(5, call.folder)
        assertEquals(2, call.page)
        assertEquals(50, call.limit)
        assertEquals("title", call.sortBy)
        assertEquals(listOf("kotlin", "android"), call.tags)
        assertEquals(listOf("test", "query"), call.search)
    }

    @Test
    fun `invoke splits search string into terms`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase(account, search = "hello  world  test")

        val call = repository.getBookmarksCalls.first()
        assertEquals(listOf("hello", "world", "test"), call.search)
    }

    @Test
    fun `invoke with null search passes empty list`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase(account, search = null)

        val call = repository.getBookmarksCalls.first()
        assertEquals(emptyList(), call.search)
    }

    @Test
    fun `invoke propagates repository failure`() = runTest {
        repository.getBookmarksResult = Result.failure(RuntimeException("Network error"))

        val result = useCase(account)

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }

    // MARK: - observeBookmarks

    @Test
    fun `observeBookmarks returns flow from repository`() = runTest {
        val bookmarks = listOf(testBookmark(id = 1))
        repository.observeBookmarksFlow = flowOf(bookmarks)

        val result = useCase.observeBookmarks(account).first()

        assertEquals(1, result.size)
        assertEquals(1, result.first().id)
    }

    // MARK: - searchBookmarks

    @Test
    fun `searchBookmarks delegates to repository`() = runTest {
        val bookmarks = listOf(testBookmark(id = 1, title = "Found"))
        repository.searchBookmarksResult = Result.success(bookmarks)

        val result = useCase.searchBookmarks(account, "Found")

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.size)
    }

    // MARK: - getArchivedBookmarks

    @Test
    fun `getArchivedBookmarks passes archived flag`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase.getArchivedBookmarks(account)

        val call = repository.getBookmarksCalls.first()
        assertEquals(true, call.archived)
    }

    // MARK: - getUnavailableBookmarks

    @Test
    fun `getUnavailableBookmarks passes unavailable flag`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase.getUnavailableBookmarks(account)

        val call = repository.getBookmarksCalls.first()
        assertEquals(true, call.unavailable)
    }

    // MARK: - getUntaggedBookmarks

    @Test
    fun `getUntaggedBookmarks passes untagged flag`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase.getUntaggedBookmarks(account)

        val call = repository.getBookmarksCalls.first()
        assertEquals(true, call.untagged)
    }

    // MARK: - getDuplicatedBookmarks

    @Test
    fun `getDuplicatedBookmarks passes duplicated flag`() = runTest {
        repository.getBookmarksResult = Result.success(emptyList())

        useCase.getDuplicatedBookmarks(account)

        val call = repository.getBookmarksCalls.first()
        assertEquals(true, call.duplicated)
    }
}
