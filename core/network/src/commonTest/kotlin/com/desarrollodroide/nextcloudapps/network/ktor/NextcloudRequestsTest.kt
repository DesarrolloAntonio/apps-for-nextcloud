package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NextcloudRequestsTest {

    private val server = RecordingServer()

    private fun requests(sessionProvider: () -> SessionInfo = server.sessionProvider) =
        NextcloudRequests(server.client, sessionProvider, "/index.php/apps/notes", Logger.withTag("Test"))

    @Test
    fun `what the server writes in a refusal is only told when it is asked for`() = runTest {
        server.status = HttpStatusCode.BadRequest
        server.answer = "The category is not valid"

        val short = assertFailsWith<HttpException> { requests().send("create note", HttpMethod.Post, "/notes") }
        val whole = assertFailsWith<HttpException> {
            requests().send("create note", HttpMethod.Post, "/notes", saysWhy = true)
        }

        assertEquals("Failed to create note: 400 Bad Request", short.message)
        assertEquals("Failed to create note: 400 Bad Request. Error: The category is not valid", whole.message)
    }

    @Test
    fun `whoever tells its refusals apart gets its own failure and the others stay as they are`() = runTest {
        class Refused(why: String) : Exception(why)
        suspend fun create() = requests().send(
            "create note", HttpMethod.Post, "/notes",
            refusal = { status, answer -> if (status == HttpStatusCode.BadRequest) Refused(answer) else null }
        )
        server.answer = "The category is not valid"

        server.status = HttpStatusCode.BadRequest
        assertEquals("The category is not valid", assertFailsWith<Refused> { create() }.message)
        server.status = HttpStatusCode.Forbidden
        assertEquals("Failed to create note: 403 Forbidden", assertFailsWith<HttpException> { create() }.message)
    }

    /** Another account can sign in while the app is open. */
    @Test
    fun `each request goes to the server of the session there is at that moment`() = runTest {
        var user = "qa"
        val requests = requests { SessionInfo("https://$user.example.org", user, "app-pw", "Basic $user") }

        requests.send("fetch notes", HttpMethod.Get, "/notes")
        user = "bea"
        requests.send("fetch notes", HttpMethod.Get, "/notes")

        assertEquals(
            listOf("qa.example.org" to "Basic qa", "bea.example.org" to "Basic bea"),
            server.requests.map { it.url.host to it.headers[HttpHeaders.Authorization] }
        )
    }
}
