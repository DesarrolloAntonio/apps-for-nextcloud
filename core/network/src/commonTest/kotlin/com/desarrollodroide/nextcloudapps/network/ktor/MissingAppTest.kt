package com.desarrollodroide.nextcloudapps.network.ktor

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
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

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

        val onDelete = assertFailsWith<HttpException> { api.deleteNote(7) }
        val onRead = assertFailsWith<HttpException> { api.getNote(7) }

        assertEquals(listOf(503, 503), listOf(onDelete.statusCode, onRead.statusCode))
        assertFalse(onDelete.isServerRejection())
    }

    @Test
    fun `one that the app does not have is deleted`() = runTest {
        val api = notes(clientAnswering("application/json; charset=utf-8", """{"errorType":"Exception"}"""))

        api.deleteNote(7)

        assertEquals(404, assertFailsWith<HttpException> { api.getNote(7) }.statusCode)
    }

    @Test
    fun `what is not of an app is left as it comes`() = runTest {
        val client = clientAnswering(ContentType.Text.Html.toString())

        assertEquals(HttpStatusCode.NotFound, client.get("https://cloud.example.org/index.php/login/v2/poll").status)
    }
}
