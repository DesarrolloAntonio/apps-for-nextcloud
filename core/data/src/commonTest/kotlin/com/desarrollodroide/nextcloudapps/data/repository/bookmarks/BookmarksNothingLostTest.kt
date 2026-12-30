package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What someone writes on one side and the other must not take away, nor repeat. */
class BookmarksNothingLostTest {

    private var clock = 1_800_000_000L
    private val server = FakeBookmarksServer().apply { now = { clock } }
    private val dao = FakeBookmarkDao()
    private val folderDao = FakeBookmarkFolderDao()
    private val tagDao = FakeBookmarkTagDao()
    private val guard = SignOutGuard()
    private val repository = BookmarksRepositoryImpl(server, dao, folderDao, tagDao, MapSettings(), guard) { clock }
    private val queue = BookmarksSyncManager(server, dao, folderDao, tagDao, guard) { clock }

    private val account = NextcloudAccount(
        id = "test-id", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pass",
        displayName = "Alice"
    )

    private var recipes = 0
    private var old = 0

    @BeforeTest
    fun setup() = runTest {
        recipes = server.addFolder("Recipes")
        old = server.addFolder("Old")
        server.add(SOUP, "Soup", "with lentils", setOf("dinner"), recipes)
        download()
        clock += 3_600
    }

    private suspend fun download() {
        val all = repository.getBookmarks(account, page = 0, limit = 200).getOrThrow()
        repository.pruneBookmarksNotIn(account, all.map { it.id })
        repository.getFolderHierarchy(account, root = -1, layers = null)
        repository.getTags(account)
    }

    private suspend fun offline(block: suspend () -> Unit) {
        server.isOffline = true
        block()
        server.isOffline = false
    }

    private fun onServer(url: String) = server.liveMarks().singleOrNull { it.url == server.normal(url) }
    private fun here(url: String) = dao.stored.single { server.normal(it.url) == server.normal(url) }
    private fun waiting() = dao.stored.single { it.id < 0 }
    private suspend fun create(url: String, title: String? = null, description: String? = "", folder: Int = -1) =
        repository.createBookmark(account, url, title, description, folders = listOf(folder)).getOrThrow()

    private suspend fun edit(url: String, request: UpdateBookmarkRequest) =
        repository.updateBookmark(account, here(url).id, request)

    // ── An address that is already saved ──

    @Test
    fun `saving an address that is already there keeps what it says`() = runTest {
        create(SOUP)
        assertEquals("Soup" to "with lentils", onServer(SOUP)?.let { it.title to it.description })
        create(SOUP, title = "", description = null)
        assertEquals("Soup" to "with lentils", onServer(SOUP)?.let { it.title to it.description })
    }

    @Test
    fun `the same when it is saved offline`() = runTest {
        offline { create(SOUP) }
        queue.pushPending(account)

        val mark = onServer(SOUP)
        assertEquals("Soup" to "with lentils", mark?.let { it.title to it.description })
        assertEquals("Soup", here(SOUP).title)
        assertEquals(mark?.let(server::placesOf), here(SOUP).folderIds.toSet(), "it is still in the folder it was in")
    }

    @Test
    fun `what the user writes when saving it is taken`() = runTest {
        offline { create(SOUP, title = "Grandma's soup") }
        queue.pushPending(account)

        assertEquals("Grandma's soup" to "with lentils", onServer(SOUP)?.let { it.title to it.description })
    }

    @Test
    fun `one that was changed offline and is saved again keeps the change`() = runTest {
        offline { edit(SOUP, UpdateBookmarkRequest(description = "with rice")) }
        create(SOUP)
        queue.pushPending(account)

        assertEquals("with rice", onServer(SOUP)?.description)
        assertEquals("with rice", here(SOUP).description)
    }

    @Test
    fun `and what is written last is what stays`() = runTest {
        offline { edit(SOUP, UpdateBookmarkRequest(title = "Better soup")) }
        create(SOUP, title = "The best soup")
        queue.pushPending(account)

        assertEquals("The best soup", onServer(SOUP)?.title)
    }

    @Test
    fun `also if the first change is still going up`() = runTest {
        server.beforeNext("update") { create(SOUP, title = "The best soup") }
        edit(SOUP, UpdateBookmarkRequest(title = "Better soup"))
        queue.pushPending(account)

        assertEquals("The best soup", onServer(SOUP)?.title)
        assertEquals("The best soup", here(SOUP).title)
    }

    @Test
    fun `a new one whose answer was lost is not seen twice`() = runTest {
        server.afterNext("create") { throw NoAnswer() }
        create("https://bread.com", title = "Bread")
        download()
        assertEquals(1, dao.stored.count { it.title == "Bread" })
        queue.pushPending(account)
        download()

        assertEquals("Bread", here("https://bread.com").title)
        assertEquals("Bread", onServer("https://bread.com")?.title)
    }

    @Test
    fun `without a title the old address is not left as one`() = runTest {
        offline {
            create("https://bred.com")
            edit("https://bred.com", UpdateBookmarkRequest(url = "https://bread.com"))
        }
        assertEquals(waiting().url, waiting().title)
        queue.pushPending(account)

        assertEquals("page of https://bread.com", onServer("https://bread.com")?.title)
    }

    @Test
    fun `without a title its new address is not left as one either`() = runTest {
        server.beforeNext("create") {
            edit("https://bread.com", UpdateBookmarkRequest(url = "https://bakery.com"))
        }
        create("https://bread.com")
        queue.pushPending(account)

        assertEquals("page of https://bread.com", onServer("https://bakery.com")?.title)
    }

