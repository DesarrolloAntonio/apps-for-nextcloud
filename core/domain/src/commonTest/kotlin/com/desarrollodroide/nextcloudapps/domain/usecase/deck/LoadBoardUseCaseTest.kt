package com.desarrollodroide.nextcloudapps.domain.usecase.deck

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
class LoadBoardUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var useCase: LoadBoardUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        stackRepository = FakeStackRepository()
        useCase = LoadBoardUseCase(authRepository, stackRepository)
    }

    // ── invoke ───────────────────────────────────────────────────────

    @Test
    fun `invoke without session returns failure`() = runTest {
        authRepository.currentSession = null

        val result = useCase(boardId = 1)

        assertTrue(result.isFailure)
        assertEquals(UiMessage.NOT_SIGNED_IN.text(), result.exceptionOrNull()?.uiText())
    }

    @Test
    fun `the stacks are requested even with local cards`() = runTest {
        // The board list (`GET /boards?details=true`) carries neither cards nor labels, so nothing it
        // says excuses this request. `getStacks` sends its own `If-None-Match`.
        stackRepository.hasLocalCardsResult = true

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess)
        assertEquals(1, stackRepository.getStacksCalls.size, "the stacks are the ONLY source of the labels")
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

    // ── A getStacks failure ──────────────────────────────────────────

    @Test
    fun `invoke propagates the getStacks failure when there is no local cache`() = runTest {
        // Otherwise opening a board offline would show an empty screen with no warning.
        stackRepository.hasLocalCardsResult = false
        stackRepository.getStacksResult = Result.failure(RuntimeException("offline"))

        val result = useCase(boardId = 1)

        assertTrue(result.isFailure, "the network failure was swallowed and there is nothing to show")
        assertEquals("offline", result.exceptionOrNull()?.message)
    }

    @Test
    fun `invoke stays successful when getStacks fails but there IS a local cache`() = runTest {
        // Offline-first: with data in Room, a network failure is not an error for the user.
        stackRepository.hasLocalCardsResult = true
        stackRepository.getStacksResult = Result.failure(RuntimeException("offline"))

        val result = useCase(boardId = 1)

        assertTrue(result.isSuccess, "a network failure broke offline mode despite having a cache")
    }
}
