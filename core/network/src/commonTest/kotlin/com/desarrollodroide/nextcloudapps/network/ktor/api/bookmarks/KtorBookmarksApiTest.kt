package com.desarrollodroide.nextcloudapps.network.ktor.api.bookmarks

import com.desarrollodroide.nextcloudapps.network.ktor.RecordingServer
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateBookmarkRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateFolderRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateShareRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.RenameTagRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateBookmarkRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateFolderRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateShareRequestDTO
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class KtorBookmarksApiTest {

    private val server = RecordingServer()
    private val api = KtorBookmarksApi(server.client, server.sessionProvider, server.json)

    private suspend fun assertSends(request: String, call: suspend KtorBookmarksApi.() -> Any?) =
        server.assertSends(request, base = BASE) { api.call() }

    // ── What goes out ────────────────────────────────────────────────────────

    @Test
    fun `the list is asked for with what it is filtered by`() = runTest {
        assertSends("GET /bookmark?page=0&limit=10&sortby=lastmodified") { getBookmarks() }
        assertSends(
            "GET /bookmark?tags%5B%5D=dev&tags%5B%5D=to+read&folder=4&url=https%3A%2F%2Fexample.org&page=2&limit=50" +
                "&sortby=title&search%5B%5D=kotlin&search%5B%5D=ios&conjunction=and" +
                "&unavailable=true&archived=false&untagged=true&duplicated=false"
        ) {
            getBookmarks(
                tags = listOf("dev", "to read"),
                folder = 4,
                url = "https://example.org",
                page = 2,
                limit = 50,
                sortBy = "title",
                search = listOf("kotlin", "ios"),
                conjunction = "and",
                unavailable = true,
                archived = false,
                untagged = true,
                duplicated = false
            )
        }
    }

    @Test
    fun `the root folder is not the same as all of them`() = runTest {
        assertSends("GET /bookmark?folder=-1&page=0&limit=10&sortby=lastmodified") { getBookmarks(rootOnly = true) }
        assertSends("GET /bookmark?page=0&limit=10&sortby=lastmodified") { getBookmarks(folder = -1) }
    }

    @Test
    fun `the most opened come first`() = runTest {
        assertSends("GET /bookmark?page=0&limit=10&sortby=clickcount&order=desc") {
            getBookmarks(sortBy = "clickcount")
        }
    }

    @Test
    fun `bookmarks are read and changed`() = runTest {
        assertSends("GET /bookmark/3") { getBookmark(3) }
        assertSends("""POST /bookmark {"url":"https://example.org","tags":[],"folders":[]}""") {
            createBookmark(CreateBookmarkRequestDTO("https://example.org"))
        }
        assertSends(
            """POST /bookmark {"url":"https://example.org","title":"Example","description":"One",""" +
                """"tags":["dev"],"folders":[4]}"""
        ) {
            createBookmark(CreateBookmarkRequestDTO("https://example.org", "Example", "One", listOf("dev"), listOf(4)))
        }
        assertSends("""PUT /bookmark/3 {"title":"Example"}""") {
            updateBookmark(3, UpdateBookmarkRequestDTO(title = "Example"))
        }
        assertEquals("application/json", server.requests.last().body.contentType.toString())
        assertSends("POST /bookmark/click?url=https%3A%2F%2Fexample.org%2F%3Fa%3D1") {
            clickBookmark("https://example.org/?a=1")
        }
    }

    @Test
    fun `folders are read and changed`() = runTest {
        assertSends("GET /folder") { getFolderHierarchy() }
        assertSends("GET /folder?root=4&layers=2") { getFolderHierarchy(root = 4, layers = 2) }
        assertSends("GET /folder/4") { getFolder(4) }
        assertSends("GET /folder/shared") { getSharedFolders() }
        assertSends("""POST /folder {"title":"Work","parent_folder":-1}""") {
            createFolder(CreateFolderRequestDTO("Work"))
        }
        assertSends("""PUT /folder/4 {"title":"Work","parent_folder":2}""") {
            updateFolder(4, UpdateFolderRequestDTO("Work", 2))
        }
        assertSends("DELETE /folder/4") { deleteFolder(4) }
        assertSends("GET /folder/4/hash?fields%5B%5D=title&fields%5B%5D=url") { getFolderHash(4) }
        assertSends("GET /folder/4/hash?fields%5B%5D=tags") { getFolderHash(4, fields = listOf("tags")) }
    }

    @Test
    fun `bookmarks are put in a folder and taken out`() = runTest {
        assertSends("POST /folder/4/bookmarks/3") { addBookmarkToFolder(4, 3) }
        assertSends("DELETE /folder/4/bookmarks/3") { removeBookmarkFromFolder(4, 3) }
    }

    @Test
    fun `folders are shared`() = runTest {
        assertSends("GET /folder/4/publictoken") { getFolderPublicToken(4) }
        assertSends("POST /folder/4/publictoken") { createFolderPublicToken(4) }
        assertSends("DELETE /folder/4/publictoken") { deleteFolderPublicToken(4) }
        assertSends("GET /folder/4/shares") { getFolderShares(4) }
        assertSends("""POST /folder/4/shares {"participant":"bea","type":0,"canWrite":true,"canShare":false}""") {
            createShare(4, CreateShareRequestDTO("bea", type = 0, canWrite = true))
        }
        assertSends("""PUT /share/6 {"canWrite":false,"canShare":true}""") {
            updateShare(6, UpdateShareRequestDTO(canWrite = false, canShare = true))
        }
        assertSends("DELETE /share/6") { deleteShare(6) }
    }

    @Test
    fun `the trash is read and emptied and things come out of it`() = runTest {
        assertSends("GET /bookmark/deleted") { getDeletedBookmarks() }
        assertSends("GET /folder/deleted") { getDeletedFolders() }
        assertSends("POST /folder/4/bookmarks/3/undelete") { undeleteBookmark(4, 3) }
        assertSends("POST /folder/4/undelete") { undeleteFolder(4) }
        assertSends("DELETE /folder/4/bookmarks/3?hardDelete=true") { hardDeleteBookmarkInFolder(4, 3) }
        assertSends("DELETE /folder/4?hardDelete=true") { hardDeleteFolder(4) }
        assertSends("DELETE /folder/deleted") { emptyTrash() }
    }

    @Test
    fun `tags are read and changed`() = runTest {
        assertSends("GET /tag") { getTags() }
        assertSends("""PUT /tag/dev {"name":"tools"}""") { renameTag("dev", RenameTagRequestDTO("tools")) }
        assertSends("DELETE /tag/dev") { deleteTag("dev") }
        assertSends("DELETE /tag/c%23%20caf%C3%A9") { deleteTag("c# café") }
    }

    /** Apache refuses an address with an escaped `/`, so the name goes in the body. */
    @Test
    fun `a tag with a slash is renamed and deleted`() = runTest {
        server.answer = """{"status":"success"}"""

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
            server.asked.map { it.replaceFirst("/nc$BASE", "") }
        )
    }

    // ── What comes back ──────────────────────────────────────────────────────

    /** The server sends the text of every saved page too: with the general timeouts a slow one never finishes. */
    @Test
    fun `the list of bookmarks is given more time than the rest`() = runTest {
        server.answer = """{"status":"success","data":[{"id":1,"url":"u","title":"t","added":1,"htmlContent":"<p>"}]}"""
        assertEquals(listOf(1), api.getBookmarks().data?.map { it.id })
        assertEquals(120_000L to 60_000L, server.timeout?.let { it.requestTimeoutMillis to it.socketTimeoutMillis })

        server.answer = """{"status":"success","data":[]}"""
        api.getFolderShares(7)
        assertEquals(30_000L, server.timeout?.requestTimeoutMillis)
    }

    @Test
    fun `a bookmark that comes back is read`() = runTest {
        server.answer = """{"status":"success","item":{"id":3,"url":"u","title":"t","added":1}}"""

        val answers = listOf(
            api.getBookmark(3),
            api.createBookmark(CreateBookmarkRequestDTO("u")),
            api.updateBookmark(3, UpdateBookmarkRequestDTO()),
            api.clickBookmark("u"),
            api.addBookmarkToFolder(4, 3),
            api.removeBookmarkFromFolder(4, 3),
            api.deleteFolderPublicToken(4),
            api.undeleteBookmark(4, 3),
            api.hardDeleteBookmarkInFolder(4, 3)
        )

        assertEquals(List(9) { 3 }, answers.map { it.item?.id })
    }

    @Test
    fun `a folder that comes back is read`() = runTest {
        server.answer = """{"status":"success","item":{"id":4,"title":"Work"}}"""

        val answers = listOf(
            api.getFolder(4),
            api.createFolder(CreateFolderRequestDTO("Work")),
            api.updateFolder(4, UpdateFolderRequestDTO()),
            api.deleteFolder(4),
            api.undeleteFolder(4),
            api.hardDeleteFolder(4)
        )

        assertEquals(List(6) { 4 }, answers.map { it.item?.id })
    }

    @Test
    fun `the lists that come back are read`() = runTest {
        server.answer = """{"status":"success","data":[{"id":4,"title":"Work"}]}"""
        assertEquals(listOf(4), api.getFolderHierarchy().data?.map { it.id })
        assertEquals(listOf(4), api.getDeletedFolders().data?.map { it.id })
        assertEquals(listOf(4), api.getSharedFolders().data.map { it.id })

        server.answer = """{"status":"success","data":[{"id":3,"url":"u","title":"t","added":1}]}"""
        assertEquals(listOf(3), api.getDeletedBookmarks().data?.map { it.id })

        server.answer = """["dev","to read"]"""
        assertEquals(listOf("dev", "to read"), api.getTags())
    }

    @Test
    fun `what comes back about sharing is read`() = runTest {
        server.answer = """{"status":"success","item":"token"}"""
        assertEquals("token", api.getFolderPublicToken(4).item)
        assertEquals("token", api.createFolderPublicToken(4).item)

        server.answer = """{"status":"success","item":{"id":6,"folderId":4,"participant":"bea","type":0}}"""
        val shares = listOf(
            api.createShare(4, CreateShareRequestDTO("bea", type = 0)),
            api.updateShare(6, UpdateShareRequestDTO(canWrite = true, canShare = true)),
            api.deleteShare(6)
        )
        assertEquals(listOf(6, 6, 6), shares.map { it.item?.id })

        server.answer = """{"status":"success","data":"hash"}"""
        assertEquals("hash", api.getFolderHash(4).data)
    }

    @Test
    fun `emptying the trash expects nothing in the answer`() = runTest {
        server.answer = ""

        api.emptyTrash()

        assertEquals(1, server.asked.size)
    }

    private companion object {
        const val BASE = "/index.php/apps/bookmarks/public/rest/v2"
    }
}