    @Test
    fun `changing its address while it goes up makes another one`() = runTest {
        server.beforeNext("create") {
            repository.updateBookmark(account, waiting().id, UpdateBookmarkRequest(url = "https://bread.com"))
        }
        create(SOUP)
        queue.pushPending(account)

        assertEquals("Soup", onServer(SOUP)?.title)
        assertEquals("page of https://bread.com", onServer("https://bread.com")?.title)
        assertEquals(2, dao.stored.size)
    }

    @Test
    fun `tags put while it is being saved are added to the ones it had`() = runTest {
        server.beforeNext("create") {
            repository.updateBookmark(account, waiting().id, UpdateBookmarkRequest(tags = listOf("winter")))
        }
        create(SOUP)
        queue.pushPending(account)

        assertEquals(setOf("dinner", "winter"), onServer(SOUP)?.tags)
        assertEquals(setOf("dinner", "winter"), here(SOUP).tagList.toSet())
    }

    // ── The answer to a new one is lost ──

    private suspend fun createWithoutAnswer(url: String, title: String, folder: Int = -1): Int {
        server.afterNext("create") { throw NoAnswer() }
        return create(url, title = title, folder = folder).id
    }

    private suspend fun folderWithoutAnswer(title: String): Int {
        server.afterNext("create folder") { throw NoAnswer() }
        return repository.createFolder(account, title, -1).getOrThrow().id
    }

    @Test
    fun `deleting one whose answer was lost deletes the one of the server`() = runTest {
        val id = createWithoutAnswer("https://bread.com", "Bread")
        repository.deleteBookmark(account, id).getOrThrow()
        download()

        assertNull(onServer("https://bread.com"))
        assertEquals(listOf("Soup"), dao.stored.map { it.title })
        assertTrue(server.erased.isEmpty())
    }

    @Test
    fun `the same when it is deleted offline`() = runTest {
        val id = createWithoutAnswer("https://bread.com", "Bread")
        offline { repository.deleteBookmark(account, id).getOrThrow() }
        download()
        assertEquals(1, dao.stored.count { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE }, "it would be back")
        queue.pushPending(account)
        download()

        assertNull(onServer("https://bread.com"))
        assertEquals(listOf("Soup"), dao.stored.map { it.title })
    }

    @Test
    fun `deleting one that was already saved before leaves the old one alone`() = runTest {
        val id = createWithoutAnswer(SOUP, "Soup again")
        repository.deleteBookmark(account, id).getOrThrow()
        queue.pushPending(account)

        assertEquals(setOf(recipes, -1), onServer(SOUP)?.let(server::placesOf))
        assertEquals(1, dao.stored.size)
    }

    @Test
    fun `deleting one that never went out asks the server for nothing`() = runTest {
        offline {
            create("https://bread.com", title = "Bread")
            repository.deleteBookmark(account, here("https://bread.com").id).getOrThrow()
        }
        assertEquals(1, dao.stored.size)
        server.calls.clear()
        queue.pushPending(account)
        assertEquals(emptyList(), server.calls)
    }

    @Test
    fun `what is changed after the answer was lost is changed in the same one`() = runTest {
        createWithoutAnswer("https://bread.com", "Bread")
        offline { edit("https://bread.com", UpdateBookmarkRequest(title = "Bakery")) }
        clock += 3_600
        queue.pushPending(account)

        assertEquals("Bakery", onServer("https://bread.com")?.title)
        assertEquals(2, server.liveMarks().size)
    }

    @Test
    fun `with another address it is another one`() = runTest {
        // The one that was already there with the first address would lose it.
        createWithoutAnswer(SOUP, "Soup again")
        offline { repository.updateBookmark(account, waiting().id, UpdateBookmarkRequest(url = "https://bread.com")) }
        clock += 3_600
        queue.pushPending(account)

        assertEquals("Soup again", onServer(SOUP)?.title)
        assertEquals("Soup again", onServer("https://bread.com")?.title)
    }

    @Test
    fun `also in iOS where being offline looks the same`() = runTest {
        server.isIos = true
        offline {
            val id = create(SOUP, title = "Soup again").id
            repository.updateBookmark(account, id, UpdateBookmarkRequest(url = "https://bread.com"))
        }
        queue.pushPending(account)

        assertEquals("Soup", onServer(SOUP)?.title)
        assertEquals("Soup again", onServer("https://bread.com")?.title)
    }

    // ── What is deleted here and somebody else has ──

    @Test
    fun `deleting a new one does not delete the one that the web has saved`() = runTest {
        server.isIos = true
        offline {
            val id = create("https://bread.com", title = "Bread").id
            clock += 1_800
            server.add("https://bread.com", "The one of the web")
            clock += 1_800
            repository.deleteBookmark(account, id).getOrThrow()
        }
        queue.pushPending(account)
        download()

        assertEquals("The one of the web", onServer("https://bread.com")?.title)
        assertEquals("The one of the web", here("https://bread.com").title)
    }

    @Test
    fun `nor one that was there before and had not been downloaded`() = runTest {
        server.add("https://bread.com", "The one of the web")
        clock += 1_800
        val id = createWithoutAnswer("https://bread.com", "Bread")
        repository.deleteBookmark(account, id).getOrThrow()
        queue.pushPending(account)

        assertEquals("Bread", onServer("https://bread.com")?.title)
    }

    @Test
    fun `nor one that was there and is deleted while the new one goes up`() = runTest {
        server.add("https://bread.com", "The one of the web")
        clock += 1_800
        server.afterNext("create") { repository.deleteBookmark(account, waiting().id).getOrThrow() }
        create("https://bread.com")
        queue.pushPending(account)

        assertEquals("The one of the web", onServer("https://bread.com")?.title)
    }

