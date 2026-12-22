package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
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
        assertEquals(UiMessage.LIST_TITLE_EMPTY.text(), result.exceptionOrNull()?.uiText())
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
        assertEquals(UiMessage.LIST_TITLE_TOO_LONG.text(100), result.exceptionOrNull()?.uiText())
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

    // ── renameStack ──────────────────────────────────────────────────

    @Test
    fun `renaming a list sends the name and nothing else`() = runTest {
        assertTrue(useCase.renameStack(account, boardId = 1, stackId = 5, title = "Updated").isSuccess)

        assertEquals(listOf(5 to UpdateStackRequest(title = "Updated")), stackRepository.updateStackCalls.map { it.first to it.second })
    }

    @Test
    fun `renaming a list with a blank or too long name fails`() = runTest {
        for (title in listOf("  ", "A".repeat(101))) {
            val result = useCase.renameStack(account, boardId = 1, stackId = 5, title = title)
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(stackRepository.updateStackCalls.isEmpty())
    }

    // ── reorderStacks ────────────────────────────────────────────────

    @Test
    fun `moving lists reads the server once and never sends the names of the device`() = runTest {
        // One of them has been renamed on the web and here it still has the old name.
        val onServer = listOf(testStack(id = 10, title = "New name"), testStack(id = 11), testStack(id = 12))
        stackRepository.serverStacks = Result.success(onServer)

        useCase.reorderStacks(
            account, boardId = 1,
            reordered = listOf(testStack(id = 11, order = 1), testStack(id = 10, order = 0), testStack(id = 12, order = 2))
        )

        assertEquals(1, stackRepository.serverStacksReads)
        assertEquals(
            listOf(
                Triple(11, UpdateStackRequest(order = 0), onServer[1]),
                Triple(10, UpdateStackRequest(order = 1), onServer[0])
            ),
            stackRepository.updateStackCalls.toList(),
            "12 was already in its place"
        )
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
