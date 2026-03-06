package com.desarrollodroide.nextcloudapps.domain.usecase.news

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageNewsItemsUseCaseTest {

    private lateinit var repository: FakeNewsRepository
    private lateinit var useCase: ManageNewsItemsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeNewsRepository()
        useCase = ManageNewsItemsUseCase(repository)
    }

    // MARK: - markItemRead

    @Test
    fun `markItemRead delegates to repository`() = runTest {
        repository.markItemReadResult = Result.success(Unit)

        val result = useCase.markItemRead(account, itemId = 42L)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.markItemReadCalls.size)
        assertEquals(42L, repository.markItemReadCalls.first().second)
    }

    @Test
    fun `markItemRead propagates failure`() = runTest {
        repository.markItemReadResult = Result.failure(RuntimeException("Network error"))

        val result = useCase.markItemRead(account, itemId = 42L)

        assertTrue(result.isFailure)
        assertEquals("Network error", result.exceptionOrNull()?.message)
    }

    // MARK: - markItemUnread

    @Test
    fun `markItemUnread delegates to repository`() = runTest {
        repository.markItemUnreadResult = Result.success(Unit)

        val result = useCase.markItemUnread(account, itemId = 42L)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.markItemUnreadCalls.size)
        assertEquals(42L, repository.markItemUnreadCalls.first().second)
    }

    // MARK: - markMultipleItemsRead

    @Test
    fun `markMultipleItemsRead delegates list to repository`() = runTest {
        repository.markMultipleItemsReadResult = Result.success(Unit)
        val ids = listOf(1L, 2L, 3L)

        val result = useCase.markMultipleItemsRead(account, itemIds = ids)

        assertTrue(result.isSuccess)
        assertEquals(ids, repository.markMultipleItemsReadCalls.first().second)
    }

    @Test
    fun `markMultipleItemsRead propagates failure`() = runTest {
        repository.markMultipleItemsReadResult = Result.failure(RuntimeException("Partial failure"))

        val result = useCase.markMultipleItemsRead(account, itemIds = listOf(1L, 2L))

        assertTrue(result.isFailure)
    }

    // MARK: - markMultipleItemsUnread

    @Test
    fun `markMultipleItemsUnread delegates list to repository`() = runTest {
        repository.markMultipleItemsUnreadResult = Result.success(Unit)
        val ids = listOf(10L, 20L)

        val result = useCase.markMultipleItemsUnread(account, itemIds = ids)

        assertTrue(result.isSuccess)
        assertEquals(ids, repository.markMultipleItemsUnreadCalls.first().second)
    }

    // MARK: - markItemStarred

    @Test
    fun `markItemStarred delegates to repository`() = runTest {
        repository.markItemStarredResult = Result.success(Unit)

        val result = useCase.markItemStarred(account, itemId = 7L)

        assertTrue(result.isSuccess)
        assertEquals(7L, repository.markItemStarredCalls.first().second)
    }

    // MARK: - markItemUnstarred

    @Test
    fun `markItemUnstarred delegates to repository`() = runTest {
        repository.markItemUnstarredResult = Result.success(Unit)

        val result = useCase.markItemUnstarred(account, itemId = 7L)

        assertTrue(result.isSuccess)
        assertEquals(7L, repository.markItemUnstarredCalls.first().second)
    }

    // MARK: - markMultipleItemsStarred

    @Test
    fun `markMultipleItemsStarred delegates list to repository`() = runTest {
        repository.markMultipleItemsStarredResult = Result.success(Unit)
        val ids = listOf(5L, 10L, 15L)

        val result = useCase.markMultipleItemsStarred(account, itemIds = ids)

        assertTrue(result.isSuccess)
        assertEquals(ids, repository.markMultipleItemsStarredCalls.first().second)
    }

    // MARK: - markMultipleItemsUnstarred

    @Test
    fun `markMultipleItemsUnstarred delegates list to repository`() = runTest {
        repository.markMultipleItemsUnstarredResult = Result.success(Unit)
        val ids = listOf(5L, 10L)

        val result = useCase.markMultipleItemsUnstarred(account, itemIds = ids)

        assertTrue(result.isSuccess)
        assertEquals(ids, repository.markMultipleItemsUnstarredCalls.first().second)
    }

    // MARK: - markAllItemsRead

    @Test
    fun `markAllItemsRead delegates newestItemId to repository`() = runTest {
        repository.markAllItemsReadResult = Result.success(Unit)

        val result = useCase.markAllItemsRead(account, newestItemId = 999L)

        assertTrue(result.isSuccess)
        assertEquals(999L, repository.markAllItemsReadCalls.first().second)
    }

    @Test
    fun `markAllItemsRead propagates failure`() = runTest {
        repository.markAllItemsReadResult = Result.failure(RuntimeException("Forbidden"))

        val result = useCase.markAllItemsRead(account, newestItemId = 999L)

        assertTrue(result.isFailure)
    }

    // MARK: - toggleItemRead (business logic)

    @Test
    fun `toggleItemRead when currently read marks item unread`() = runTest {
        repository.markItemUnreadResult = Result.success(Unit)

        val result = useCase.toggleItemRead(account, itemId = 42L, isCurrentlyRead = true)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.markItemUnreadCalls.size)
        assertEquals(0, repository.markItemReadCalls.size)
        assertEquals(42L, repository.markItemUnreadCalls.first().second)
    }

    @Test
    fun `toggleItemRead when currently unread marks item read`() = runTest {
        repository.markItemReadResult = Result.success(Unit)

        val result = useCase.toggleItemRead(account, itemId = 42L, isCurrentlyRead = false)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.markItemReadCalls.size)
        assertEquals(0, repository.markItemUnreadCalls.size)
        assertEquals(42L, repository.markItemReadCalls.first().second)
    }

    @Test
    fun `toggleItemRead propagates failure from markItemRead`() = runTest {
        repository.markItemReadResult = Result.failure(RuntimeException("Error"))

        val result = useCase.toggleItemRead(account, itemId = 42L, isCurrentlyRead = false)

        assertTrue(result.isFailure)
    }

    @Test
    fun `toggleItemRead propagates failure from markItemUnread`() = runTest {
        repository.markItemUnreadResult = Result.failure(RuntimeException("Error"))

        val result = useCase.toggleItemRead(account, itemId = 42L, isCurrentlyRead = true)

        assertTrue(result.isFailure)
    }

    // MARK: - toggleItemStarred (business logic)

    @Test
    fun `toggleItemStarred when currently starred unstarrs item`() = runTest {
        repository.markItemUnstarredResult = Result.success(Unit)

        val result = useCase.toggleItemStarred(account, itemId = 42L, isCurrentlyStarred = true)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.markItemUnstarredCalls.size)
        assertEquals(0, repository.markItemStarredCalls.size)
        assertEquals(42L, repository.markItemUnstarredCalls.first().second)
    }

    @Test
    fun `toggleItemStarred when currently unstarred stars item`() = runTest {
        repository.markItemStarredResult = Result.success(Unit)

        val result = useCase.toggleItemStarred(account, itemId = 42L, isCurrentlyStarred = false)

        assertTrue(result.isSuccess)
        assertEquals(1, repository.markItemStarredCalls.size)
        assertEquals(0, repository.markItemUnstarredCalls.size)
        assertEquals(42L, repository.markItemStarredCalls.first().second)
    }

    @Test
    fun `toggleItemStarred propagates failure from markItemStarred`() = runTest {
        repository.markItemStarredResult = Result.failure(RuntimeException("Error"))

        val result = useCase.toggleItemStarred(account, itemId = 42L, isCurrentlyStarred = false)

        assertTrue(result.isFailure)
    }

    @Test
    fun `toggleItemStarred propagates failure from markItemUnstarred`() = runTest {
        repository.markItemUnstarredResult = Result.failure(RuntimeException("Error"))

        val result = useCase.toggleItemStarred(account, itemId = 42L, isCurrentlyStarred = true)

        assertTrue(result.isFailure)
    }
}