    @Test
    fun `nor one that is also here`() = runTest {
        server.add("https://bread.com", "The one of the web")
        download()
        val id = createWithoutAnswer("https://bread.com", "Bread")
        repository.deleteBookmark(account, id).getOrThrow()
        queue.pushPending(account)

        assertEquals("Bread", onServer("https://bread.com")?.title)
    }

    @Test
    fun `nor one with the address it was given after the answer was lost`() = runTest {
        val id = createWithoutAnswer("https://bread.com", "Bread")
        offline { repository.updateBookmark(account, id, UpdateBookmarkRequest(url = "https://bakery.com")) }
        server.add("https://bakery.com", "The one of the web")
        repository.deleteBookmark(account, id).getOrThrow()
        queue.pushPending(account)

        assertEquals("The one of the web", onServer("https://bakery.com")?.title)
    }

    @Test
    fun `what is deleted before it goes out does not go out`() = runTest {
        server.beforeNext("folders") { repository.deleteBookmark(account, waiting().id).getOrThrow() }
        create("https://bread.com", folder = recipes)
        assertNull(onServer("https://bread.com"))

        server.beforeNext("folders") {
            repository.deleteFolder(account, folderDao.stored.single { it.title == "Trips" }.id).getOrThrow()
        }
        repository.createFolder(account, "Trips", -1).getOrThrow()
        queue.pushPending(account)
        assertTrue(server.liveFolders().none { it.title == "Trips" })
    }

    @Test
    fun `nor one of somebody else`() = runTest {
        val shared = server.addFolder("Shared", owner = "bob")
        val id = createWithoutAnswer("https://bread.com", "Bread")
        server.moveToTrash(server.marks.values.single { it.title == "Bread" }.id)
        server.add("https://bread.com", "The one of bob", folder = shared, owner = "bob")
        repository.deleteBookmark(account, id).getOrThrow()

        assertEquals("The one of bob", onServer("https://bread.com")?.title)
    }

    @Test
    fun `a folder that is not certain to be the new one is not deleted`() = runTest {
        // One with things inside, and one that was already there.
        val trips = folderWithoutAnswer("Trips")
        server.add("https://lagos.com", "Lagos", folder = server.liveFolders().single { it.title == "Trips" }.id)
        repository.deleteFolder(account, trips).getOrThrow()
        assertEquals("Lagos", onServer("https://lagos.com")?.title)

        server.addFolder("Music")
        server.beforeNext("create folder") { throw NoAnswer() }
        val music = repository.createFolder(account, "Music", -1).getOrThrow().id
        repository.deleteFolder(account, music).getOrThrow()
        queue.pushPending(account)
        assertEquals(1, server.liveFolders().count { it.title == "Music" })
    }

    @Test
    fun `nor is one with the name it was given after the answer was lost`() = runTest {
        val trips = folderWithoutAnswer("Trips")
        offline { repository.updateFolder(account, trips, UpdateFolderRequest(title = "Journeys")) }
        server.addFolder("Journeys")
        repository.deleteFolder(account, trips).getOrThrow()
        queue.pushPending(account)

        assertEquals(1, server.liveFolders().count { it.title == "Journeys" })
    }

    @Test
    fun `nor is one of somebody else with that name`() = runTest {
        server.beforeNext("create folder") { throw NoAnswer() }
        val trips = repository.createFolder(account, "Trips", -1).getOrThrow().id
        server.addFolder("Trips", owner = "bob")
        repository.deleteFolder(account, trips).getOrThrow()
        queue.pushPending(account)

        assertEquals(1, server.liveFolders().count { it.title == "Trips" })
    }

    @Test
    fun `nor is one that the web makes while there is no connection`() = runTest {
        server.isIos = true
        offline {
            val id = repository.createFolder(account, "Trips", -1).getOrThrow().id
            server.addFolder("Trips")
            repository.deleteFolder(account, id).getOrThrow()
        }
        queue.pushPending(account)
        assertEquals(1, server.liveFolders().count { it.title == "Trips" })
    }

    // ── What the server refuses ──

    @Test
    fun `one that is refused is not on the server and can be deleted without a connection`() = runTest {
        offline { create("https://bad", title = "Bread") }
        server.beforeNext("create") { throw HttpException(400, "Could not add bookmark") }
        queue.pushPending(account)
        offline { repository.deleteBookmark(account, waiting().id).getOrThrow() }

        assertTrue(dao.stored.none { it.id < 0 })
    }

    @Test
    fun `one that is refused can be corrected`() = runTest {
        offline { create("https://bad", title = "Bread") }
        server.beforeNext("create") { throw HttpException(400, "Could not add bookmark") }
        queue.pushPending(account)
        offline { repository.updateBookmark(account, waiting().id, UpdateBookmarkRequest(url = "https://bread.com")) }
        queue.pushPending(account)

        assertEquals("Bread", onServer("https://bread.com")?.title)
        assertNull(onServer("https://bad"))
    }

    @Test
    fun `a change that the server refuses while it goes up is told`() = runTest {
        offline { create("https://bread.com", title = "Bread") }
        server.beforeNext("create") { edit("https://bread.com", UpdateBookmarkRequest(url = SOUP)) }
        queue.pushPending(account)

        assertEquals("Bread", onServer("https://bread.com")?.title)
        assertEquals(1, queue.notices.value.size)
    }

    @Test
    fun `an address that cannot be changed does not stop the others`() = runTest {
        offline {
            val folder = repository.createFolder(account, "Trips", -1).getOrThrow().id
            edit(SOUP, UpdateBookmarkRequest(url = "https://soup.com/new", folders = listOf(folder)))
            create("https://bread.com", title = "Bread")
            create(SOUP, title = "Another soup")
        }
        server.beforeNext("create folder") { throw HttpException(400, "no") }
        queue.pushPending(account)

        assertEquals("Bread", onServer("https://bread.com")?.title)
        assertEquals("Soup", onServer(SOUP)?.title, "that one has to wait")
        queue.pushPending(account)
        assertEquals("Another soup", onServer(SOUP)?.title)
    }

