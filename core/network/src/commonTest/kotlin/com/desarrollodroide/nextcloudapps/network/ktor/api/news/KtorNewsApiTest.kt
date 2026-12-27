package com.desarrollodroide.nextcloudapps.network.ktor.api.news

import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class KtorNewsApiTest {

    private val server = RecordingServer()
    private val api = KtorNewsApi(server.client, server.sessionProvider, server.json)

    private suspend fun assertSends(request: String, call: suspend KtorNewsApi.() -> Any?) =
        server.assertSends(request, base = "/index.php/apps/news/api/v1-3") { api.call() }

    @Test
    fun `folders are read and changed`() = runTest {
        assertSends("GET /folders") { getFolders() }
        assertSends("""POST /folders {"name":"Press"}""") { createFolder("Press") }
        assertSends("""PUT /folders/4 {"name":"Papers"}""") { renameFolder(4, "Papers") }
        assertSends("DELETE /folders/4") { deleteFolder(4) }
    }

    @Test
    fun `feeds are read and changed`() = runTest {
        assertSends("GET /feeds") { getFeeds() }
        assertSends("""POST /feeds {"url":"https://example.org/rss"}""") { createFeed("https://example.org/rss") }
        assertSends("""POST /feeds {"url":"https://example.org/rss","folderId":4}""") {
            createFeed("https://example.org/rss", folderId = 4)
        }
        assertSends("""POST /feeds/5/move {"folderId":4}""") { moveFeed(5, folderId = 4) }
        assertSends("POST /feeds/5/move {}") { moveFeed(5, folderId = null) }
        assertSends("""POST /feeds/5/rename {"feedTitle":"News"}""") { renameFeed(5, "News") }
        assertSends("DELETE /feeds/5") { deleteFeed(5) }
        assertSends("""POST /feeds {"url":"u"}""") { createFeed("u") }
        assertEquals("application/json", server.requests.last().body.contentType.toString())
    }

    @Test
    fun `articles are asked for`() = runTest {
        assertSends("GET /items?batchSize=-1&offset=0&type=3&id=0&getRead=true&oldestFirst=false") { getItems() }
        assertSends("GET /items?batchSize=50&offset=900&type=0&id=5&getRead=false&oldestFirst=true") {
            getItems(batchSize = 50, offset = 900, type = 0, id = 5, getRead = false, oldestFirst = true)
        }
        assertSends("GET /items/updated?lastModified=1700000000&type=3&id=0") { getUpdatedItems(1_700_000_000) }
        assertSends("GET /items/updated?lastModified=1700000000&type=1&id=4") {
            getUpdatedItems(1_700_000_000, type = 1, id = 4)
        }
    }

    @Test
    fun `articles are marked several at once`() = runTest {
        val ids = listOf(1L, 2L)

        assertSends("""POST /items/read/multiple {"itemIds":[1,2]}""") { markMultipleItemsRead(ids) }
        assertSends("""POST /items/unread/multiple {"itemIds":[1,2]}""") { markMultipleItemsUnread(ids) }
        assertSends("""POST /items/star/multiple {"itemIds":[1,2]}""") { markMultipleItemsStarred(ids) }
        assertSends("""POST /items/unstar/multiple {"itemIds":[1,2]}""") { markMultipleItemsUnstarred(ids) }
    }

    @Test
    fun `what the server answers is read`() = runTest {
        server.answer = """{"folders":[{"id":4,"name":"Press"}]}"""
        assertEquals(listOf(4L, 4L), listOf(api.getFolders(), api.createFolder("Press")).map { it.folders.single().id })

        server.answer = """{"feeds":[{"id":5,"url":"u","title":"News","added":1}],"newestItemId":9}"""
        assertEquals(listOf(5L, 5L), listOf(api.getFeeds(), api.createFeed("u")).map { it.feeds.single().id })
    }

    /**
     * There can be tens of megabytes of them. The client reads them as they arrive; the `Json` of the API, which would
     * need all the text in memory first, has nothing to do with it: here it could not read them.
     */
    @Test
    fun `articles are read by the client`() = runTest {
        val api = KtorNewsApi(server.client, server.sessionProvider, Json { ignoreUnknownKeys = false })
        server.answer = """{"items":[{"id":1,"guid":"g","guidHash":"h","feedId":5,"unknown":true}]}"""

        assertEquals(listOf(1L), api.getItems().items.map { it.id })
        assertEquals(listOf(1L), api.getUpdatedItems(0).items.map { it.id })
    }

    /** A small server can take more than 20 seconds to start sending them. */
    @Test
    fun `articles are given more time than the rest`() = runTest {
        fun timeouts() = server.timeout?.let { it.requestTimeoutMillis to it.socketTimeoutMillis }

        server.answer = """{"items":[]}"""
        api.getItems()
        assertEquals(120_000L to 60_000L, timeouts())
        api.getUpdatedItems(0)
        assertEquals(120_000L to 60_000L, timeouts())

        server.answer = """{"feeds":[]}"""
        api.getFeeds()
        assertEquals(30_000L, server.timeout?.requestTimeoutMillis)
    }

    @Test
    fun `nothing is expected in the answer of what only does something`() = runTest {
        server.answer = ""

        api.deleteFolder(4)
        api.renameFolder(4, "Papers")
        api.deleteFeed(5)
        api.moveFeed(5, folderId = 4)
        api.renameFeed(5, "News")
        api.markMultipleItemsRead(listOf(1))
        api.markMultipleItemsUnread(listOf(1))
        api.markMultipleItemsStarred(listOf(1))
        api.markMultipleItemsUnstarred(listOf(1))

        assertEquals(9, server.asked.size)
    }
}
