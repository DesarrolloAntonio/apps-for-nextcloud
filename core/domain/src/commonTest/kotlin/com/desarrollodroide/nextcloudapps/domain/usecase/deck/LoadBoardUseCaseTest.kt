package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoadBoardUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var preferencesRepository: FakeDeckPreferencesRepository
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var useCase: LoadBoardUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        preferencesRepository = FakeDeckPreferencesRepository()
        stackRepository = FakeStackRepository()
        useCase = LoadBoardUseCase(authRepository, preferencesRepository, stackRepository)
    }

    // ── hasLocalData ─────────────────────────────────────────────────

    @Test
    fun `hasLocalData returns true when stack repository has local cards`() = runTest {
        stackRepository.hasLocalCardsResult = true

        val result = useCase.hasLocalData(boardId = 1)

        assertTrue(result)
    }

    @Test
    fun `hasLocalData returns false when no local cards`() = runTest {
        stackRepository.hasLocalCardsResult = false

        val result = useCase.hasLocalData(boardId = 1)

        assertEquals(false, result)
    }

    // ── invoke ───────────────────────────────────────────────────────

    @Test
    fun `invoke without session returns failure`() = runTest {
        authRepository.currentSession = null

        val result = useCase(boardId = 1)

        assertTrue(result.isFailure)
        assertEquals("No active session", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke with forceRefresh always fetches stacks from server`() = runTest {
        stackRepository.hasLocalCardsResult = true
        // Set a very recent 304 timestamp (should be valid cache)
        preferencesRepository._lastBoardsSyncNotModifiedValue = Long.MAX_VALUE / 2

        val result = useCase(boardId = 1, forceRefresh = true)

        assertTrue(result.isSuccess)
        // Should have called getStacks despite valid cache
        assertEquals(1, stackRepository.getStacksCalls.size)
        assertEquals(1, stackRepository.getStacksCalls[0])
    }

    @Test
    fun `a 304 from boards does NOT excuse requesting the stacks`() = runTest {
        // This test used to say the opposite and cemented the bug. The premise was that "the ETag of
        // `/boards?details=true` covers what is inside the board". Measured against the server, it
        // does not:
        //
        //   GET /boards?details=true  → the `stacks` come **without the `cards` key**.
        //   GET /boards/{id}/stacks   → the cards come **with their `labels`**.
        //
        // Not a single card or label comes in through the response the shortcut took as sufficient.
        // The result was 0 rows in `card_label_cross_ref` forever: on Android the labels were not
        // drawn on the board cards and the filters by label and by person did not even appear.
        //
        // No heuristic is needed: `getStacks` already sends its own `If-None-Match`, so the
        // conditional request is where it has to be.
        stackRepository.hasLocalCardsResult = true
        preferencesRepository._lastBoardsSyncNotModifiedValue = 1L

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, stackRepository.getStacksCalls.size, "the stacks are the ONLY source of the labels")
    }

    @Test
    fun `invoke without local cards fetches from server even with valid cache`() = runTest {
        stackRepository.hasLocalCardsResult = false
        preferencesRepository._lastBoardsSyncNotModifiedValue = Long.MAX_VALUE / 2

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, stackRepository.getStacksCalls.size)
    }

    @Test
    fun `invoke with zero lastNotModified treats cache as invalid`() = runTest {
        stackRepository.hasLocalCardsResult = true
        preferencesRepository._lastBoardsSyncNotModifiedValue = 0L

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        // lastNotModified > 0 is false, so cache is invalid
        assertEquals(1, stackRepository.getStacksCalls.size)
    }

    @Test
    fun `invoke adds board to offline boards`() = runTest {
        val result = useCase(boardId = 42)

        assertTrue(result.isSuccess)
        // The use case calls preferencesRepository.addOfflineBoard(boardId)
        assertTrue(preferencesRepository.isOfflineBoard(42))
    }

    // ── fetchArchivedCards ───────────────────────────────────────────

    @Test
    fun `fetchArchivedCards delegates to stackRepository`() = runTest {
        val result = useCase.fetchArchivedCards(boardId = 1)

        assertTrue(result.isSuccess)
    }

    @Test
    fun `fetchArchivedCards when repository fails returns failure`() = runTest {
        stackRepository.fetchArchivedResult = Result.failure(Exception("Error"))

        val result = useCase.fetchArchivedCards(boardId = 1)

        assertTrue(result.isFailure)
    }

    // MARK: - A getStacks failure is no longer swallowed

    @Test
    fun `invoke propagates the getStacks failure when there is no local cache`() = runTest {
        // This used to ALWAYS return success: opening a board offline gave an empty screen with no
        // warning, and the ViewModel's .onFailure was dead code.
        stackRepository.hasLocalCardsResult = false
        stackRepository.getStacksResult = Result.failure(RuntimeException("offline"))

        val result = useCase(boardId = 1, forceRefresh = true)

        assertTrue(result.isFailure, "the network failure was swallowed and there is nothing to show")
        assertEquals("offline", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke stays successful when getStacks fails but there IS a local cache`() = runTest {
        // Offline-first: with data in Room, a network failure is not an error for the user.
        stackRepository.hasLocalCardsResult = true
        stackRepository.getStacksResult = Result.failure(RuntimeException("offline"))

        val result = useCase(boardId = 1, forceRefresh = true)

        assertTrue(result.isSuccess, "a network failure broke offline mode despite having a cache")
    }
}