    @Test
    fun `one that the server does not let be deleted keeps what was waiting`() = runTest {
        offline {
            edit(SOUP, UpdateBookmarkRequest(title = "Better soup"))
            repository.deleteBookmark(account, here(SOUP).id).getOrThrow()
        }
        server.beforeNext("take out") { throw HttpException(400, "Not found") }
        queue.pushPending(account)
        queue.pushPending(account)

        assertEquals("Better soup", onServer(SOUP)?.title)
        assertEquals("Better soup", here(SOUP).title)
    }

    @Test
    fun `a folder deleted after its answer was lost is deleted on the server`() = runTest {
        val id = folderWithoutAnswer("Trips")
        create("https://lagos.com", title = "Lagos", folder = id)
        repository.deleteFolder(account, id).getOrThrow()
        queue.pushPending(account)
        download()

        assertEquals(listOf("Old", "Recipes"), server.liveFolders().map { it.title }.sorted())
        assertEquals(listOf("Old", "Recipes"), folderDao.stored.map { it.title }.sorted())
        assertEquals(setOf(-1), onServer("https://lagos.com")?.let(server::placesOf), "it never got to the folder")
    }

    @Test
    fun `a folder renamed after its answer was lost is another one`() = runTest {
        val id = folderWithoutAnswer("Trips")
        offline { repository.updateFolder(account, id, UpdateFolderRequest(title = "Journeys")) }
        queue.pushPending(account)

        assertEquals(1, server.liveFolders().count { it.title == "Journeys" })
        assertEquals(1, server.liveFolders().count { it.title == "Trips" }, "better than changing another one")
    }

    @Test
    fun `a folder that the web has made with the same name is another one`() = runTest {
        offline { repository.createFolder(account, "Trips", -1).getOrThrow() }
        server.addFolder("Trips")
        queue.pushPending(account)

        assertEquals(2, server.liveFolders().count { it.title == "Trips" })
    }

    // ── The session is closed while something goes up ──

    @Test
    fun `what was being saved is not deleted when signing in again`() = runTest {
        server.afterNext("create") { repository.clearLocalCache() }
        create("https://bread.com", title = "Bread")
        assertTrue(dao.stored.isEmpty())
        server.afterNext("create folder") { repository.clearLocalCache() }
        repository.createFolder(account, "Trips", -1)
        assertTrue(dao.stored.isEmpty() && folderDao.stored.isEmpty())

        queue.pushPending(account)
        assertEquals("Bread", onServer("https://bread.com")?.title)
        assertEquals(1, server.liveFolders().count { it.title == "Trips" })
    }

    // ── The order in which things were done ──

    @Test
    fun `one that is deleted while it is being moved is deleted`() = runTest {
        val id = here(SOUP).id
        server.beforeNext("update") { repository.deleteBookmark(account, id).getOrThrow() }
        edit(SOUP, UpdateBookmarkRequest(folders = listOf(old)))

        assertNull(onServer(SOUP))
        assertTrue(dao.stored.isEmpty())
    }

    @Test
    fun `what is changed while another change goes up goes up behind it`() = runTest {
        server.beforeNext("update") { edit(SOUP, UpdateBookmarkRequest(title = "Second")) }
        edit(SOUP, UpdateBookmarkRequest(title = "First"))

        assertEquals("Second", onServer(SOUP)?.title)
        assertEquals("Second" to BookmarksSyncStatus.SYNCED, here(SOUP).let { it.title to it.syncStatus })
        assertEquals(2, server.calls.count { it == "update" })
    }

    @Test
    fun `and what is changed while that one goes up too`() = runTest {
        server.beforeNext("update") {
            edit(SOUP, UpdateBookmarkRequest(title = "Second"))
            server.beforeNext("update") { edit(SOUP, UpdateBookmarkRequest(title = "Third")) }
        }
        edit(SOUP, UpdateBookmarkRequest(title = "First"))

        assertEquals("Third", onServer(SOUP)?.title)
        assertEquals(BookmarksSyncStatus.SYNCED, here(SOUP).syncStatus)
    }

    @Test
    fun `what is changed while it is being created goes up behind it`() = runTest {
        server.beforeNext("create") {
            edit("https://bread.com", UpdateBookmarkRequest(title = "Second", url = "https://bakery.com"))
        }
        create("https://bread.com", title = "First")
        queue.pushPending(account)

        assertEquals("Second", onServer("https://bakery.com")?.title)
        assertNull(onServer("https://bread.com"), "it had just been made for this one")
        assertEquals(BookmarksSyncStatus.SYNCED, here("https://bakery.com").syncStatus)
    }


    @Test
    fun `one that is deleted offline and saved again stays`() = runTest {
        offline {
            repository.deleteBookmark(account, here(SOUP).id)
            create(SOUP, title = "Soup again")
        }
        queue.pushPending(account)

        assertEquals("Soup again", onServer(SOUP)?.title)
        assertEquals("Soup again", here(SOUP).title)
    }

    @Test
    fun `the same when the connection is back before saving it`() = runTest {
        offline { repository.deleteBookmark(account, here(SOUP).id) }
        create(SOUP, title = "Soup again")
        queue.pushPending(account)

        assertEquals("Soup again", onServer(SOUP)?.title)
        assertEquals("Soup again", here(SOUP).title)
        assertEquals(setOf(-1), onServer(SOUP)?.let(server::placesOf), "it was deleted from the folder it was in")
    }

