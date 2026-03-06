package com.desarrollodroide.nextcloudapps.domain.usecase.news

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageNewsFeedsUseCaseTest {

    private lateinit var repository: FakeNewsRepository
    private lateinit var useCase: ManageNewsFeedsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeNewsRepository()
        useCase = ManageNewsFeedsUseCase(repository)
    }

    // MARK: - getFeeds

    @Test
    fun `getFeeds returns feeds from repository`() = runTest {
        val feeds = listOf(testNewsFeed(id = 1), testNewsFeed(id = 2))
        repository.getFeedsResult = Result.success(feeds)

        val result = useCase.getFeeds(account)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
        assertEquals(1, repository.getFeedsCalls.size)
    }

    @Test
    fun `getFeeds propagates failure`() = runTest {
        repository.getFeedsResult = Result.failure(RuntimeException("Server error"))

        val result = useCase.getFeeds(account)

        assertTrue(result.isFailure)
        assertEquals("Server error", result.exceptionOrNull()?.message)
    }

    // MARK: - createFeed

    @Test
    fun `createFeed delegates url and folderId to repository`() = runTest {
        val feed = testNewsFeed(id = 10, url = "https://blog.example.com/rss")
        repository.createFeedResult = Result.success(feed)

        val result = useCase.createFeed(account, url = "https://blog.example.com/rss", folderId = 5L)

        assertTrue(result.isSuccess)
        assertEquals(10L, result.getOrNull()?.id)
        val call = repository.createFeedCalls.first()
        assertEquals("https://blog.example.com/rss", call.second)
        assertEquals(5L, call.third)
    }

    @Test
    fun `createFeed without folderId passes null`() = runTest {
        repository.createFeedResult = Result.success(testNewsFeed())

        useCase.createFeed(account, url = "https://example.com/feed")

        val call = repository.createFeedCalls.first()
        assertEquals(null, call.third)
    }

    @Test
    fun `createFeed propagates failure`() = runTest {
        repository.createFeedResult = Result.failure(RuntimeException("Invalid URL"))

        val result = useCase.createFeed(account, url = "not-a-url")

        assertTrue(result.isFailure)
    }

    // MARK: - deleteFeed

    @Test
    fun `deleteFeed delegates feedId to repository`() = runTest {
        repository.deleteFeedResult = Result.success(Unit)

        val result = useCase.deleteFeed(account, feedId = 42L)

        assertTrue(result.isSuccess)
        assertEquals(42L, repository.deleteFeedCalls.first().second)
    }

    @Test
    fun `deleteFeed propagates failure`() = runTest {
        repository.deleteFeedResult = Result.failure(RuntimeException("Not found"))

        val result = useCase.deleteFeed(account, feedId = 99L)

        assertTrue(result.isFailure)
    }

    // MARK: - moveFeed

    @Test
    fun `moveFeed delegates feedId and folderId to repository`() = runTest {
        repository.moveFeedResult = Result.success(Unit)

        val result = useCase.moveFeed(account, feedId = 10L, folderId = 5L)

        assertTrue(result.isSuccess)
        val call = repository.moveFeedCalls.first()
        assertEquals(10L, call.second)
        assertEquals(5L, call.third)
    }

    @Test
    fun `moveFeed with null folderId moves to root`() = runTest {
        repository.moveFeedResult = Result.success(Unit)

        useCase.moveFeed(account, feedId = 10L, folderId = null)

        assertEquals(null, repository.moveFeedCalls.first().third)
    }

    // MARK: - renameFeed

    @Test
    fun `renameFeed delegates feedId and title to repository`() = runTest {
        repository.renameFeedResult = Result.success(Unit)

        val result = useCase.renameFeed(account, feedId = 10L, feedTitle = "New Title")

        assertTrue(result.isSuccess)
        val call = repository.renameFeedCalls.first()
        assertEquals(10L, call.second)
        assertEquals("New Title", call.third)
    }

    // MARK: - markFeedRead

    @Test
    fun `markFeedRead delegates feedId and newestItemId to repository`() = runTest {
        repository.markFeedReadResult = Result.success(Unit)

        val result = useCase.markFeedRead(account, feedId = 10L, newestItemId = 500L)

        assertTrue(result.isSuccess)
        val call = repository.markFeedReadCalls.first()
        assertEquals(10L, call.second)
        assertEquals(500L, call.third)
    }

    @Test
    fun `markFeedRead propagates failure`() = runTest {
        repository.markFeedReadResult = Result.failure(RuntimeException("Forbidden"))

        val result = useCase.markFeedRead(account, feedId = 10L, newestItemId = 500L)

        assertTrue(result.isFailure)
    }

    // MARK: - observeFeeds

    @Test
    fun `observeFeeds returns repository flow`() = runTest {
        val feeds = listOf(testNewsFeed(id = 1), testNewsFeed(id = 2))
        repository.observeFeedsFlow = flowOf(feeds)

        val result = useCase.observeFeeds(account).first()

        assertEquals(2, result.size)
    }

    @Test
    fun `observeFeeds emits empty list when no feeds`() = runTest {
        repository.observeFeedsFlow = flowOf(emptyList())

        val result = useCase.observeFeeds(account).first()

        assertTrue(result.isEmpty())
    }
}
