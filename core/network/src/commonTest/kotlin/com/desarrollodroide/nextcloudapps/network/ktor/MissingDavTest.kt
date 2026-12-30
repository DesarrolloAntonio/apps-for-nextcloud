package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.failWithoutDav
import com.desarrollodroide.nextcloudapps.network.ktor.api.tasks.KtorTasksApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** That a proxy does not find its server does not mean that somebody has deleted the tasks. */
class MissingDavTest {

    private val session =
        SessionInfo("https://cloud.example.org", username = "qa", appPassword = "pw", authHeader = "Basic qa")
    private val list = "/remote.php/dav/calendars/qa/home/"

    /** What is told about a change, a deletion and a read when the answer to all of them is a 404 of [type]. */
    private suspend fun statusesWith(type: String?): List<Int> {
        val headers = type?.let { headersOf(HttpHeaders.ContentType, it) } ?: headersOf()
        val client = HttpClient(MockEngine { respond("404 page not found", HttpStatusCode.NotFound, headers) })
        val api = KtorTasksApi(client.failWithoutDav()) { session }
        val requests: List<suspend () -> Any?> = listOf(
            { api.saveTask("${list}a.ics", "x", etag = "\"1\"") },
            { api.deleteTask("${list}a.ics", etag = null) },
            { api.getTasks(list, listOf("${list}a.ics")) }
        )
        return requests.map { request -> assertFailsWith<HttpException> { request() }.statusCode }
    }

    @Test
    fun `a 404 of somebody in between waits as a server that is off`() = runTest {
        for (type in listOf("text/html; charset=UTF-8", "text/plain; charset=utf-8", null)) {
            assertEquals(listOf(503, 503, 503), statusesWith(type), "$type")
        }
    }

    @Test
    fun `a 404 of the server is a 404`() = runTest {
        for (type in listOf("application/xml; charset=utf-8", "text/xml")) {
            assertEquals(listOf(404, 404, 404), statusesWith(type), type)
        }
    }
}