    @Test
    fun `it does not matter how the address is written`() = runTest {
        offline { edit(SOUP, UpdateBookmarkRequest(url = "https://soup.com/new")) }
        create("https://SOUP.com", title = "Another soup")
        queue.pushPending(account)

        assertEquals("Soup", onServer("https://soup.com/new")?.title)
        assertEquals("Another soup", onServer(SOUP)?.title)
    }

    @Test
    fun `giving one the address of another that has been deleted does not erase that one`() = runTest {
        create("https://bread.com", title = "Bread")
        offline {
            repository.deleteBookmark(account, here(SOUP).id).getOrThrow()
            edit("https://bread.com", UpdateBookmarkRequest(url = SOUP))
        }
        queue.pushPending(account)

        assertTrue(server.erased.isEmpty() && server.marks.values.any { it.title == "Soup" }, "it is in the trash")
        assertNull(onServer(SOUP))
    }

    @Test
    fun `the address that another one has just left makes a new one`() = runTest {
        offline {
            edit(SOUP, UpdateBookmarkRequest(url = "https://soup.com/new"))
            create(SOUP, title = "Another soup")
        }
        queue.pushPending(account)

        assertEquals("Soup", onServer("https://soup.com/new")?.title)
        assertEquals("Another soup", onServer(SOUP)?.title)
    }

    @Test
    fun `the same when the connection is back before saving the new one`() = runTest {
        offline { edit(SOUP, UpdateBookmarkRequest(url = "https://soup.com/new")) }
        create(SOUP, title = "Another soup")
        queue.pushPending(account)

        assertEquals("Soup", onServer("https://soup.com/new")?.title)
        assertEquals("Another soup", onServer(SOUP)?.title)
    }

    @Test
    fun `a new one waits while its address has not been left free`() = runTest {
        offline {
            edit(SOUP, UpdateBookmarkRequest(url = "https://soup.com/new"))
            create(SOUP, title = "Another soup")
        }
        server.beforeNext("bookmark") { throw NoAnswer() }
        queue.pushPending(account)
        queue.pushPending(account)

        assertEquals("Soup", onServer("https://soup.com/new")?.title)
        assertEquals("Another soup", onServer(SOUP)?.title)
    }

    @Test
    fun `one whose answer was lost and is saved again while it is being deleted stays`() = runTest {
        val id = createWithoutAnswer("https://bread.com", "Bread")
        offline { repository.deleteBookmark(account, id).getOrThrow() }
        server.beforeNext("take out") { create("https://bread.com", title = "Bread again") }
        queue.pushPending(account)

        assertEquals("Bread again", onServer("https://bread.com")?.title)
    }

    @Test
    fun `the same with the address that the deleted one had`() = runTest {
        offline {
            val id = here(SOUP).id
            repository.updateBookmark(account, id, UpdateBookmarkRequest(url = "https://stew.com"))
            repository.deleteBookmark(account, id).getOrThrow()
        }
        server.beforeNext("take out") { create(SOUP, title = "Soup again", folder = recipes) }
        queue.pushPending(account)

        assertEquals("Soup again", onServer(SOUP)?.title)
    }

    @Test
    fun `a folder renamed again while another one goes up keeps its last name`() = runTest {
        offline {
            repository.updateFolder(account, recipes, UpdateFolderRequest(title = "Dishes"))
            repository.updateFolder(account, old, UpdateFolderRequest(title = "Older"))
        }
        server.afterNext("update folder") {
            val other = if (server.folders.getValue(recipes).title == "Dishes") old else recipes
            repository.updateFolder(account, other, UpdateFolderRequest(title = "The last name")).getOrThrow()
        }
        queue.pushPending(account)

        assertEquals(1, server.liveFolders().count { it.title == "The last name" })
    }

