package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.dav.DavRequests
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.AndroidClientEngine
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * What each HTTP engine can send, against a real socket: a mock engine accepts every method, so it cannot tell.
 */
class HttpEnginesTest {

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun HttpClient.propfind(server: OneRequestServer) =
        request("${server.origin}/remote.php/dav/") {
            method = HttpMethod("PROPFIND")
            setBody("<propfind/>")
        }

    @Test
    fun `the DAV client sends PROPFIND with its body`() = runBlocking {
        OneRequestServer().use { server ->
            val response = createDavHttpClient(json).propfind(server)

            assertEquals(207, response.status.value)
            assertEquals("ok", response.bodyAsText())
            assertEquals("PROPFIND /remote.php/dav/ HTTP/1.1", server.requestLine)
            assertEquals("<propfind/>", server.body)
        }
    }

    @Test
    fun `the client of the other modules cannot send it`() {
        // The reason why DAV has a client of its own. If this one stops failing, one client is enough.
        OneRequestServer().use { server ->
            assertFails { runBlocking { createPlatformHttpClient(json).propfind(server) } }
        }
    }

    /** With two engines in the app, a client that does not name its own gets whichever is found first. */
    @Test
    fun `the clients that are not for DAV keep their engine`() {
        val koin = koinApplication { modules(networkModule) }.koin

        assertIs<AndroidClientEngine>(koin.get<HttpClient>(named(NEXTCLOUD_CLIENT)).engine)
        assertIs<AndroidClientEngine>(koin.get<HttpClient>().engine)
    }

    /** What a DAV request to a server that answers [status] ends in, and whether the session is over. */
    private fun davAnswered(status: String): Pair<Int, Boolean> = OneRequestServer(status).use { server ->
        val koin = koinApplication { modules(networkModule) }.koin
        val session = koin.get<NextcloudNetworkSession>()
        session.initializeSession(server.origin, "ana", "app-pw")
        val dav = DavRequests(koin.get(named(DAV_CLIENT)), session::requireSession, Logger)
        val refusal = assertFailsWith<HttpException> {
            runBlocking { dav.ask("read a folder", "PROPFIND", "/remote.php/dav/files/ana/", "<x/>", depth = "1") }
        }
        refusal.statusCode to session.rejected.value
    }

    /** It is another client, and the rest of the app would know nothing of it. */
    @Test
    fun `a password that is not valid any more is told in DAV too`() =
        assertEquals(401 to true, davAnswered("401 Unauthorized"))

    @Test
    fun `a 404 that is not of the server is not believed in DAV`() =
        assertEquals(503 to false, davAnswered("404 Not Found"))

    @Test
    fun `any other refusal in DAV says nothing of the session`() =
        assertEquals(403 to false, davAnswered("403 Forbidden"))
}
