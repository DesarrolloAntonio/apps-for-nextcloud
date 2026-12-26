package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
    private var platformClears = 0

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        boardRepository = FakeBoardRepository()
        newsRepository = FakeNewsRepository()
        useCase = SessionUseCase(
            authRepository, boardRepository, newsRepository,
            platformData = { platformClears++ },
            pendingChangesOf = { if (it == authRepository.localDataOwner) unsent else 0 },
            clearWebViewCookies = { webViewClears++ }
        )
    }

    /** The changes that the owner of what is on the device has not uploaded. */
    private var unsent = 0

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
        assertEquals(1, platformClears)
    }

    // MARK: - signInAgain

    @Test
    fun `signInAgain clears the session but keeps the local data`() = runTest {
        // The pair of `logout clears session and all caches`: after a rejected session the normal thing is to
        // sign in again with the same account, and the changes not yet uploaded have to still be there.
        useCase.signInAgain()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(0, boardRepository.clearLocalCacheCalls.size)
        assertEquals(0, newsRepository.clearLocalCacheCalls.size)
        assertEquals(0, platformClears)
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

    // MARK: - startSession

    @Test
    fun `signing in again with the same account keeps what had not been uploaded`() = runTest {
        useCase.startSession(testAccount())
        useCase.signInAgain()

        useCase.startSession(testAccount().copy(appPassword = "a new one"))

        assertEquals("a new one", authRepository.saveSessionCalls.last().appPassword)
        assertEquals(0, boardRepository.clearLocalCacheCalls.size)
        assertEquals(0, newsRepository.clearLocalCacheCalls.size)
    }

    @Test
    fun `signing in with another account after a rejected session deletes the data of the first`() = runTest {
        // Kept, the second account would see the boards of the first, and what had not been uploaded would go up
        // to its server.
        useCase.startSession(testAccount())
        useCase.signInAgain()
        var sessionsWhenCleared = -1
        boardRepository.onClearLocalCache = { sessionsWhenCleared = authRepository.saveSessionCalls.size }

        useCase.startSession(testAccount().copy(username = "another"))

        assertEquals(1, boardRepository.clearLocalCacheCalls.size)
        assertEquals(1, boardRepository.clearBoardsCacheCalls.size)
        assertEquals(1, newsRepository.clearLocalCacheCalls.size)
        assertEquals(1, platformClears)
        assertEquals(1, sessionsWhenCleared, "the new session starts the uploads, so the data has to be gone before")
    }

    @Test
    fun `with something not uploaded another account does not sign in without asking`() = runTest {
        useCase.startSession(testAccount())
        useCase.signInAgain()
        unsent = 3
        val another = testAccount().copy(username = "another")

        val failure = useCase.startSession(another).exceptionOrNull()

        val asked = assertIs<UnsentChangesException>(failure)
        assertEquals(3 to "testuser", asked.count to asked.owner.username)
        assertEquals(0, boardRepository.clearLocalCacheCalls.size, "nothing is deleted yet")
        assertEquals(testAccount(), authRepository.localDataOwner)
        assertEquals(listOf(testAccount()), authRepository.saveSessionCalls, "nor has it signed in")
        assertEquals(0, authRepository.revokedPasswords.size, "its password is still of use if the user goes on")

        useCase.startSession(another, discardUnsentChanges = true).getOrThrow()

        assertEquals(1, boardRepository.clearLocalCacheCalls.size)
        assertEquals(another, authRepository.saveSessionCalls.last())
    }

    @Test
    fun `whoever does not go on leaves no password on the server`() = runTest {
        val another = testAccount().copy(username = "another")

        useCase.giveUpSession(another)

        assertEquals(listOf(another), authRepository.revokedPasswords)
    }

    @Test
    fun `the first sign in has nothing to delete`() = runTest {
        useCase.startSession(testAccount())

        assertEquals(0, boardRepository.clearLocalCacheCalls.size)
        assertEquals(testAccount(), authRepository.saveSessionCalls.single())
    }

    @Test
    fun `after a logout there is nobody's data on the device`() = runTest {
        useCase.startSession(testAccount())

        useCase.logout()

        assertNull(authRepository.localDataOwner)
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

    // MARK: - Logout has to leave the device clean

    @Test
    fun `logout clears the per-board stacks ETags`() = runTest {
        // Those ETags live in Settings, not in Room, so clearLocalCache() does not touch them. If they
        // survived, after logging in again the server would answer 304 on an empty database and the boards
        // would look EMPTY.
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
        // The other way round, a cleanup step that needs the account finds it already dropped.
        useCase.logout()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(1, boardRepository.clearLocalCacheCalls.size)
        assertEquals(1, newsRepository.clearLocalCacheCalls.size)
    }

    @Test
    fun `signing out deletes the app password from the server`() = runTest {
        // Otherwise it would go on opening the account, and each sign-in would leave one more in the list of devices.
        val account = testAccount()
        authRepository.currentSession = account

        useCase.logout()

        assertEquals(listOf(account), authRepository.revokedPasswords)
        assertEquals(1, authRepository.clearSessionCalls.size)
    }

    @Test
    fun `a session that cannot be saved does not leave its app password behind`() = runTest {
        authRepository.saveSessionResult = Result.failure(IllegalStateException("Keychain unavailable"))

        assertTrue(useCase.startSession(testAccount()).isFailure)

        assertEquals(listOf(testAccount()), authRepository.revokedPasswords)
    }

    @Test
    fun `starting a session keeps its app password`() = runTest {
        useCase.startSession(testAccount()).getOrThrow()

        assertTrue(authRepository.revokedPasswords.isEmpty())
    }

    @Test
    fun `logout keeps clearing the rest when one step throws`() = runTest {
        // Otherwise a failure in the first step would abort all the others and leave half of the previous
        // account on disk.
        boardRepository.clearLocalCacheThrows = true

        useCase.logout()

        assertEquals(
            1, newsRepository.clearLocalCacheCalls.size,
            "a failure while cleaning Deck prevented cleaning News"
        )
        assertEquals(
            1, authRepository.clearSessionCalls.size,
            "a failure while cleaning Deck prevented closing the session"
        )
    }
}
