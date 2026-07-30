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
    fun `COMMON-13 un tablero sin listas es un exito con lista vacia`() = runTest {
        // La pareja: «vacío» tiene que seguir siendo un caso normal, no un error.
        stackRepository.getStacksResult = Result.success(emptyList())

        val result = useCase.getStacksForBoard(1)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun `COMMON-13 si falla la lectura es un fallo - no un tablero vacio`() = runTest {
        // Antes esto devolvía `emptyList()` y el selector de mover/copiar decía «No lists
        // available»: el usuario creía que el tablero no tiene columnas y se iba a otro sitio.
        stackRepository.getStacksResult = Result.failure(Exception("Error"))

        val result = useCase.getStacksForBoard(1)

        assertTrue(result.isFailure, "un fallo de red no puede parecer un tablero vacío")
    }

    @Test
    fun `COMMON-13 sin sesion tambien es un fallo`() = runTest {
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
