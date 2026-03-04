package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CreateBoardUseCaseTest {

    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var useCase: CreateBoardUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        boardRepository = FakeBoardRepository()
        useCase = CreateBoardUseCase(boardRepository)
    }

    @Test
    fun `invoke with valid title and color creates board`() = runTest {
        val expectedBoard = testBoard(title = "New Board", color = "FF5733")
        boardRepository.createBoardResult = Result.success(expectedBoard)

        val result = useCase(account, "New Board", "FF5733")

        assertTrue(result.isSuccess)
        assertEquals("New Board", result.getOrNull()?.title)
    }

    @Test
    fun `invoke with blank title returns failure`() = runTest {
        val result = useCase(account, "   ", "FF5733")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Board title cannot be empty", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke with empty title returns failure`() = runTest {
        val result = useCase(account, "", "FF5733")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `invoke with title exceeding 100 chars returns failure`() = runTest {
        val longTitle = "A".repeat(101)

        val result = useCase(account, longTitle, "FF5733")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Board title cannot exceed 100 characters", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke with title exactly 100 chars succeeds`() = runTest {
        boardRepository.createBoardResult = Result.success(testBoard())

        val result = useCase(account, "A".repeat(100), "FF5733")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `invoke with invalid hex color returns failure`() = runTest {
        val result = useCase(account, "Board", "GGGGGG")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals("Color must be a valid hex color (6 characters)", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke with short hex color returns failure`() = runTest {
        val result = useCase(account, "Board", "FFF")

        assertTrue(result.isFailure)
    }

    @Test
    fun `invoke with hex color with hash returns failure`() = runTest {
        val result = useCase(account, "Board", "#FF5733")

        assertTrue(result.isFailure)
    }

    @Test
    fun `invoke with lowercase hex color succeeds`() = runTest {
        boardRepository.createBoardResult = Result.success(testBoard())

        val result = useCase(account, "Board", "ff5733")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `invoke with mixed case hex color succeeds`() = runTest {
        boardRepository.createBoardResult = Result.success(testBoard())

        val result = useCase(account, "Board", "fF57aB")

        assertTrue(result.isSuccess)
    }

    @Test
    fun `invoke when repository fails returns failure`() = runTest {
        boardRepository.createBoardResult = Result.failure(Exception("Server error"))

        val result = useCase(account, "Board", "FF5733")

        assertTrue(result.isFailure)
        assertEquals("Server error", result.exceptionOrNull()?.message)
    }
}
