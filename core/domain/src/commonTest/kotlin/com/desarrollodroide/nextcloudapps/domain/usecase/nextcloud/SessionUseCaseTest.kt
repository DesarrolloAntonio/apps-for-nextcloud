package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
    private lateinit var deck: FakeOfflineModule
    private lateinit var notes: FakeOfflineModule
    private lateinit var useCase: SessionUseCase
    private var webViewClears = 0
    private var platformClears = 0

    @BeforeTest
    fun setup() {
        authRepository = FakeAuthRepository()
        deck = FakeOfflineModule("deck")
        notes = FakeOfflineModule("notes")
        useCase = SessionUseCase(
            authRepository,
            offlineModules = listOf(deck, notes),
            platformData = { platformClears++ },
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
    fun `logout clears the session and every module`() = runTest {
        useCase.logout()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(1, deck.clears)
        assertEquals(1, notes.clears)
        assertEquals(1, webViewClears)
        assertEquals(1, platformClears)
    }

    // MARK: - signInAgain

    @Test
    fun `signInAgain clears the session but keeps the local data`() = runTest {
        // The pair of `logout clears the session and every module`: after a rejected session the normal thing is to
        // sign in again with the same account, and the changes not yet uploaded have to still be there.
        useCase.signInAgain()

        assertEquals(1, authRepository.clearSessionCalls.size)
        assertEquals(0, deck.clears + notes.clears)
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
        assertEquals(0, deck.clears + notes.clears)
    }

    @Test
    fun `signing in with another account after a rejected session deletes the data of the first`() = runTest {
        // Kept, the second account would see the boards of the first, and what had not been uploaded would go up
        // to its server.
        useCase.startSession(testAccount())
        useCase.signInAgain()
        var sessionsWhenCleared = -1
        notes.onClear = { sessionsWhenCleared = authRepository.saveSessionCalls.size }

        useCase.startSession(testAccount().copy(username = "another"))

        assertEquals(listOf(1, 1), listOf(deck.clears, notes.clears))
        assertEquals(1, platformClears)
        assertEquals(1, sessionsWhenCleared, "the new session starts the uploads, so the data has to be gone before")
    }

    @Test
    fun `with something not uploaded another account does not sign in without asking`() = runTest {
        useCase.startSession(testAccount())
        useCase.signInAgain()
        // The second one is not in the queue: it waits for the user, but it would be lost all the same.
        deck.waiting = 2
        notes.waitingForTheUser = 1
        val another = testAccount().copy(username = "another")

        val failure = useCase.startSession(another).exceptionOrNull()

        val asked = assertIs<UnsentChangesException>(failure)
        assertEquals(3 to "testuser", asked.count to asked.owner.username)
        assertEquals(0, deck.clears + notes.clears, "nothing is deleted yet")
        assertEquals(testAccount(), authRepository.localDataOwner)
        assertEquals(listOf(testAccount()), authRepository.saveSessionCalls, "nor has it signed in")
        assertEquals(0, authRepository.revokedPasswords.size, "its password is still of use if the user goes on")

        useCase.startSession(another, discardUnsentChanges = true).getOrThrow()

        assertEquals(listOf(1, 1), listOf(deck.clears, notes.clears))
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

        assertEquals(0, deck.clears + notes.clears)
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

    // MARK: - Logout has to leave the device clean

    @Test
    fun `logout clears the session FIRST - before every module and before the server answers`() = runTest {
        // With the session open, a download that starts once its table is empty leaves this account on the device. The
        // server takes seconds to delete the app password.
        authRepository.currentSession = testAccount()
        val timesClosed = mutableListOf<Int>()
        deck.onClear = { timesClosed += authRepository.clearSessionCalls.size }
        notes.onClear = { timesClosed += authRepository.clearSessionCalls.size }
        authRepository.onRevoke = { timesClosed += authRepository.clearSessionCalls.size }

        useCase.logout()

        assertEquals(listOf(1, 1, 1), timesClosed)
        assertEquals(1, authRepository.clearSessionCalls.size)
    }

    @Test
    fun `if the app dies while signing out it is still known whose the data is`() = runTest {
        // It is what makes the next one to sign in delete it.
        authRepository.currentSession = testAccount()
        useCase.startSession(testAccount()).getOrThrow()
        val owners = mutableListOf<String?>()
        deck.onClear = { owners += authRepository.localDataOwner?.username }

        useCase.logout()

        assertEquals(listOf<String?>(testAccount().username), owners)
        assertNull(authRepository.localDataOwner())
    }

    @Test
    fun `leaving the screen halfway does not leave the account on the device`() = runTest {
        authRepository.currentSession = testAccount()
        useCase.startSession(testAccount()).getOrThrow()
        lateinit var screen: Job
        deck.onClear = { screen.cancel() }

        screen = launch { useCase.logout() }
        screen.join()

        assertEquals(1, notes.clears)
        assertNull(authRepository.localDataOwner())
        assertEquals(listOf(testAccount()), authRepository.revokedPasswords)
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
        deck.onClear = { throw IllegalStateException("boom") }

        useCase.logout()

        assertEquals(1, notes.clears, "a failure while cleaning Deck prevented cleaning Notes")
        assertEquals(
            1, authRepository.clearSessionCalls.size,
            "a failure while cleaning Deck prevented closing the session"
        )
    }
}
