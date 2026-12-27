package com.desarrollodroide.nextcloudapps.network.ktor

import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.reportRejectedSessionTo
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * With the app password revoked, retrying is useless: the user has to sign in again.
 *
 * Each "is flagged" case has its "is not flagged" counterpart: a 401 from the login (credentials
 * someone is typing) must not drop the stored session, and neither must a 500.
 */
class RejectedSessionTest {

    private fun sessionOf(user: String = "qa", password: String = "app-pw") =
        NextcloudNetworkSession().apply { initializeSession("https://cloud.example.org", user, password) }

    private fun clientAnswering(status: HttpStatusCode, session: NextcloudNetworkSession) =
        HttpClient(MockEngine { respond("", status) }) {
            install(ContentNegotiation) { json() }
        }.reportRejectedSessionTo(session)

    @Test
    fun `a 401 to a request signed with the stored session marks it rejected`() = runTest {
        val session = sessionOf()
        val client = clientAnswering(HttpStatusCode.Unauthorized, session)

        client.get("https://cloud.example.org/index.php/apps/notes/api/v1/notes") {
            header(HttpHeaders.Authorization, session.getSessionInfo().authHeader)
        }

        assertTrue(session.rejected.value)
    }

    @Test
    fun `a 401 to a request with other credentials does not touch the stored session`() = runTest {
        val session = sessionOf()
        val client = clientAnswering(HttpStatusCode.Unauthorized, session)
        val someoneTyping = sessionOf(user = "other", password = "wrong").getSessionInfo().authHeader

        client.get("https://cloud.example.org/ocs/v2.php/core/getapppassword") {
            header(HttpHeaders.Authorization, someoneTyping)
        }

        assertFalse(session.rejected.value)
    }

    @Test
    fun `a server error to a signed request does not mark the session rejected`() = runTest {
        val session = sessionOf()
        val client = clientAnswering(HttpStatusCode.InternalServerError, session)

        client.get("https://cloud.example.org/index.php/apps/deck/api/v1.1/boards") {
            header(HttpHeaders.Authorization, session.getSessionInfo().authHeader)
        }

        assertFalse(session.rejected.value)
    }

    /** Deck answers it to whoever is not the owner of the board they transfer. Also when they have just stopped being it. */
    @Test
    fun `a 401 that is about what is asked does not mark the session rejected`() = runTest {
        val session = sessionOf()
        val client = clientAnswering(HttpStatusCode.Unauthorized, session)
        val api = KtorDeckApi(client, session::getSessionInfo, Json)

        assertFailsWith<NotPossibleException> { api.transferBoardOwner(boardId = 7, newOwner = "bea") }

        assertFalse(session.rejected.value)
    }

    @Test
    fun `a 401 with no stored session marks nothing`() {
        val session = NextcloudNetworkSession()

        session.reportUnauthorized("")

        assertFalse(session.rejected.value)
    }

    @Test
    fun `starting a new session clears a previous rejection`() {
        val session = sessionOf()
        session.reportUnauthorized(session.getSessionInfo().authHeader)
        assertTrue(session.rejected.value)

        session.initializeSession("https://cloud.example.org", "qa", "new-app-pw")

        assertFalse(session.rejected.value)
    }
}
