package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How long whoever asks for something waits, with the real configuration of the client and the clock of the test. */
@OptIn(ExperimentalCoroutinesApi::class)
class HttpClientWaitTest {

    private val url = "https://cloud.example.com/index.php/apps/deck/api/v1.1/boards"
    private var requests = 0

    private fun TestScope.client(server: MockRequestHandler): HttpClient {
        val config = MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                requests++
                server(request)
            }
        }
        return HttpClient(MockEngine(config)) { configureCommonPlugins(Json { ignoreUnknownKeys = true }) }
    }

    /** In seconds, whatever the answer is. */
    private suspend fun TestScope.waited(ask: suspend () -> Unit): Long {
        val start = currentTime
        runCatching { ask() }
        return (currentTime - start) / 1_000
    }

    /** What Nextcloud answers while it is being updated or copied. */
    private val maintenance: MockRequestHandler = {
        respond("", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.RetryAfter, "120"))
    }

    @Test
    fun `a server in maintenance does not keep a read waiting for minutes`() = runTest {
        val client = client(maintenance)
        val seconds = waited { client.get(url) }
        assertTrue(seconds <= 35, "it took $seconds s")
    }

    @Test
    fun `a server in maintenance does not keep a change waiting for minutes`() = runTest {
        val client = client(maintenance)
        val seconds = waited { client.put(url) }
        assertTrue(seconds <= 35, "it took $seconds s")
    }

    @Test
    fun `a server without the app is not asked again`() = runTest {
        val client = client { respond("", HttpStatusCode.NotFound) }.failWithoutTheApp()

        val seconds = waited { client.get(url) }

        assertEquals(1 to 0L, requests to seconds)
    }

    @Test
    fun `a server that cannot be reached is given up within the time of one request`() = runTest {
        val client = client {
            delay(10_000)
            throw ConnectTimeoutException("Connect timeout has expired")
        }
        val seconds = waited { client.get(url) }
        assertTrue(seconds <= 35, "it took $seconds s")
    }

    @Test
    fun `a server that asks for a few seconds gets them`() = runTest {
        val client = client {
            if (requests == 1) respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "5"))
            else respond("[]")
        }
        val seconds = waited { assertEquals(HttpStatusCode.OK, client.get(url).status) }
        assertEquals(2, requests)
        assertTrue(seconds in 5..10, "it took $seconds s")
    }
}
