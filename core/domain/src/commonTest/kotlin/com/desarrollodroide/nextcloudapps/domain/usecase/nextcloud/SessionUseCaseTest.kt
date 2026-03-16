package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SessionUseCaseTest {

    private lateinit var authRepository: FakeAuthRepository
    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var newsRepository: FakeNewsRepository
    private lateinit var useCase: SessionUseCase

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        boardRepository = FakeBoardRepository()
        newsRepository = FakeNewsRepository()
        useCase = SessionUseCase(authRepository, boardRepository, newsRepository)
    }

    // MARK: - getCurrentSession

    @Test
    fun `getCurrentSession returns account when logged in`() = runTest {
        val account = testAccount()
        authRepository.currentSession = account

        val result = useCase.getCurrentSession()

        assertNotNull(result)
        assertEquals("testuser", result.username)
    }

    @Test
    fun `getCurrentSession returns null when not logged in`() = runTest {
        authRepository.currentSession = null

        val result = useCase.getCurrentSession()

        assertNull(result)
    }

    // MARK: - validateSession

    @Test
    fun `validateSession returns true when session is valid`() = runTest {
        authRepository.validateSessionResult = true

        val result = useCase.validateSession()

        assertTrue(result)
    }

    @Test
    fun `validateSession returns false when session is invalid`() = runTest {
        authRepository.validateSessionResult = false

        val result = useCase.validateSession()

        assertFalse(result)
    }

    // MARK: - logout

    @Test
    fun `logout clears session and all caches`() = runTest {
        useCase.logout()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(1, boardRepository.clearLocalCacheCalls.size)
        assertEquals(1, boardRepository.clearBoardsCacheCalls.size)
        assertEquals(1, newsRepository.clearLocalCacheCalls.size)
    }

    // MARK: - clearPersistedSession

    @Test
    fun `clearPersistedSession delegates to repository`() = runTest {
        useCase.clearPersistedSession()

        assertEquals(1, authRepository.clearPersistedSessionCalls.size)
    }

    // MARK: - getSavedCredentials

    @Test
    fun `getSavedCredentials returns credentials when saved`() = runTest {
        authRepository.savedCredentials = testCredentials()

        val result = useCase.getSavedCredentials()

        assertNotNull(result)
        assertEquals("testuser", result.username)
    }

    @Test
    fun `getSavedCredentials returns null when not saved`() = runTest {
        authRepository.savedCredentials = null

        val result = useCase.getSavedCredentials()

        assertNull(result)
    }

    // MARK: - clearSavedCredentials

    @Test
    fun `clearSavedCredentials delegates to repository`() = runTest {
        useCase.clearSavedCredentials()

        assertEquals(1, authRepository.clearSavedCredentialsCalls.size)
    }
}
