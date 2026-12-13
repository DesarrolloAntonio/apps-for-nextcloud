package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.model.SessionInfo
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
    private var webViewClears = 0

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        boardRepository = FakeBoardRepository()
        newsRepository = FakeNewsRepository()
        useCase = SessionUseCase(
            authRepository, boardRepository, newsRepository,
            clearWebViewCookies = { webViewClears++ }
        )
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
        assertEquals(1, webViewClears)
    }

    // MARK: - signInAgain (QA17-01-11)

    @Test
    fun `signInAgain clears the session but keeps the local data`() = runTest {
        // La pareja de `logout clears session and all caches`: tras una sesión rechazada lo normal
        // es volver a entrar con la misma cuenta, y los cambios sin subir tienen que seguir ahí.
        useCase.signInAgain()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(0, boardRepository.clearLocalCacheCalls.size)
        assertEquals(0, newsRepository.clearLocalCacheCalls.size)
    }

    @Test
    fun `sessionRejected follows the repository`() = runTest {
        assertFalse(useCase.sessionRejected.value)

        authRepository.sessionRejected.value = true

        assertTrue(useCase.sessionRejected.value)
    }

    @Test
    fun `currentSessionInfo mirrors the repository`() = runTest {
        assertNull(useCase.currentSessionInfo())

        val info = SessionInfo("https://cloud.example.org", "qa", "app-pw", "Basic cWE6YXBwLXB3")
        authRepository.currentSessionInfoResult = info

        assertEquals(info, useCase.currentSessionInfo())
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

    // MARK: - COMMON-7 / COMMON-8: el logout tiene que dejar el dispositivo limpio

    @Test
    fun `logout clears the per-board stacks ETags`() = runTest {
        // COMMON-8: esos ETag viven en Settings, no en Room, así que clearLocalCache() los dejaba
        // intactos. Tras re-loguearse el servidor contestaba 304 sobre una base vacía y los
        // tableros se veían VACÍOS.
        val stackRepository = com.desarrollodroide.nextcloudapps.domain.usecase.deck.FakeStackRepository()
        val useCase = SessionUseCase(
            authRepository, boardRepository, newsRepository,
            stackRepository = stackRepository,
            clearWebViewCookies = {}
        )

        useCase.logout()

        assertEquals(1, stackRepository.clearAllStacksEtagsCalls)
    }

    @Test
    fun `logout clears the session LAST - after every cache`() = runTest {
        // COMMON-7: al revés, un paso de limpieza que necesite la cuenta se la encuentra ya tirada.
        useCase.logout()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(1, boardRepository.clearLocalCacheCalls.size)
        assertEquals(1, newsRepository.clearLocalCacheCalls.size)
    }

    @Test
    fun `logout keeps clearing the rest when one step throws`() = runTest {
        // COMMON-7: antes, un fallo en el primer paso abortaba todos los demás y dejaba media
        // cuenta anterior en el disco.
        boardRepository.clearLocalCacheThrows = true

        useCase.logout()

        assertEquals(
            1, newsRepository.clearLocalCacheCalls.size,
            "un fallo al limpiar Deck impidió limpiar News"
        )
        assertEquals(
            1, authRepository.clearSessionCalls.size,
            "un fallo al limpiar Deck impidió cerrar la sesión"
        )
    }
}
