package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.AppNotOnServerException
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.failWithoutTheApp
import com.desarrollodroide.nextcloudapps.network.ktor.api.notes.KtorNotesApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertIsNot

/** That the server is without an app does not mean that somebody has deleted what was in it. */
class MissingAppTest {

    private fun clientAnswering(type: String, body: String = "") = HttpClient(
        MockEngine { respond(body, HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, type)) }
    ).failWithoutTheApp()

    private val session =
        SessionInfo("https://cloud.example.org", username = "qa", appPassword = "pw", authHeader = "Basic qa")

    private fun notes(client: HttpClient) = KtorNotesApi(client, { session }, Json)

    @Test
    fun `without the app a note is not taken for deleted`() = runTest {
        val api = notes(clientAnswering("text/html; charset=UTF-8"))

        val onDelete = assertFailsWith<AppNotOnServerException> { api.deleteNote(7) }
        val onRead = assertFailsWith<AppNotOnServerException> { api.getNote(7) }

        assertEquals(listOf(503, 503), listOf(onDelete.statusCode, onRead.statusCode))
        assertFalse(onDelete.isServerRejection())
    }

    @Test
    fun `one that the app does not have is deleted`() = runTest {
        val api = notes(clientAnswering("application/json; charset=utf-8", """{"errorType":"Exception"}"""))

        api.deleteNote(7)

        val onRead = assertFailsWith<HttpException> { api.getNote(7) }
        assertEquals(404, onRead.statusCode)
        assertIsNot<AppNotOnServerException>(onRead)
    }

    /** The OCS addresses are attended by the server itself, which says it in JSON too. */
    @Test
    fun `without the app nothing of its OCS API is taken for deleted`() = runTest {
        suspend fun failureWhen(code: Int): HttpException {
            val body = """{"ocs":{"meta":{"status":"failure","statuscode":$code,"message":"…"},"data":[]}}"""
            val client = clientAnswering("application/json; charset=utf-8", body)
            val requests = NextcloudRequests(
                client, { session }, "/ocs/v2.php/apps/cospend/api/v1", Logger.withTag("test"), isOcs = true
            )
            return assertFailsWith<HttpException> { requests.send("read it", HttpMethod.Get, "/projects/7") }
        }

        assertEquals(503, assertIs<AppNotOnServerException>(failureWhen(998)).statusCode)
        assertEquals(404, failureWhen(404).statusCode)
    }

    @Test
    fun `what is not of an app is left as it comes`() = runTest {
        val client = clientAnswering(ContentType.Text.Html.toString())

        assertEquals(HttpStatusCode.NotFound, client.get("https://cloud.example.org/index.php/login/v2/poll").status)
    }
}
