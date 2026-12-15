package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Having no server must not throw the user out to the login screen.
 *
 * If `getUserInfo` turned the network failure into `null`, `validateSession()` would return `false` and
 * `LoginViewModel.checkForSavedCredentialsAndSession()` would call `clearPersistedSession()`: with their
 * Nextcloud switched off, the user would lose the session in an app that works offline.
 */
class AuthRepositorySessionTest {

    private val account = """
        {"id":"1","serverUrl":"http://localhost","username":"u","displayName":"U",
         "email":null,"appPassword":"p","avatarUrl":null}
    """.trimIndent()

    /** The dispatcher has to share the `scheduler` of `runTest`, or "different schedulers" is thrown. */
    private fun repo(api: NextcloudAuthApi, dispatcher: CoroutineDispatcher) = AuthRepositoryImpl(
        authApi = api,
        secureSettings = FakeSecureSettings(mutableMapOf("nextcloud_session_secure" to account)),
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
        // keep passing, but a revoked password would never take the user to the login.
        val result = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
            .validateSession()

        assertFalse(result, "if the server answers and says no, the session is not valid")
    }
}

private class FakeSecureSettings(
    private val values: MutableMap<String, String>
) : SecureSettings {
    override fun putString(key: String, value: String) { values[key] = value }
    override fun getString(key: String): String? = values[key]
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

    private fun notUsed(): Nothing = throw AssertionError("should not be called in this test")
}
