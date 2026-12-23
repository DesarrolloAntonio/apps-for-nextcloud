package com.desarrollodroide.nextcloudapps.network.ktor.api.bookmarks

import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class KtorBookmarksApiTest {

    /** The server sends the text of every saved page too: with the general timeouts a slow one never finishes. */
    @Test
    fun `the list of bookmarks is given more time than the rest`() = runTest {
        val timeouts = mutableListOf<HttpTimeoutConfig?>()
        val client = HttpClient(
            MockEngine { request ->
                timeouts += request.getCapabilityOrNull(HttpTimeoutCapability)
                val bookmark = """{"id":1,"url":"u","title":"t","added":1,"htmlContent":"<p>"}"""
                val isTheList = request.url.encodedPath.endsWith("/bookmark")
                respond("""{"status":"success","data":[${if (isTheList) bookmark else ""}]}""")
            }
        ) {
            install(HttpTimeout) { requestTimeoutMillis = 30_000 }
        }
        val session = NextcloudNetworkSession().apply { initializeSession("https://cloud.example.org", "qa", "app-pw") }
        val api = KtorBookmarksApi(client, session::getSessionInfo, Json { ignoreUnknownKeys = true })

        val bookmarks = api.getBookmarks()
        api.getFolderShares(7)

        assertEquals(listOf(1), bookmarks.data?.map { it.id })
        assertEquals(120_000, assertNotNull(timeouts[0]).requestTimeoutMillis)
        assertEquals(30_000, assertNotNull(timeouts[1]).requestTimeoutMillis)
    }
}
