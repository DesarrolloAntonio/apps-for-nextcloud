package com.desarrollodroide.nextcloudapps.network.ktor.api.bookmarks

import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.RenameTagRequestDTO
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.content.TextContent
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

    /** Apache refuses an address with an escaped `/`, so the name goes in the body. */
    @Test
    fun `a tag with a slash is renamed and deleted`() = runTest {
        val asked = mutableListOf<String>()
        val client = HttpClient(
            MockEngine { request ->
                val body = (request.body as? TextContent)?.text?.let { Json.parseToJsonElement(it).toString() }.orEmpty()
                asked += "${request.method.value} ${request.url.encodedPath.substringAfter("/v2")} $body".trim()
                respond("""{"status":"success"}""")
            }
        )
        val session = NextcloudNetworkSession().apply { initializeSession("https://cloud.example.org", "qa", "app-pw") }
        val api = KtorBookmarksApi(client, session::getSessionInfo, Json { ignoreUnknownKeys = true })

        api.renameTag("dev tools", RenameTagRequestDTO(name = "tools"))
        api.renameTag("dev/tools", RenameTagRequestDTO(name = "tools"))
        api.deleteTag("dev/tools")

        assertEquals(
            listOf(
                """PUT /tag/dev%20tools {"name":"tools"}""",
                """POST /tag {"name":"tools","old_name":"dev/tools"}""",
                """POST /tag {"name":"deleted_dev_tools","old_name":"dev/tools"}""",
                "DELETE /tag/deleted_dev_tools"
            ),
            asked
        )
    }
}
