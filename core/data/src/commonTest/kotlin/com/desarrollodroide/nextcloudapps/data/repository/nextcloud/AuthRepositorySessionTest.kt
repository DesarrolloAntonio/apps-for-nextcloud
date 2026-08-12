package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.data.security.SecureSettings
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.AppPasswordResult
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.UserInfo
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * QA 2026-08-11 — «sin servidor, la app te echa a la pantalla de login».
 *
 * Reportado por el usuario: tenía el Nextcloud apagado y al abrir la app apareció el login, pese a
 * ser offline-first y tener toda la caché. La cadena era:
 * `getUserInfo` se tragaba la excepción y devolvía `null` → `validateSession()` devolvía `false` →
 * `LoginViewModel.checkForSavedCredentialsAndSession()` llamaba a `clearPersistedSession()`.
 * O sea: quedarte sin red te costaba la sesión **y** lo que tuvieras pendiente de subir.
 *
 * Estos dos tests fijan la distinción que faltaba.
 */
class AuthRepositorySessionTest {

    private val account = """
        {"id":"1","serverUrl":"http://localhost","username":"u","displayName":"U",
         "email":null,"appPassword":"p","avatarUrl":null}
    """.trimIndent()

    /** El dispatcher tiene que compartir el `scheduler` de `runTest`, o salta «different schedulers». */
    private fun repo(api: NextcloudAuthApi, dispatcher: CoroutineDispatcher) = AuthRepositoryImpl(
        authApi = api,
        secureSettings = FakeSecureSettings(mutableMapOf("nextcloud_session_secure" to account)),
        networkSession = NextcloudNetworkSession(),
        ioDispatcher = dispatcher
    )

    @Test
    fun `sin poder llegar al servidor la sesion se conserva`() = runTest {
        val result = repo(
            FakeAuthApi { throw RuntimeException("Connection refused") },
            StandardTestDispatcher(testScheduler)
        ).validateSession()

        assertTrue(result, "sin red la sesión NO se puede invalidar: es una app offline-first")
    }

    @Test
    fun `si el servidor rechaza de verdad la sesion se invalida`() = runTest {
        // La pareja negativa. Sin ella, `validateSession` podría devolver `true` siempre y el test
        // de arriba seguiría pasando — pero una contraseña revocada nunca echaría al usuario.
        val result = repo(FakeAuthApi { null }, StandardTestDispatcher(testScheduler))
            .validateSession()

        assertFalse(result, "si el servidor contesta y dice que no, la sesión no vale")
    }
}

private class FakeSecureSettings(
    private val values: MutableMap<String, String>
) : SecureSettings {
    override fun putString(key: String, value: String) { values[key] = value }
    override fun getString(key: String): String? = values[key]
    override fun remove(key: String) { values.remove(key) }
    override fun clear() = values.clear()
}

/** Sólo importa `getUserInfo`; el resto no se llama en estos tests. */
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

    private fun notUsed(): Nothing = throw AssertionError("no debería llamarse en este test")
}
