package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ToggleOfflineBoardUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var preferencesRepository: FakeDeckPreferencesRepository
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var useCase: ToggleOfflineBoardUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        preferencesRepository = FakeDeckPreferencesRepository()
        stackRepository = FakeStackRepository()
        useCase = ToggleOfflineBoardUseCase(authRepository, preferencesRepository, stackRepository)
    }

    @Test
    fun `invoke when currently offline removes from offline`() = runTest {
        preferencesRepository.addOfflineBoard(1)
        assertTrue(preferencesRepository.isOfflineBoard(1))

        val result = useCase(boardId = 1, isCurrentlyOffline = true)

        assertTrue(result.isSuccess)
        assertFalse(preferencesRepository.isOfflineBoard(1))
    }

    @Test
    fun `invoke when not offline downloads and adds to offline`() = runTest {
        stackRepository.refreshStacksResult = Result.success(Unit)

        val result = useCase(boardId = 1, isCurrentlyOffline = false)

        assertTrue(result.isSuccess)
        assertTrue(preferencesRepository.isOfflineBoard(1))
    }

    @Test
    fun `invoke when not offline and no session returns failure`() = runTest {
        authRepository.currentSession = null

        val result = useCase(boardId = 1, isCurrentlyOffline = false)

        assertTrue(result.isFailure)
        assertEquals("No active session", result.exceptionOrNull()?.message)
        // Should NOT have added to offline
        assertFalse(preferencesRepository.isOfflineBoard(1))
    }

    @Test
    fun `invoke when not offline and refresh fails returns failure`() = runTest {
        stackRepository.refreshStacksResult = Result.failure(Exception("Network error"))

        val result = useCase(boardId = 1, isCurrentlyOffline = false)

        assertTrue(result.isFailure)
        // Should NOT have added to offline on failure
        assertFalse(preferencesRepository.isOfflineBoard(1))
    }

    @Test
    fun `invoke removing from offline does not require session`() = runTest {
        preferencesRepository.addOfflineBoard(1)
        authRepository.currentSession = null // No session

        val result = useCase(boardId = 1, isCurrentlyOffline = true)

        // Removing doesn't need network, so should succeed
        assertTrue(result.isSuccess)
        assertFalse(preferencesRepository.isOfflineBoard(1))
    }
}
