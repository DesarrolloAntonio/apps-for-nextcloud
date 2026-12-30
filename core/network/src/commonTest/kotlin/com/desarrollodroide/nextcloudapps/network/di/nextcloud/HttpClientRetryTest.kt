package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckAttachmentsApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.time.Duration.Companion.minutes

/** The client every API shares, with its real configuration and a server that does what each test needs. */
class HttpClientRetryTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val url = "https://cloud.example.com/index.php/apps/notes/api/v1/notes"
    private var requests = 0

    /** The engine shares the clock of the test, or the timeouts would expire on their own. */
    private fun TestScope.client(server: MockRequestHandler): HttpClient {
        val config = MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                requests++
                server(request)
            }
        }
        return HttpClient(MockEngine(config)) { configureCommonPlugins(json) }
    }

    @Test
    fun `a creation whose answer does not arrive is not sent again`() = runTest {
        // The server may have created it, and each repetition would be another copy.
        val client = client { throw SocketTimeoutException("read timed out") }

        assertFails { client.post(url) }

        assertEquals(1, requests)
    }

    @Test
    fun `a read whose answer does not arrive is asked for again`() = runTest {
        val client = client {
            if (requests < 3) throw SocketTimeoutException("read timed out")
            respond("[]")
        }

        assertEquals(HttpStatusCode.OK, client.get(url).status)
        assertEquals(3, requests)
    }

    @Test
    fun `a DAV read whose answer does not arrive is asked for again`() = runTest {
        for (read in listOf("PROPFIND", "REPORT")) {
            requests = 0
            val client = client {
                if (requests < 3) throw SocketTimeoutException("read timed out")
                respond("")
            }

            assertEquals(HttpStatusCode.OK, client.request(url) { method = HttpMethod(read) }.status, read)
            assertEquals(3, requests, read)
        }
    }

    @Test
    fun `moving a DAV resource is not sent again`() = runTest {
        // The pair of the one above: the first one may have moved it, and the second would not find it.
        val client = client { throw SocketTimeoutException("read timed out") }

        assertFails { client.request(url) { method = HttpMethod("MOVE") } }

        assertEquals(1, requests)
    }

    @Test
    fun `a photo that takes minutes to upload arrives`() = runTest {
        val client = client {
            delay(5.minutes)
            respond(
                """{"id": 7, "cardId": 3, "type": "deck_file", "data": "photo.jpg", "lastModified": 1, "createdAt": 1,
                   "createdBy": "u"}""",
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }
        val api = KtorDeckAttachmentsApi(client, { SessionInfo("https://cloud.example.com", "u", "p", "Basic x") }, json)

        val uploaded = api.uploadAttachment(1, 2, 3, "photo.jpg", ByteArray(10), "deck_file")

        assertEquals(7, uploaded.id)
        assertEquals(1, requests)
    }

    @Test
    fun `anything else that takes minutes is given up`() = runTest {
        // The pair of the one above: the long wait is only for what is being uploaded.
        val client = client {
            delay(5.minutes)
            respond("[]")
        }

        assertFails { client.post(url) }
    }
}
