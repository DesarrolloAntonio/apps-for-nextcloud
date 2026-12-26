package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
}

private class FakeSecureSettings(
    private val values: MutableMap<String, String>
) : SecureSettings {
    override fun putString(key: String, value: String) { values[key] = value }
    var locked = false
    override fun getString(key: String): String? = values[key].takeIf { !locked }
    override fun remove(key: String) { values.remove(key) }
}

/** Only `getUserInfo` matters; the rest is not called in these tests. */
private class FakeAuthApi(
    private val userInfo: () -> UserInfo?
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
    ): AppPasswordResult = notUsed()
    override suspend fun getAppPasswordFromOneTime(
        serverUrl: String, username: String, oneTimePassword: String
    ): AppPasswordResult = notUsed()
    override suspend fun verifyServer(serverUrl: String): Boolean = notUsed()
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