    @Test
    fun `the queue does not take up what is no longer waiting`() = runTest {
        val soup = here(SOUP).id
        create("https://bread.com", title = "Bread")
        val bread = here("https://bread.com").id
        offline {
            repository.updateBookmark(account, soup, UpdateBookmarkRequest(title = "Old"))
            repository.updateBookmark(account, bread, UpdateBookmarkRequest(title = "Old"))
        }
        // While the first one goes up, the other one is changed again and goes up by itself.
        server.beforeNext("update") {
            val other = dao.stored.last { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.id
            repository.updateBookmark(account, other, UpdateBookmarkRequest(title = "New")).getOrThrow()
        }
        queue.pushPending(account)

        assertEquals(listOf("New", "Old"), server.liveMarks().map { it.title }.sorted())
    }

    @Test
    fun `what is changed while the queue takes it up goes up behind it`() = runTest {
        offline { edit(SOUP, UpdateBookmarkRequest(title = "First")) }
        server.beforeNext("update") { edit(SOUP, UpdateBookmarkRequest(title = "Second")) }
        queue.pushPending(account)

        assertEquals("Second", onServer(SOUP)?.title)
        assertEquals(BookmarksSyncStatus.SYNCED, here(SOUP).syncStatus)
    }

    // ── Folders ──

    @Test
    fun `a folder whose answer was lost is not made twice`() = runTest {
        server.afterNext("create folder") { throw NoAnswer() }
        repository.createFolder(account, "Trips", -1).getOrThrow()
        create("https://lagos.com", folder = folderDao.stored.single { it.title == "Trips" }.id)
        queue.pushPending(account)

        val trips = server.liveFolders().single { it.title == "Trips" }
        assertEquals(setOf(trips.id), onServer("https://lagos.com")?.let(server::placesOf))
        assertEquals(1, folderDao.stored.count { it.title == "Trips" })
    }

    @Test
    fun `nor if the folders are downloaded before trying again`() = runTest {
        server.afterNext("create folder") { throw NoAnswer() }
        repository.createFolder(account, "Trips", -1).getOrThrow()
        download()
        assertEquals(1, folderDao.stored.count { it.title == "Trips" }, "it would be seen twice")
        queue.pushPending(account)
        download()

        assertEquals(1, server.liveFolders().count { it.title == "Trips" })
        assertEquals(1, folderDao.stored.count { it.title == "Trips" })
    }

    @Test
    fun `two folders with the same name are two`() = runTest {
        repository.createFolder(account, "Recipes", -1).getOrThrow()
        offline { repository.createFolder(account, "Recipes", -1).getOrThrow() }
        queue.pushPending(account)

        assertEquals(3, server.liveFolders().count { it.title == "Recipes" })
    }

    @Test
    fun `renaming a folder offline does not bring it back from where it was moved on the web`() = runTest {
        offline { repository.updateFolder(account, recipes, UpdateFolderRequest(title = "Cooking")) }
        server.folders[recipes] = server.folders.getValue(recipes).copy(parent = old)
        queue.pushPending(account)

        assertEquals("Cooking" to old, server.folders[recipes]?.let { it.title to it.parent })
    }

    @Test
    fun `nor does moving it take away its new name`() = runTest {
        offline {
            repository.updateFolder(account, recipes, UpdateFolderRequest(title = "Recipes", parentFolder = old))
        }
        server.folders[recipes] = server.folders.getValue(recipes).copy(title = "Cooking")
        queue.pushPending(account)

        assertEquals("Cooking" to old, server.folders[recipes]?.let { it.title to it.parent })
    }

    @Test
    fun `a folder renamed and moved offline goes up with both changes`() = runTest {
        offline {
            repository.updateFolder(account, recipes, UpdateFolderRequest(title = "Cooking"))
            repository.updateFolder(account, recipes, UpdateFolderRequest(parentFolder = old))
        }
        queue.pushPending(account)

        assertEquals("Cooking" to old, server.folders[recipes]?.let { it.title to it.parent })
        assertEquals(BookmarksSyncStatus.SYNCED, folderDao.stored.single { it.id == recipes }.syncStatus)
    }

    @Test
    fun `a folder made inside one that the web has deleted goes to the root`() = runTest {
        server.trashFolder(old)
        val made = repository.createFolder(account, "Trips", old).getOrThrow()

        assertEquals(-1, made.parentFolder)
        assertTrue(server.isLive(made.id), "nobody would see it")
        assertEquals(-1, folderDao.stored.single { it.id == made.id }.parentFolder)
    }

    @Test
    fun `an edit is not lost with a folder that no longer has the bookmark`() = runTest {
        offline {
            repository.deleteFolder(account, recipes)
            edit(SOUP, UpdateBookmarkRequest(title = "Better soup"))
        }
        server.change(here(SOUP).id) { it.copy(places = mapOf(old to true)) }
        queue.pushPending(account)

        assertEquals("Better soup", onServer(SOUP)?.title)
    }

    @Test
    fun `a new address is saved even if the folder is gone`() = runTest {
        val id = here(SOUP).id
        offline {
            val changes = UpdateBookmarkRequest("https://soup.com/new", title = "Better soup", folders = listOf(old))
            edit(SOUP, changes)
        }
        server.trashFolder(old)
        queue.pushPending(account)

        val mark = server.marks.getValue(id)
        assertEquals("https://soup.com/new" to "Better soup", mark.url to mark.title)
        assertEquals(setOf(recipes), server.placesOf(mark))
        assertEquals("https://soup.com/new", dao.stored.single().url)
        assertEquals(1, queue.notices.value.size)
    }

    @Test
    fun `a folder that went to the root and whose answer was lost is not seen twice`() = runTest {
        server.trashFolder(old)
        server.afterNext("create folder") { throw NoAnswer() }
        repository.createFolder(account, "Trips", old).getOrThrow()
        download()
        assertEquals(1, folderDao.stored.count { it.title == "Trips" })
        queue.pushPending(account)

        assertEquals(1, server.liveFolders().count { it.title == "Trips" })
    }

    @Test
    fun `a new one is not put in a folder that is being deleted`() = runTest {
        offline {
            create("https://bread.com", title = "Bread", folder = recipes)
            edit(SOUP, UpdateBookmarkRequest(folders = listOf(old)))
            repository.deleteFolder(account, recipes).getOrThrow()
            repository.deleteFolder(account, old).getOrThrow()
        }
        server.afterNext("delete folder") { throw NoAnswer() }
        queue.pushPending(account)
        queue.pushPending(account)

        assertEquals(setOf(-1), onServer("https://bread.com")?.let(server::placesOf))
        assertEquals(setOf(-1), onServer(SOUP)?.let(server::placesOf))
    }

    @Test
    fun `nor is a deletion lost with a folder where the bookmark had not arrived`() = runTest {
        offline {
            edit(SOUP, UpdateBookmarkRequest(folders = listOf(old)))
            repository.deleteBookmark(account, here(SOUP).id).getOrThrow()
        }
        repository.deleteFolder(account, old).getOrThrow()
        queue.pushPending(account)

        assertNull(onServer(SOUP))
    }

    @Test
    fun `a new name is saved even if the folder cannot be moved`() = runTest {
        offline {
            repository.updateFolder(account, recipes, UpdateFolderRequest(title = "Cooking", parentFolder = old))
        }
        server.trashFolder(old)
        queue.pushPending(account)

        assertEquals("Cooking" to -1, server.folders[recipes]?.let { it.title to it.parent })
        assertEquals("Cooking" to -1, folderDao.stored.single { it.id == recipes }.let { it.title to it.parentFolder })
        assertEquals(1, queue.notices.value.size)
    }

    // ── Tags ──

    @Test
    fun `a tag deleted offline and put again later stays where it was put`() = runTest {
        offline {
            repository.deleteTag(account, "dinner").getOrThrow()
            edit(SOUP, UpdateBookmarkRequest(tags = listOf("dinner", "winter")))
        }
        queue.pushPending(account)
        download()

        assertEquals(setOf("dinner", "winter"), onServer(SOUP)?.tags)
        assertEquals(setOf("dinner", "winter"), here(SOUP).tagList.toSet())
    }

    @Test
    fun `the old name of a tag can be used again`() = runTest {
        server.add("https://bread.com", "Bread", tags = setOf("dinner"))
        download()
        offline {
            repository.renameTag(account, "dinner", "supper").getOrThrow()
            edit("https://bread.com", UpdateBookmarkRequest(tags = listOf("dinner")))
        }
        queue.pushPending(account)
        download()

        assertEquals(setOf("supper"), onServer(SOUP)?.tags)
        assertEquals(setOf("dinner"), onServer("https://bread.com")?.tags)
    }

    @Test
    fun `a tag that joined another one offline and is then deleted takes both away`() = runTest {
        server.add("https://bread.com", "Bread", tags = setOf("supper"))
        download()
        offline {
            repository.renameTag(account, "dinner", "supper").getOrThrow()
            repository.deleteTag(account, "supper").getOrThrow()
        }
        queue.pushPending(account)

        assertEquals(emptySet(), server.tags())
    }

    @Test
    fun `and if it is renamed again both change`() = runTest {
        server.add("https://bread.com", "Bread", tags = setOf("supper"))
        download()
        offline {
            repository.renameTag(account, "dinner", "supper").getOrThrow()
            repository.renameTag(account, "supper", "evening").getOrThrow()
        }
        queue.pushPending(account)

        assertEquals(setOf("evening"), server.tags())
    }

    @Test
    fun `a tag is deleted also from what has been tagged offline`() = runTest {
        offline {
            create("https://bread.com", title = "Bread")
            edit("https://bread.com", UpdateBookmarkRequest(tags = listOf("bakery")))
            repository.deleteTag(account, "bakery").getOrThrow()
        }
        queue.pushPending(account)

        assertEquals(setOf("dinner"), server.tags())
    }

    @Test
    fun `two renames in a chain do not end in the same tag`() = runTest {
        server.add("https://bread.com", "Bread", tags = setOf("supper"))
        download()
        offline {
            repository.renameTag(account, "supper", "evening").getOrThrow()
            repository.renameTag(account, "dinner", "supper").getOrThrow()
        }
        queue.pushPending(account)

        assertEquals(setOf("supper"), onServer(SOUP)?.tags)
        assertEquals(setOf("evening"), onServer("https://bread.com")?.tags)
    }

    @Test
    fun `nor if the first one has to be tried again`() = runTest {
        server.add("https://bread.com", "Bread", tags = setOf("supper"))
        download()
        offline {
            repository.renameTag(account, "supper", "evening").getOrThrow()
            repository.renameTag(account, "dinner", "supper").getOrThrow()
        }
        server.beforeNext("rename tag") { throw NoAnswer() }
        queue.pushPending(account)
        queue.pushPending(account)

        assertEquals(setOf("supper"), onServer(SOUP)?.tags)
        assertEquals(setOf("evening"), onServer("https://bread.com")?.tags)
    }

    @Test
    fun `a tag deleted while the queue renames it is deleted`() = runTest {
        offline { repository.renameTag(account, "dinner", "supper").getOrThrow() }
        server.beforeNext("rename tag") { repository.deleteTag(account, "supper").getOrThrow() }
        queue.pushPending(account)
        queue.pushPending(account)

        assertEquals(emptySet(), server.tags())
        assertTrue(tagDao.stored.isEmpty())
    }

    @Test
    fun `the queue leaves alone the tag that is going up`() = runTest {
        server.beforeNext("rename tag") { queue.pushPending(account) }
        repository.renameTag(account, "dinner", "supper").getOrThrow()

        assertEquals(1, server.calls.count { it == "rename tag" })
    }

    @Test
    fun `a rename whose answer was lost can be changed again`() = runTest {
        server.afterNext("rename tag") { throw NoAnswer() }
        repository.renameTag(account, "dinner", "supper").getOrThrow()
        offline { repository.renameTag(account, "supper", "evening").getOrThrow() }
        queue.pushPending(account)
        assertEquals(setOf("evening"), server.tags())

        server.afterNext("rename tag") { throw NoAnswer() }
        repository.renameTag(account, "evening", "night").getOrThrow()
        repository.deleteTag(account, "night").getOrThrow()
        assertEquals(emptySet(), server.tags())
    }

    @Test
    fun `a change that waits for a tag goes on waiting when its address is saved again`() = runTest {
        offline {
            repository.renameTag(account, "dinner", "supper").getOrThrow()
            edit(SOUP, UpdateBookmarkRequest(tags = listOf("dinner")))
        }
        create(SOUP)
        queue.pushPending(account)

        assertEquals(setOf("dinner"), onServer(SOUP)?.tags)
    }

    @Test
    fun `also when the tag has to be tried again`() = runTest {
        offline {
            repository.renameTag(account, "dinner", "supper").getOrThrow()
            edit(SOUP, UpdateBookmarkRequest(tags = listOf("dinner")))
        }
        server.beforeNext("rename tag") { throw HttpException(500, "no") }
        queue.pushPending(account)
        queue.pushPending(account)

        assertEquals(setOf("dinner"), onServer(SOUP)?.tags)
    }

    @Test
    fun `and when it is put while another change goes up`() = runTest {
        server.beforeNext("rename tag") { throw HttpException(500, "no") }
        server.beforeNext("update") {
            repository.renameTag(account, "dinner", "supper")
            edit(SOUP, UpdateBookmarkRequest(tags = listOf("dinner")))
        }
        edit(SOUP, UpdateBookmarkRequest(title = "Better soup"))
        queue.pushPending(account)

        assertEquals(setOf("dinner"), onServer(SOUP)?.tags)
    }

    @Test
    fun `a tag that is put again while it is being deleted stays`() = runTest {
        offline { repository.renameTag(account, "dinner", "supper").getOrThrow() }
        server.beforeNext("delete tag") { edit(SOUP, UpdateBookmarkRequest(tags = listOf("supper"))) }
        repository.deleteTag(account, "supper").getOrThrow()
        queue.pushPending(account)

        assertEquals(setOf("supper"), onServer(SOUP)?.tags)
    }

    @Test
    fun `a tag renamed and renamed back at once can be deleted`() = runTest {
        server.beforeNext("rename tag") { repository.renameTag(account, "supper", "dinner").getOrThrow() }
        repository.renameTag(account, "dinner", "supper").getOrThrow()
        queue.pushPending(account)
        assertEquals(setOf("dinner"), server.tags())
        assertEquals(listOf("dinner"), here(SOUP).tagList)

        repository.deleteTag(account, "dinner").getOrThrow()
        assertEquals(emptySet(), server.tags())
    }

    @Test
    fun `a tag deleted while it is being renamed is deleted`() = runTest {
        server.beforeNext("rename tag") { repository.deleteTag(account, "supper").getOrThrow() }
        repository.renameTag(account, "dinner", "supper").getOrThrow()
        queue.pushPending(account)

        assertEquals(emptySet(), server.tags())
        assertTrue(tagDao.stored.isEmpty())
    }

    // ── While the list is on its way ──

    @Test
    fun `a list that was asked for before does not bring back what has been deleted`() = runTest {
        val id = here(SOUP).id
        server.afterNext("list") { repository.deleteBookmark(account, id).getOrThrow() }
        download()
        assertTrue(dao.stored.isEmpty())
    }

    @Test
    fun `nor takes away what has been written`() = runTest {
        server.afterNext("list") { edit(SOUP, UpdateBookmarkRequest(title = "Better soup")) }
        download()
        assertEquals("Better soup", here(SOUP).title)
    }

    @Test
    fun `the same with the folders`() = runTest {
        server.afterNext("folders") {
            repository.updateFolder(account, recipes, UpdateFolderRequest(title = "Cooking")).getOrThrow()
            repository.deleteFolder(account, old).getOrThrow()
        }
        download()
        assertEquals(listOf("Cooking"), folderDao.stored.map { it.title })
    }

    // ── What the web has done meanwhile ──

    @Test
    fun `deleting one that was moved on the web deletes it`() = runTest {
        val id = here(SOUP).id
        server.change(id) { it.copy(places = mapOf(old to true, -1 to true)) }

        repository.deleteBookmark(account, id).getOrThrow()

        assertNull(onServer(SOUP))
        assertTrue(server.erased.isEmpty(), "it is in the trash")
    }

    @Test
    fun `an edit of one that is in the trash of the server is told`() = runTest {
        val id = here(SOUP).id
        offline { edit(SOUP, UpdateBookmarkRequest(title = "Better soup")) }
        server.moveToTrash(id)
        queue.pushPending(account)

        assertTrue(dao.stored.isEmpty(), "it would stay here for ever: the server does not have it in any list")
        assertEquals(1, queue.notices.value.size)
        assertEquals("Better soup", server.marks[id]?.title, "it can be got back as the user left it")
    }

    @Test
    fun `the same when its address has also been changed`() = runTest {
        val id = here(SOUP).id
        offline { edit(SOUP, UpdateBookmarkRequest(title = "Better soup", url = "https://soup.com/new")) }
        server.moveToTrash(id)
        queue.pushPending(account)

        assertTrue(dao.stored.isEmpty())
        assertEquals("Better soup" to server.normal(SOUP), server.marks[id]?.let { it.title to it.url })
    }

    @Test
    fun `changing the address of one that is in the trash does not delete it for good`() = runTest {
        val id = here(SOUP).id
        server.afterNext("update") { throw NoAnswer() }
        edit(SOUP, UpdateBookmarkRequest(url = "https://soup.com/new"))
        server.moveToTrash(id)
        queue.pushPending(account)

        assertTrue(server.erased.isEmpty())
        assertTrue(dao.stored.isEmpty())
    }

    @Test
    fun `one that does not know in which folder it is does not go up without any`() = runTest {
        // The server deletes for good one that is left without folders.
        val row = here(SOUP)
        dao.upsertBookmark(
            row.copy(folders = "", title = "Better soup", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )
        queue.pushPending(account)

        assertEquals("Better soup" to setOf(recipes), onServer(SOUP)?.let { it.title to server.placesOf(it) })
    }

    @Test
    fun `leaving the folder as it was does not undo a move made on the web`() = runTest {
        val row = here(SOUP)
        dao.upsertBookmark(row.copy(folders = "$recipes|-1"))
        server.change(row.id) { it.copy(places = mapOf(old to true)) }
        edit(SOUP, UpdateBookmarkRequest(title = "Better soup", folders = listOf(-1, recipes)))

        assertEquals("Better soup" to setOf(old), onServer(SOUP)?.let { it.title to server.placesOf(it) })
    }

    private companion object {
        const val SOUP = "https://soup.com"
    }
}
