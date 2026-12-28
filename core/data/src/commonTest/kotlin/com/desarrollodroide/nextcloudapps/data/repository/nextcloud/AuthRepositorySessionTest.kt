package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.model.AppPasswordResponse
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Not reaching the server is not the same as being rejected by it.
 *
 * If `getUserInfo` turned the network failure into `null`, `validateSession()` would return `false` and
 * `LoginViewModel` would reject a QR sign-in: a network that drops at that moment would throw away a good code,
 * which only works once.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositorySessionTest {

    private val account = """
        {"id":"1","serverUrl":"http://localhost","username":"u","displayName":"U",
         "email":null,"appPassword":"p","avatarUrl":null}
    """.trimIndent()

    /** The dispatcher has to share the `scheduler` of `runTest`, or "different schedulers" is thrown. */
    private fun repo(
        api: NextcloudAuthApi,
        dispatcher: CoroutineDispatcher,
        settings: FakeSecureSettings = FakeSecureSettings(mutableMapOf("nextcloud_session_secure" to account))
    ) = AuthRepositoryImpl(
        authApi = api,
        secureSettings = settings,
        networkSession = NextcloudNetworkSession(),
        ioDispatcher = dispatcher
    )

    @Test
    fun `when the server cannot be reached the session is kept`() = runTest {
        val result = repo(
            FakeAuthApi { throw RuntimeException("Connection refused") },
            StandardTestDispatcher(testScheduler)
        ).validateSession()

        assertTrue(result, "with no network the session must NOT be invalidated: this is an offline-first app")
    }

    @Test
    fun `if the server really rejects the session it is invalidated`() = runTest {
        // The negative pair. Without it, `validateSession` could always return `true` and the test above would
        // keep passing, but a used or revoked QR code would get into the app.
        val result = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
            .validateSession()

        assertFalse(result, "if the server answers and says no, the session is not valid")
    }

    @Test
    fun `the data on the device belongs to the stored session even if nobody wrote it down`() = runTest {
        // A session stored by a version that did not record it.
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
        val stored = assertNotNull(repository.getCurrentSession())

        repository.clearSession()

        assertFalse(repository.isLocalDataFromAnotherAccount(stored))
        val owner = assertNotNull(repository.localDataOwner())
        assertEquals(stored.username to stored.serverUrl, owner.username to owner.serverUrl)
        assertTrue(repository.isLocalDataFromAnotherAccount(stored.copy(username = "another")))
        assertTrue(repository.isLocalDataFromAnotherAccount(stored.copy(serverUrl = "https://another.example.com")))
    }

    @Test
    fun `the owner of the data is found again with its id`() = runTest {
        // News keeps its rows by the id of the account, and without it their changes would not be counted.
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
        val answer = PollResponse("https://cloud.example.com:8443", "ana@example.com", "pw")
        val account = repository.createAccountFromPollResponse(answer, "https://cloud.example.com:8443", true)

        repository.setLocalDataOwner(account)

        val owner = assertNotNull(repository.localDataOwner())
        assertEquals(
            listOf(account.id, account.username, account.serverUrl), listOf(owner.id, owner.username, owner.serverUrl)
        )
    }

    @Test
    fun `with no data left on the device it belongs to nobody`() = runTest {
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
        val stored = assertNotNull(repository.getCurrentSession())

        repository.setLocalDataOwner(null)

        assertFalse(repository.isLocalDataFromAnotherAccount(stored.copy(username = "another")))
    }

    @Test
    fun `a session that could not be read at the start is announced when it can`() = runTest {
        // iOS starts the app in the background, also before the phone has been unlocked for the first time.
        val settings = FakeSecureSettings(mutableMapOf("nextcloud_session_secure" to account)).apply { locked = true }
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler), settings)
        assertNull(repository.getCurrentSession())

        settings.locked = false
        val session = assertNotNull(repository.getCurrentSession())

        assertEquals(session, repository.sessionState.value)
        assertEquals("http://localhost", repository.currentSessionInfo()?.baseUrl)
    }

    @Test
    fun `a closed session does not come back`() = runTest {
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))

        repository.clearSession()

        assertNull(repository.getCurrentSession())
        assertNull(repository.sessionState.value)
    }

    @Test
    fun `only an app password that was created for this app is deleted from the server`() = runTest {
        // The one of a code that the user has created may be in use somewhere else.
        val api = FakeAuthApi { null }
        val repository = repo(api, StandardTestDispatcher(testScheduler))
        fun signedInWith(password: String, owns: Boolean) =
            NextcloudAccount(id = "1", serverUrl = "https://nas", username = "u", appPassword = password, ownsAppPassword = owns)

        repository.revokeAppPassword(signedInWith("mine", owns = true))
        repository.revokeAppPassword(signedInWith("of the user", owns = false))

        assertEquals(listOf("mine"), api.deletedPasswords)
        val byBrowser = repository.createAccountFromPollResponse(PollResponse("https://nas", "u", "p"), "", ownsAppPassword = true)
        assertTrue(byBrowser.ownsAppPassword)
    }

    @Test
    fun `signing out does not depend on the server`() = runTest {
        val api = FakeAuthApi { null }
        val repository = repo(api, StandardTestDispatcher(testScheduler))
        val account = NextcloudAccount(
            id = "1", serverUrl = "https://nas", username = "u", appPassword = "p", ownsAppPassword = true
        )

        api.onDelete = { throw RuntimeException("no network") }
        repository.revokeAppPassword(account)
        api.onDelete = { awaitCancellation() }
        repository.revokeAppPassword(account)

        assertEquals(2, api.deletedPasswords.size)
        assertEquals(5_000, currentTime, "the user is waiting for the session to close")
    }

    @Test
    fun `a stored session that does not say whose the app password is does not delete it`() = runTest {
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))

        assertFalse(assertNotNull(repository.getCurrentSession()).ownsAppPassword)
    }

    @Test
    fun `a server that does not know it is behind https is used over https`() = runTest {
        val repository = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
        suspend fun serverOf(answered: String, known: String) =
            repository.createAccountFromPollResponse(PollResponse(answered, "u", "p"), known, ownsAppPassword = true).serverUrl

        assertEquals("https://cloud.example.com", serverOf("http://cloud.example.com", known = "https://cloud.example.com"))
        // It is only the same address with encryption: any other is what the server says.
        assertEquals("http://nas.local", serverOf("http://nas.local", known = "https://cloud.example.com"))
        assertEquals("http://nas.local", serverOf("http://nas.local", known = "http://nas.local"))
    }

    // ── The id of the user is not what they sign in with ──

    private val ana = UserInfo(id = "ana", displayName = "Ana", email = "ana@example.com")
    private val email = "ana@example.com"

    @Test
    fun `whoever signs in with their email is known by the id of the server`() = runTest {
        val repository = repo(FakeAuthApi { ana }, StandardTestDispatcher(testScheduler))
        val answer = PollResponse("https://nas", email, "pw")

        val typing = assertIs<AuthResult.Success>(repository.loginDirect("https://nas", email, "password")).account
        val inTheBrowser = repository.createAccountFromPollResponse(answer, "https://nas", ownsAppPassword = true)

        for (account in listOf(typing, inTheBrowser)) {
            assertEquals("ana", account.uid)
            assertEquals(email, account.username, "the requests are signed with it")
            assertEquals("https://nas/index.php/avatar/ana/128", account.avatarUrl)
            repository.saveSession(account)
            val info = assertNotNull(repository.currentSessionInfo())
            assertEquals("ana" to email, info.uid to info.username)
        }
    }

    @Test
    fun `an email is only for signing in and the rows keep the owner they had`() = runTest {
        // Another one would leave what has not been uploaded without an owner.
        val answer = PollResponse("https://nas", email, "pw")
        suspend fun account(user: UserInfo?) = repo(FakeAuthApi { user }, StandardTestDispatcher(testScheduler))
            .createAccountFromPollResponse(answer, "https://nas", ownsAppPassword = true)

        val known = account(ana)
        val unknown = account(null)

        assertEquals(unknown.id to unknown.username, known.id to known.username)
        assertEquals(email, unknown.uid)
    }

    @Test
    fun `a session stored without the id of the user learns it from the server`() = runTest {
        val settings = FakeSecureSettings(mutableMapOf("nextcloud_session_secure" to account))
        val repository = repo(FakeAuthApi { ana }, StandardTestDispatcher(testScheduler), settings)
        val before = assertNotNull(repository.getCurrentSession())
        assertEquals("u", before.uid, "until then it is as it was")

        assertTrue(repository.validateSession())

        val complete = before.copy(userId = "ana", avatarUrl = "http://localhost/index.php/avatar/ana/128")
        assertEquals(complete, repository.getCurrentSession())
        assertEquals(complete, repository.sessionState.value)
        assertEquals("ana", repository.currentSessionInfo()?.uid)
        val openedAgain = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler), settings)
        assertEquals("ana", openedAgain.sessionState.value?.uid)
    }

    @Test
    fun `without an answer it goes on without the id`() = runTest {
        val answers = listOf<suspend () -> UserInfo?>({ null }, { throw RuntimeException("Connection refused") })
        for (answer in answers) {
            val repository = repo(FakeAuthApi(answer), StandardTestDispatcher(testScheduler))
            repository.validateSession()
            assertNull(assertNotNull(repository.getCurrentSession()).userId)
        }
    }

    @Test
    fun `checking the account of a code does not touch the session that is open`() = runTest {
        val repository = repo(FakeAuthApi { ana }, StandardTestDispatcher(testScheduler))
        val open = assertNotNull(repository.getCurrentSession())

        for (other in listOf(open.copy(id = "2"), open.copy(appPassword = "another"))) {
            assertTrue(repository.isAccepted(other))
        }

        assertEquals(open, repository.getCurrentSession())
        assertEquals(open, repository.sessionState.value)
    }

    @Test
    fun `a session closed while the server says who the user is does not come back`() = runTest {
        val answer = CompletableDeferred<UserInfo>()
        val repository = repo(FakeAuthApi { answer.await() }, StandardTestDispatcher(testScheduler))
        val checking = launch { repository.validateSession() }
        runCurrent()

        repository.clearSession()
        answer.complete(ana)
        checking.join()

        assertNull(repository.getCurrentSession())
        assertNull(repository.sessionState.value)
    }

    @Test
    fun `not being able to store the id does not say that the session is not valid`() = runTest {
        val settings = FakeSecureSettings(mutableMapOf("nextcloud_session_secure" to account))
        val repository = repo(FakeAuthApi { ana }, StandardTestDispatcher(testScheduler), settings)
        settings.isFull = true

        assertTrue(repository.validateSession())
    }
}

