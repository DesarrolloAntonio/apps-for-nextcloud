package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveBoardsUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var useCase: ObserveBoardsUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        boardRepository = FakeBoardRepository()
        stackRepository = FakeStackRepository()
        useCase = ObserveBoardsUseCase(authRepository, boardRepository, stackRepository)
    }

    // ── observeAvailableBoards ───────────────────────────────────────

    @Test
    fun `observeAvailableBoards filters out archived boards`() = runTest {
        val boards = listOf(
            testBoard(id = 1, title = "Active", archived = false),
            testBoard(id = 2, title = "Archived", archived = true),
            testBoard(id = 3, title = "Also Active", archived = false)
        )
        boardRepository.boardsFlow = flowOf(boards)

        val result = useCase.observeAvailableBoards().first()

        assertEquals(2, result.size)
        assertTrue(result.all { !it.archived })
        assertEquals("Active", result[0].title)
        assertEquals("Also Active", result[1].title)
    }

    @Test
    fun `observeAvailableBoards with no session emits empty list`() = runTest {
        authRepository.currentSession = null

        val result = useCase.observeAvailableBoards().first()

        assertTrue(result.isEmpty())
    }

    // ── observeAllBoards ─────────────────────────────────────────────

    @Test
    fun `observeAllBoards includes archived boards`() = runTest {
        val boards = listOf(
            testBoard(id = 1, archived = false),
            testBoard(id = 2, archived = true)
        )
        boardRepository.boardsFlow = flowOf(boards)

        val result = useCase.observeAllBoards().first()

        assertEquals(2, result.size)
    }

    @Test
    fun `observeAllBoards with no session emits empty list`() = runTest {
        authRepository.currentSession = null

        val result = useCase.observeAllBoards().first()

        assertTrue(result.isEmpty())
    }

    // ── getBoard ─────────────────────────────────────────────────────

    @Test
    fun `getBoard returns board when session exists`() = runTest {
        boardRepository.storedBoard = testBoard(id = 5, title = "My Board")

        val result = useCase.getBoard(5)

        assertEquals("My Board", result?.title)
    }

    @Test
    fun `getBoard returns null when no session`() = runTest {
        authRepository.currentSession = null

        val result = useCase.getBoard(5)

        assertNull(result)
    }

    // ── getStacksForBoard ────────────────────────────────────────────

    @Test
    fun `getStacksForBoard returns stacks when session exists`() = runTest {
        val stacks = listOf(testStack(id = 1), testStack(id = 2))
        stackRepository.getStacksResult = Result.success(stacks)

        val result = useCase.getStacksForBoard(1)

        assertTrue(result.isSuccess)
        assertEquals(2, result.getOrThrow().size)
    }

    @Test
    fun `a board without lists is a success with an empty list`() = runTest {
        // The pair: "empty" must remain a normal case, not an error.
        stackRepository.getStacksResult = Result.success(emptyList())

        val result = useCase.getStacksForBoard(1)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun `if the read fails it is a failure - not an empty board`() = runTest {
        // This used to return `emptyList()` and the move/copy picker said "No lists
        // available": the user thought the board had no columns and went somewhere else.
        stackRepository.getStacksResult = Result.failure(Exception("Error"))

        val result = useCase.getStacksForBoard(1)

        assertTrue(result.isFailure, "a network failure must not look like an empty board")
    }

    @Test
    fun `without a session it is also a failure`() = runTest {
        authRepository.currentSession = null

        val result = useCase.getStacksForBoard(1)

        assertTrue(result.isFailure)
    }

    // ── observeStacks ────────────────────────────────────────────────

    @Test
    fun `observeStacks delegates to stackRepository`() = runTest {
        val stacks = listOf(testStack(id = 1))
        stackRepository.stacksFlow = flowOf(stacks)

        val result = useCase.observeStacks(1).first()

        assertEquals(1, result.size)
    }
}
