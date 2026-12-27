package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * A server that writes down what it is asked and always answers the same: for the tests that fix what each API sends.
 *
 * @property answer the body of the next answers.
 */
internal class RecordingServer(
    var answer: String = "{}",
    var status: HttpStatusCode = HttpStatusCode.OK,
    var etag: String? = null
) {
    /** The requests as "METHOD /path?query body", with the body on a single line. */
    val asked = mutableListOf<String>()

    /** The same requests, whole. */
    val requests = mutableListOf<HttpRequestData>()

    /** The timeouts of the last request. */
    val timeout: HttpTimeoutConfig? get() = requests.last().getCapabilityOrNull(HttpTimeoutCapability)

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
    }

    private val session = NextcloudNetworkSession().apply {
        initializeSession("https://cloud.example.org/nc", "qa", "app-pw")
    }

    val sessionProvider = session::getSessionInfo

    val client = HttpClient(
        MockEngine { request ->
            requests += request
            val body = request.body.toByteArray().decodeToString()
            val query = request.url.encodedQuery.let { if (it.isEmpty()) "" else "?$it" }
            asked += "${request.method.value} ${request.url.encodedPath}$query ${body.onOneLine()}".trim()
            val type = HttpHeaders.ContentType to listOf("application/json")
            val headers = etag?.let { headersOf(type, HttpHeaders.ETag to listOf(it)) } ?: headersOf(type)
            respond(answer, status, headers)
        }
    ) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
    }

    private fun String.onOneLine(): String =
        runCatching { Json.parseToJsonElement(this).toString() }.getOrDefault(this)

    /**
     * That [call] sends [request] and nothing else, signed. It is refused, so there is no need to make an answer up for
     * each one, and what the user reads about it is the status, not the technical text.
     *
     * @param base where the address of [request] starts, which is left out of it.
     * @param isOcs whether it goes with the header of the OCS APIs.
     */
    suspend fun assertSends(request: String, base: String, isOcs: Boolean = false, call: suspend () -> Any?) {
        asked.clear()
        status = HttpStatusCode.Forbidden
        answer = """{"status":403,"message":"Permission denied"}"""

        val refusal = assertFailsWith<HttpException>(request) { call() }

        assertEquals(listOf(request), asked.map { it.replaceFirst("/nc$base", "") })
        assertEquals(403, refusal.statusCode, request)
        assertEquals(UiMessage.SERVER_ANSWERED.text("403 Forbidden"), refusal.uiText(), request)
        val headers = requests.last().headers
        assertEquals("Basic cWE6YXBwLXB3", headers[HttpHeaders.Authorization], request)
        assertEquals("application/json", headers[HttpHeaders.Accept], request)
        assertEquals(if (isOcs) "true" else null, headers["OCS-APIRequest"], request)
    }
}