private class FakeSecureSettings(
    private val values: MutableMap<String, String>
) : SecureSettings {
    override fun putString(key: String, value: String) {
        check(!isFull) { "no room" }
        values[key] = value
    }
    var isFull = false
    var locked = false
    override fun getString(key: String): String? = values[key].takeIf { !locked }
    override fun remove(key: String) { values.remove(key) }
}

/** Who the user is, which is what matters, and any password is good. */
private class FakeAuthApi(
    private val userInfo: suspend () -> UserInfo?
) : NextcloudAuthApi {
    override suspend fun getUserInfo(
        serverUrl: String,
        username: String,
        appPassword: String
    ): UserInfo? = userInfo()

    override suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse = notUsed()
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = notUsed()
    override suspend fun getAppPassword(
        serverUrl: String, username: String, password: String
    ): AppPasswordResult = AppPasswordResult.Success(AppPasswordResponse("pw"))
    override suspend fun getAppPasswordFromOneTime(
        serverUrl: String, username: String, oneTimePassword: String
    ): AppPasswordResult = notUsed()
    override suspend fun verifyServer(serverUrl: String): Boolean = true
    override suspend fun validateServer(serverUrl: String): ServerValidationResult = notUsed()
    override suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult = notUsed()

    val deletedPasswords = mutableListOf<String>()
    var onDelete: suspend () -> Boolean = { true }
    override suspend fun deleteAppPassword(serverUrl: String, username: String, appPassword: String): Boolean {
        deletedPasswords += appPassword
        return onDelete()
    }

    private fun notUsed(): Nothing = throw AssertionError("should not be called in this test")
}
