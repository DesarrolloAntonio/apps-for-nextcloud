package com.desarrollodroide.nextcloudapps.network.ktor.api.deck

import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Where the server really answers from. The address the user typed may only be the way to it. */
class KtorNextcloudAuthApiTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val asked = mutableListOf<String>()

    /** It answers as a Nextcloud, except at the addresses of [redirects]. */
    private fun api(redirects: Map<String, String> = emptyMap()) = KtorNextcloudAuthApi(
        HttpClient(
            MockEngine { request ->
                val url = request.url.toString()
                asked += url
                redirects[url]?.let { target ->
                    return@MockEngine respond("", HttpStatusCode.MovedPermanently, headersOf(HttpHeaders.Location, target))
                }
                respond(
                    """{"installed":true,"maintenance":false,"version":"35.0.0.1","versionstring":"35.0.0",
                       "productname":"Nextcloud"}""",
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        ) { install(ContentNegotiation) { json(json) } },
        json
    )

    private suspend fun addressOf(typed: String, redirects: Map<String, String> = emptyMap()): String =
        assertIs<ServerValidationResult.Valid>(api(redirects).validateServer(typed)).serverUrl

    @Test
    fun `a server that sends to https is used over https`() = runTest {
        val redirects = mapOf(
            "http://cloud.example.com/status.php" to "https://cloud.example.com/status.php",
            "http://home.example.com/nextcloud/status.php" to "https://cloud.example.com:8443/nextcloud/status.php"
        )

        assertEquals("https://cloud.example.com", addressOf("http://cloud.example.com", redirects))
        assertEquals("https://cloud.example.com:8443/nextcloud", addressOf("http://home.example.com/nextcloud", redirects))
    }

    @Test
    fun `without a redirect the address stays as it was typed`() = runTest {
        // Also how it is written: the data on the device is recognised by it.
        for (typed in listOf("http://192.168.1.10:8080", "https://cloud.example.com:443", "https://cloud.example.com/nc")) {
            assertEquals(typed, addressOf(typed))
        }
    }

    @Test
    fun `addresses that are not a plain name are reached`() = runTest {
        for (typed in listOf("https://[2a01:db8:12::10]:8080", "https://mi_nas.example.com", "http://[::1]")) {
            assertEquals(typed, addressOf(typed))
            assertEquals("$typed/status.php", asked.last())
        }
    }

    @Test
    fun `the app password is deleted with the request that carries it`() = runTest {
        val requests = mutableListOf<HttpRequestData>()
        var status = HttpStatusCode.OK
        val client = HttpClient(MockEngine { request -> requests += request; respond("", status) })
        val api = KtorNextcloudAuthApi(client, json)

        assertTrue(api.deleteAppPassword("https://cloud.example.com", "alice", "secret"))
        val sent = requests.single()
        assertEquals(HttpMethod.Delete, sent.method)
        assertEquals("https://cloud.example.com/ocs/v2.php/core/apppassword", sent.url.toString())
        assertEquals("Basic YWxpY2U6c2VjcmV0", sent.headers[HttpHeaders.Authorization])

        status = HttpStatusCode.Unauthorized
        assertTrue(api.deleteAppPassword("https://cloud.example.com", "alice", "secret"), "it was already deleted")
        status = HttpStatusCode.InternalServerError
        assertFalse(api.deleteAppPassword("https://cloud.example.com", "alice", "secret"))
    }

    @Test
    fun `the sign-in is followed where the server sends it`() = runTest {
        // Asking whether the user has signed in is a POST, and those do not follow a redirect.
        val poll = "http://cloud.example.com/login/v2/poll"
        val redirects = mapOf(poll to "https://cloud.example.com/login/v2/poll")

        val reached = assertIs<ServerValidationResult.Valid>(api(redirects).probeLoginEndpoint(poll))

        assertEquals("https://cloud.example.com/login/v2/poll", reached.serverUrl)
        assertEquals(poll, assertIs<ServerValidationResult.Valid>(api().probeLoginEndpoint(poll)).serverUrl)
    }
}
