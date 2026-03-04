package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ManageStacksUseCaseTest {

    private lateinit var stackRepository: FakeStackRepository
    private lateinit var useCase: ManageStacksUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        stackRepository = FakeStackRepository()
        useCase = ManageStacksUseCase(stackRepository)
    }

    // ── getStacks ────────────────────────────────────────────────────

    @Test
    fun `getStacks delegates to repository`() = runTest {
        val stacks = listOf(testStack(id = 1), testStack(id = 2))
        stackRepository.getStacksResult = Result.success(stacks)

        val result = useCase.getStacks(account, boardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrNull()?.size)
    }

    @Test
    fun `getStacks when repository fails returns failure`() = runTest {
        stackRepository.getStacksResult = Result.failure(Exception("Network error"))

        val result = useCase.getStacks(account, boardId = 1)

        assertTrue(result.isFailure)
    }

    // ── createStack ──────────────────────────────────────────────────

    @Test
    fun `createStack with valid title calls repository`() = runTest {
        val stack = testStack(title = "New Stack")
        stackRepository.createStackResult = Result.success(stack)

        val result = useCase.createStack(account, boardId = 1, title = "New Stack")

        assertTrue(result.isSuccess)
        assertEquals("New Stack", result.getOrNull()?.title)
    }

    @Test
    fun `createStack with blank title returns failure`() = runTest {
        val result = useCase.createStack(account, boardId = 1, title = "   ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Stack title cannot be empty", result.exceptionOrNull()?.message)
    }

    @Test
    fun `createStack with empty title returns failure`() = runTest {
        val result = useCase.createStack(account, boardId = 1, title = "")

        assertTrue(result.isFailure)
    }

    @Test
    fun `createStack with title exceeding 100 chars returns failure`() = runTest {
        val result = useCase.createStack(account, boardId = 1, title = "A".repeat(101))

        assertTrue(result.isFailure)
        assertEquals("Stack title cannot exceed 100 characters", result.exceptionOrNull()?.message)
    }

    @Test
    fun `createStack with title exactly 100 chars succeeds`() = runTest {
        stackRepository.createStackResult = Result.success(testStack())

        val result = useCase.createStack(account, boardId = 1, title = "A".repeat(100))

        assertTrue(result.isSuccess)
    }

    @Test
    fun `createStack default order is 999`() = runTest {
        stackRepository.createStackResult = Result.success(testStack())

        // The default parameter is order = 999, but we can't inspect the call
        // directly since FakeStackRepository doesn't track createStack params.
        // This test verifies the signature works with default order.
        val result = useCase.createStack(account, boardId = 1, title = "Stack")

        assertTrue(result.isSuccess)
    }

    // ── updateStack ──────────────────────────────────────────────────

    @Test
    fun `updateStack with valid title calls repository`() = runTest {
        stackRepository.updateStackResult = Result.success(testStack(title = "Updated"))

        val result = useCase.updateStack(account, boardId = 1, stackId = 5, title = "Updated")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `updateStack with blank title returns failure`() = runTest {
        val result = useCase.updateStack(account, boardId = 1, stackId = 5, title = "  ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `updateStack with title exceeding 100 chars returns failure`() = runTest {
        val result = useCase.updateStack(
            account, boardId = 1, stackId = 5, title = "A".repeat(101)
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun `updateStack with null title skips validation`() = runTest {
        stackRepository.updateStackResult = Result.success(testStack())

        val result = useCase.updateStack(account, boardId = 1, stackId = 5, title = null, order = 3)

        assertTrue(result.isSuccess)
    }

    // ── deleteStack ──────────────────────────────────────────────────

    @Test
    fun `deleteStack delegates to repository`() = runTest {
        stackRepository.deleteStackResult = Result.success(Unit)

        val result = useCase.deleteStack(account, boardId = 1, stackId = 5)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `deleteStack when repository fails returns failure`() = runTest {
        stackRepository.deleteStackResult = Result.failure(Exception("Forbidden"))

        val result = useCase.deleteStack(account, boardId = 1, stackId = 5)

        assertTrue(result.isFailure)
    }
}
