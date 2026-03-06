package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.model.news.NewsItemType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GetNewsItemsUseCaseTest {

    private lateinit var repository: FakeNewsRepository
    private lateinit var useCase: GetNewsItemsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeNewsRepository()
        useCase = GetNewsItemsUseCase(repository)
    }

    // MARK: - invoke (getItems)

    @Test
    fun `invoke delegates to repository with correct defaults`() = runTest {
        val items = listOf(testNewsItem(id = 1), testNewsItem(id = 2))
        repository.getItemsResult = Result.success(items)

        val result = useCase(account)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
        assertEquals(1, repository.getItemsCalls.size)
        val call = repository.getItemsCalls.first()
        assertEquals(NewsItemType.ALL, call.type)
        assertEquals(0L, call.id)
        assertEquals(-1, call.batchSize)
        assertEquals(0L, call.offset)
        assertEquals(true, call.getRead)
        assertEquals(false, call.oldestFirst)
    }

    @Test
    fun `invoke passes custom parameters correctly`() = runTest {
        repository.getItemsResult = Result.success(emptyList())

        useCase(
            account = account,
            type = NewsItemType.FEED,
            id = 42L,
            batchSize = 20,
            offset = 100L,
            getRead = false,
            oldestFirst = true
        )

        val call = repository.getItemsCalls.first()
        assertEquals(NewsItemType.FEED, call.type)
        assertEquals(42L, call.id)
        assertEquals(20, call.batchSize)
        assertEquals(100L, call.offset)
        assertEquals(false, call.getRead)
        assertEquals(true, call.oldestFirst)
    }

    @Test
    fun `invoke propagates repository failure`() = runTest {
        repository.getItemsResult = Result.failure(RuntimeException("Network error"))

        val result = useCase(account)

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }

    // MARK: - getUnreadItems

    @Test
    fun `getUnreadItems delegates to repository`() = runTest {
        val unreadItems = listOf(testNewsItem(id = 1, unread = true))
        repository.getUnreadItemsResult = Result.success(unreadItems)

        val result = useCase.getUnreadItems(account)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.size)
        assertEquals(1, repository.getUnreadItemsCalls.size)
    }

    @Test
    fun `getUnreadItems propagates failure`() = runTest {
        repository.getUnreadItemsResult = Result.failure(RuntimeException("Timeout"))

        val result = useCase.getUnreadItems(account)

        assertTrue(result.isFailure)
    }

    // MARK: - getStarredItems

    @Test
    fun `getStarredItems delegates to repository`() = runTest {
        val starredItems = listOf(testNewsItem(id = 1, starred = true))
        repository.getStarredItemsResult = Result.success(starredItems)

        val result = useCase.getStarredItems(account)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.size)
        assertEquals(1, repository.getStarredItemsCalls.size)
    }

    // MARK: - getFeedItems

    @Test
    fun `getFeedItems uses FEED type and correct feedId`() = runTest {
        repository.getItemsResult = Result.success(emptyList())

        useCase.getFeedItems(account, feedId = 42L)

        val call = repository.getItemsCalls.first()
        assertEquals(NewsItemType.FEED, call.type)
        assertEquals(42L, call.id)
    }

    // MARK: - getFolderItems

    @Test
    fun `getFolderItems uses FOLDER type and correct folderId`() = runTest {
        repository.getItemsResult = Result.success(emptyList())

        useCase.getFolderItems(account, folderId = 10L)

        val call = repository.getItemsCalls.first()
        assertEquals(NewsItemType.FOLDER, call.type)
        assertEquals(10L, call.id)
    }

    // MARK: - observe flows

    @Test
    fun `observeItems returns repository flow`() = runTest {
        val items = listOf(testNewsItem(id = 1), testNewsItem(id = 2))
        repository.observeItemsFlow = flowOf(items)

        val result = useCase.observeItems(account).first()

        assertEquals(2, result.size)
    }

    @Test
    fun `observeUnreadItems returns repository flow`() = runTest {
        val items = listOf(testNewsItem(id = 1, unread = true))
        repository.observeUnreadItemsFlow = flowOf(items)

        val result = useCase.observeUnreadItems(account).first()

        assertEquals(1, result.size)
        assertTrue(result.first().unread)
    }

    @Test
    fun `observeStarredItems returns repository flow`() = runTest {
        val items = listOf(testNewsItem(id = 1, starred = true))
        repository.observeStarredItemsFlow = flowOf(items)

        val result = useCase.observeStarredItems(account).first()

        assertEquals(1, result.size)
        assertTrue(result.first().starred)
    }

    @Test
    fun `observeStarredCount returns repository flow`() = runTest {
        repository.observeStarredCountFlow = flowOf(42)

        val result = useCase.observeStarredCount(account).first()

        assertEquals(42, result)
    }
}
