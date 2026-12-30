package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateBookmarkRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.CreateFolderRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateBookmarkRequestDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.UpdateFolderRequestDTO
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The repository and the queue against a server with the rules of the real one, which says that all went well about
 * things it has not done, or that have deleted a bookmark for good.
 */
class BookmarksServerRulesTest {

    private lateinit var server: Server
    private lateinit var dao: FakeBookmarkDao
    private lateinit var folderDao: FakeBookmarkFolderDao
    private lateinit var repository: BookmarksRepositoryImpl
    private lateinit var queue: BookmarksSyncManager

    private val account = NextcloudAccount(
        id = "test-id", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pass",
        displayName = "Alice"
    )
    private val accId = "alice@https://cloud.test.com"

    // The ids of what is created offline, from the oldest to the newest. What was uploaded with each one is remembered, so
    // they cannot be the same in every test.
    private val temp1 = TempIds.next()
    private val temp2 = TempIds.next()
    private val temp3 = TempIds.next()

    @BeforeTest
    fun setup() {
        server = Server()
        dao = FakeBookmarkDao()
        folderDao = FakeBookmarkFolderDao()
        val tagDao = FakeBookmarkTagDao()
        val guard = SignOutGuard()
        repository = BookmarksRepositoryImpl(server, dao, folderDao, tagDao, MapSettings(), guard)
        queue = BookmarksSyncManager(server, dao, folderDao, tagDao, guard)
    }

    /** A bookmark that is on both sides. */
    private fun bookmark(id: Int, vararg folders: Int, owner: String = "alice", url: String = "https://$id.com") {
        server.bookmarks[id] = bookmarkDTO(id, url = url, title = "B$id", folders = folders.toList()).copy(userId = owner)
        dao.stored += bookmarkEntity(id, accId, url = url, title = "B$id", folders = folders.joinToString("|"))
            .copy(userId = owner)
    }

    private fun folder(id: Int, parent: Int = -1, owner: String = "alice") {
        server.folders[id] = folderDTO(id, parentFolder = parent).copy(userId = owner)
        folderDao.stored += folderEntity(id, accId, parentFolder = parent)
    }

    private fun edit(id: Int, fields: String, change: BookmarkEntity.() -> BookmarkEntity) {
        val row = dao.stored.single { it.id == id }
        dao.stored.remove(row)
        dao.stored += row.change().copy(syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingFields = fields)
    }

    private fun local(id: Int): BookmarkEntity? = dao.stored.firstOrNull { it.id == id }
    private fun localFolder(id: Int): BookmarkFolderEntity? = folderDao.stored.firstOrNull { it.id == id }
    private suspend fun move(id: Int, to: Int) =
        repository.updateBookmark(account, id, UpdateBookmarkRequest(folders = listOf(to)))

    // ── Moving a bookmark ──

    @Test
    fun `whoever signs in with their email moves their bookmarks as anybody else`() = runTest {
        // Taken for somebody else's, it would be copied and go off the device until the next download.
        folder(1); bookmark(10, 1)
        val signedIn = account.copy(username = "alice@example.com", userId = "alice")
        val row = dao.stored.single().copy(accountId = "alice@example.com@https://cloud.test.com")
        dao.stored.clear()
        dao.stored += row

        val moved = repository.updateBookmark(signedIn, 10, UpdateBookmarkRequest(folders = listOf(-1)))

        assertTrue(moved.isSuccess)
        assertEquals(listOf(-1), server.bookmarks.getValue(10).folders)
        assertEquals(BookmarksSyncStatus.SYNCED, local(10)?.syncStatus)
    }

    @Test
    fun `moving a bookmark between my folders is one request`() = runTest {
        folder(1); folder(2); bookmark(10, 1)

        assertTrue(move(10, to = 2).isSuccess)

        assertEquals(listOf(2), server.bookmarks[10]?.folders)
        assertEquals(BookmarksSyncStatus.SYNCED, local(10)?.syncStatus)
        assertTrue(server.trash.isEmpty(), "taking it out of a folder would leave a copy in the trash")
    }

    @Test
    fun `moving a bookmark to a folder deleted on the web does not delete the bookmark`() = runTest {
        folder(1); folder(2); bookmark(10, 1)
        server.folders.remove(2)

        val result = move(10, to = 2)

        assertTrue(result.isFailure)
        assertEquals(listOf(1), assertNotNull(server.bookmarks[10], "it is deleted for good").folders)
        assertEquals(listOf(1), local(10)?.folderIds)
    }

    @Test
    fun `the same when it was moved offline and it is also told`() = runTest {
        folder(1); folder(2); bookmark(10, 1)
        edit(10, "folders,title") { copy(folders = "2", title = "New title") }
        server.trashedFolders += 2

        queue.pushPending(account)

        assertEquals(listOf(1), server.bookmarks[10]?.folders)
        assertEquals("New title", server.bookmarks[10]?.title, "the title has nothing to do with the folder")
        assertEquals(listOf(1), local(10)?.folderIds)
        assertEquals("New title", local(10)?.title)
        assertEquals(1, queue.notices.value.size)
        queue.noticesShown(queue.notices.value)
        assertTrue(queue.notices.value.isEmpty())
    }

    @Test
    fun `taking a bookmark of somebody else out of a shared folder does not delete it`() = runTest {
        folder(1); folder(5, owner = "bob"); bookmark(10, 5, owner = "bob")

        assertTrue(move(10, to = 1).isSuccess)

        val copy = server.bookmarks.values.single()
        assertEquals("alice", copy.userId)
        assertEquals(listOf(1), copy.folders)
        assertEquals(listOf(10), server.trash, "the one of bob goes to his trash")
        assertNull(local(10), "the copy has another id")
    }

    @Test
    fun `taking one of mine to a folder of somebody else copies it there`() = runTest {
        folder(1); folder(5, owner = "bob"); bookmark(10, 1)

        assertTrue(move(10, to = 5).isSuccess)

        assertEquals(listOf("bob" to listOf(5)), server.bookmarks.values.map { it.userId to it.folders })
    }

    @Test
    fun `without knowing which folders there are a moved bookmark waits`() = runTest {
        folder(1); folder(2); bookmark(10, 1)
        server.treeFails = true

        assertTrue(move(10, to = 2).isSuccess)

        assertEquals(BookmarksSyncStatus.PENDING_UPDATE, local(10)?.syncStatus)
        assertEquals(listOf(1), server.bookmarks[10]?.folders)
    }

    @Test
    fun `a bookmark moved offline and then deleted leaves the folder where it really is`() = runTest {
        folder(1); folder(2); bookmark(10, 1)
        edit(10, "folders") { copy(folders = "2") }

        assertTrue(repository.deleteBookmark(account, 10).isSuccess)

        assertEquals(listOf(10), server.trash)
        assertNull(local(10))
    }

    // ── What the server refuses ──

    @Test
    fun `changing the address to one that another bookmark has is undone and told`() = runTest {
        bookmark(10, -1); bookmark(11, -1, url = "https://taken.com")

        val result = repository.updateBookmark(account, 10, UpdateBookmarkRequest(url = "https://taken.com"))

        assertTrue(result.isFailure)
        assertEquals("https://10.com", local(10)?.url)
        assertEquals(BookmarksSyncStatus.SYNCED, local(10)?.syncStatus)
    }

    @Test
    fun `editing a bookmark deleted on the web takes it off the device`() = runTest {
        bookmark(10, -1)
        server.bookmarks.remove(10)

        assertTrue(repository.updateBookmark(account, 10, UpdateBookmarkRequest(title = "x")).isFailure)

        assertNull(local(10))
    }

    @Test
    fun `an edit with no connection is still queued`() = runTest {
        bookmark(10, -1)
        server.offline = true

        assertTrue(repository.updateBookmark(account, 10, UpdateBookmarkRequest(title = "x")).isSuccess)

        assertEquals(BookmarksSyncStatus.PENDING_UPDATE, local(10)?.syncStatus)
    }

    @Test
    fun `renaming a folder deleted on the web leaves the queue`() = runTest {
        folder(1)
        folderDao.stored.clear()
        folderDao.stored += folderEntity(1, accId, title = "New", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        server.folders.clear()

        queue.pushPending(account)

        assertNull(localFolder(1))
        assertEquals(1, queue.notices.value.size)
    }

    @Test
    fun `a folder is not moved to one that is in the trash`() = runTest {
        folder(1); folder(2)
        server.trashedFolders += 2

        val result = repository.updateFolder(account, 1, UpdateFolderRequest(parentFolder = 2))

        assertTrue(result.isFailure)
        assertEquals(-1, server.folders[1]?.parentFolder)
        assertEquals(-1, localFolder(1)?.parentFolder)
    }

    @Test
    fun `a folder does not go inside one that has been put in it on the web`() = runTest {
        folder(1); folder(2)
        server.folders[3] = folderDTO(3, parentFolder = 1).copy(userId = "alice")
        server.folders[2] = folderDTO(2, parentFolder = 3).copy(userId = "alice") // 1 > 3 > 2, and here 2 is still outside

        val result = repository.updateFolder(account, 1, UpdateFolderRequest(parentFolder = 2))

        assertTrue(result.isFailure)
        assertEquals(-1, server.folders[1]?.parentFolder)
        assertEquals(-1, localFolder(1)?.parentFolder)
    }

    @Test
    fun `a folder that the server does not let you delete comes back`() = runTest {
        // It answers that all went well.
        folder(1, owner = "bob")
        server.readOnlyFolders += 1

        assertTrue(repository.deleteFolder(account, 1).isFailure)

        assertEquals(BookmarksSyncStatus.SYNCED, localFolder(1)?.syncStatus)
    }

    // ── Two changes at once ──

    @Test
    fun `a change made while another one goes up is not taken for uploaded`() = runTest {
        folder(1); bookmark(10, -1)
        server.whileUpdating = {
            server.whileUpdating = {}
            server.offline = true
            repository.updateBookmark(account, 10, UpdateBookmarkRequest(description = "second"))
            server.offline = false
        }

        repository.updateBookmark(account, 10, UpdateBookmarkRequest(title = "first"))

        assertEquals("second", local(10)?.description)
        assertEquals("first" to "second", server.bookmarks[10]?.let { it.title to it.description })
    }

    @Test
    fun `what is going up right now is not sent again by the queue`() = runTest {
        bookmark(10, -1)
        server.whileUpdating = {
            server.whileUpdating = {}
            queue.pushPending(account)
        }

        repository.updateBookmark(account, 10, UpdateBookmarkRequest(title = "x"))

        assertEquals(1, server.updates)
    }

    @Test
    fun `renaming a folder is a single request`() = runTest {
        folder(1)
        server.treeFails = true

        assertTrue(repository.updateFolder(account, 1, UpdateFolderRequest(title = "New")).isSuccess)

        assertEquals("New", server.folders[1]?.title)
        assertEquals(BookmarksSyncStatus.SYNCED, localFolder(1)?.syncStatus)
    }

    @Test
    fun `what is edited while a new bookmark goes up is uploaded behind it`() = runTest {
        dao.stored += bookmarkEntity(temp1, accId, title = "first", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        server.whileCreating = {
            repository.updateBookmark(account, temp1, UpdateBookmarkRequest(title = "second"))
        }

        queue.pushPending(account)

        val row = dao.stored.single()
        assertTrue(row.id > 0)
        assertEquals("second", row.title)
        assertEquals(BookmarksSyncStatus.SYNCED, row.syncStatus)
        assertEquals("second", server.bookmarks[row.id]?.title)
    }

    @Test
    fun `a new bookmark deleted while it goes up does not come back`() = runTest {
        dao.stored += bookmarkEntity(temp1, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        server.whileCreating = { repository.deleteBookmark(account, temp1) }

        queue.pushPending(account)

        assertTrue(dao.stored.isEmpty())
        assertTrue(server.bookmarks.isEmpty(), "it is in the trash")
    }

    @Test
    fun `an open form saves in the bookmark that has just got its real id`() = runTest {
        dao.stored += bookmarkEntity(temp1, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        queue.pushPending(account)

        assertTrue(repository.updateBookmark(account, temp1, UpdateBookmarkRequest(title = "from the form")).isSuccess)

        assertEquals("from the form", server.bookmarks.values.single().title)
    }

    @Test
    fun `a folder renamed while it goes up keeps the new name`() = runTest {
        folderDao.stored += folderEntity(temp1, accId, title = "first", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        server.whileCreating = { repository.updateFolder(account, temp1, UpdateFolderRequest(title = "second")) }

        queue.pushPending(account)

        val row = folderDao.stored.single()
        assertEquals("second", row.title)
        assertEquals(BookmarksSyncStatus.SYNCED, row.syncStatus, "the same upload takes it")
        assertEquals("second", server.folders[row.id]?.title)
    }

    @Test
    fun `two uploads at once create each thing once`() = runTest {
        dao.stored += bookmarkEntity(temp1, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        server.whileCreating = { delay(1_000) }

        val both = listOf(async { queue.pushPending(account) }, async { queue.pushPending(account) })
        both.forEach { it.await().getOrThrow() }

        assertEquals(1, server.created)
    }

    // ── Folders created offline ──

    @Test
    fun `a folder and the one inside it go up in the same upload`() = runTest {
        folderDao.stored += folderEntity(temp1, accId, title = "out", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        folderDao.stored += folderEntity(
            temp2, accId, title = "in", parentFolder = temp1, syncStatus = BookmarksSyncStatus.PENDING_CREATE
        )
        dao.stored += bookmarkEntity(temp3, accId, folders = "$temp2", syncStatus = BookmarksSyncStatus.PENDING_CREATE)

        queue.pushPending(account)

        val outer = server.folders.values.single { it.title == "out" }
        val inner = server.folders.values.single { it.title == "in" }
        assertEquals(outer.id, inner.parentFolder)
        assertEquals(listOf(inner.id), server.bookmarks.values.single().folders)
    }

    @Test
    fun `a bookmark created in a folder that has not gone up yet waits for it`() = runTest {
        folderDao.stored += folderEntity(temp1, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)

        val result = repository.createBookmark(account, "https://x.com", "X", folders = listOf(temp1))

        assertTrue(result.isSuccess)
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, dao.stored.single().syncStatus)
        assertEquals(0, server.created, "the server would refuse it")
    }

    @Test
    fun `deleting a folder created offline does not leave anything hanging from it`() = runTest {
        folderDao.stored += folderEntity(temp1, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        folderDao.stored += folderEntity(temp2, accId, parentFolder = temp1, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        folder(3)
        folderDao.upsertFolder(localFolder(3)!!.copy(parentFolder = temp1, syncStatus = BookmarksSyncStatus.PENDING_UPDATE))
        dao.stored += bookmarkEntity(temp3, accId, folders = "$temp2", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        bookmark(10, 3)
        edit(10, "folders") { copy(folders = "$temp1") }

        assertTrue(repository.deleteFolder(account, temp1).isSuccess)

        assertEquals(listOf(3), folderDao.stored.map { it.id }, "the subfolder that never went up goes with it")
        assertEquals(-1, localFolder(3)?.parentFolder, "the one of the server does not")
        assertEquals(listOf(-1), local(temp3)?.folderIds, "there would be no trash to restore it from")
        assertEquals(listOf(-1), local(10)?.folderIds)
        queue.pushPending(account)
        assertTrue(dao.stored.all { it.syncStatus == BookmarksSyncStatus.SYNCED })
    }

    // ── What goes away with a folder ──

    @Test
    fun `deleting a folder takes its bookmarks off the list at once`() = runTest {
        folder(1); folder(2, parent = 1); folder(3)
        bookmark(10, 1); bookmark(11, 2); bookmark(12, 1, 3); bookmark(13, 3)

        assertTrue(repository.deleteFolder(account, 1).isSuccess)

        assertEquals(setOf(12, 13), dao.stored.map { it.id }.toSet())
        assertEquals(listOf(3), local(12)?.folderIds)
        assertEquals(listOf(3), folderDao.stored.map { it.id })
    }

    @Test
    fun `a bookmark created in a folder that is gone is saved without one`() = runTest {
        dao.stored += bookmarkEntity(temp1, accId, title = "X", folders = "99", syncStatus = BookmarksSyncStatus.PENDING_CREATE)

        queue.pushPending(account)

        assertEquals(listOf(-1), server.bookmarks.values.single().folders)
        assertEquals(listOf(-1), dao.stored.single().folderIds)
        assertEquals(1, queue.notices.value.size)
    }

    @Test
    fun `nor is it saved in one that is in the trash where nobody would see it`() = runTest {
        folder(2)
        server.trashedFolders += 2
        dao.stored += bookmarkEntity(temp1, accId, folders = "2", syncStatus = BookmarksSyncStatus.PENDING_CREATE)

        queue.pushPending(account)
        repository.createBookmark(account, "https://x.com", "X", folders = listOf(2)).getOrThrow()

        assertEquals(listOf(listOf(-1), listOf(-1)), server.bookmarks.values.map { it.folders })
    }

    @Test
    fun `an answer without a list of folders does not mean that there are none`() = runTest {
        folder(1)
        server.treeIsEmpty = true

        server.folders.clear() // whatever it is, the server answers 404 to the change

        repository.updateFolder(account, 1, UpdateFolderRequest(title = "New"))

        assertEquals("New", localFolder(1)?.title, "it would be taken for deleted on the web")
        assertEquals(BookmarksSyncStatus.PENDING_UPDATE, localFolder(1)?.syncStatus)
    }

    @Test
    fun `a failure to reach the server is not a rejection`() = runTest {
        folderDao.stored += folderEntity(temp1, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        dao.stored += bookmarkEntity(temp2, accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        bookmark(10, -1)
        edit(10, "title") { copy(title = "x") }
        server.offline = true

        queue.pushPending(account)

        assertTrue(queue.notices.value.isEmpty())
        assertEquals(3, dao.stored.count { it.syncStatus != BookmarksSyncStatus.SYNCED } + folderDao.stored.size)
    }
}

/** What has been seen the server do, for the user alice. */
private class Server(base: BookmarksApi = FakeBookmarksApi()) : BookmarksApi by base {
    val bookmarks = mutableMapOf<Int, BookmarkDTO>()
    val folders = mutableMapOf<Int, FolderDTO>()
    val trash = mutableListOf<Int>()
    val trashedFolders = mutableSetOf<Int>()
    val readOnlyFolders = mutableSetOf<Int>()
    var offline = false
    var treeFails = false
    /** It answers, but it does not say which folders there are. */
    var treeIsEmpty = false
    var created = 0
    var whileUpdating: suspend () -> Unit = {}
    var whileCreating: suspend () -> Unit = {}
    var updates = 0
    private var nextId = 1_000

    private fun reach() {
        if (offline) throw IllegalStateException("no connection")
    }

    private fun ok(item: BookmarkDTO?) = BookmarkResponseDTO(status = "success", item = item)
    private fun ownerOf(folderId: Int) = if (folderId == -1) "alice" else folders[folderId]?.userId

    override suspend fun getBookmark(id: Int): BookmarkResponseDTO {
        reach()
        return ok(bookmarks[id] ?: throw HttpException(404, "Not found"))
    }

    override suspend fun createBookmark(request: CreateBookmarkRequestDTO): BookmarkResponseDTO {
        reach()
        whileCreating()
        val targets = request.folders
        if (targets.any { it != -1 && it !in folders }) throw HttpException(400, "Could not add bookmark")
        created++
        val item = bookmarkDTO(nextId++, url = request.url, title = request.title.orEmpty(), folders = targets)
            .copy(userId = "alice", added = 2_000)
        bookmarks[item.id] = item
        return ok(item)
    }

    override suspend fun updateBookmark(id: Int, request: UpdateBookmarkRequestDTO): BookmarkResponseDTO {
        reach()
        updates++
        whileUpdating()
        val bookmark = bookmarks[id] ?: throw HttpException(404, "Could not edit bookmark")
        if (request.url != null && bookmarks.values.any { it.id != id && it.url == request.url }) {
            throw HttpException(400, "Bookmark already exists")
        }
        val targets = request.folders
        if (targets != null) {
            // One of mine to a folder of somebody else.
            if (bookmark.userId == "alice" && targets.any { ownerOf(it).let { o -> o != null && o != "alice" } }) {
                throw HttpException(400, "Could not edit bookmark")
            }
            // To a folder that does not exist, or one of somebody else out of his: deleted, and "success".
            if (targets.none { ownerOf(it) == bookmark.userId }) {
                bookmarks.remove(id)
                return ok(null)
            }
        }
        val updated = bookmark.copy(
            url = request.url ?: bookmark.url,
            title = request.title ?: bookmark.title,
            description = request.description ?: bookmark.description,
            folders = targets ?: bookmark.folders
        )
        bookmarks[id] = updated
        return ok(updated)
    }

    override suspend fun addBookmarkToFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO {
        reach()
        val bookmark = bookmarks[bookmarkId] ?: throw HttpException(404, "Not found")
        val owner = ownerOf(folderId) ?: throw HttpException(404, "Not found")
        if (owner == bookmark.userId) {
            bookmarks[bookmarkId] = bookmark.copy(folders = bookmark.folders + folderId)
        } else {
            val copy = bookmark.copy(id = nextId++, userId = owner, folders = listOf(folderId))
            bookmarks[copy.id] = copy
        }
        return ok(null)
    }

    override suspend fun removeBookmarkFromFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO {
        reach()
        val bookmark = bookmarks[bookmarkId]?.takeIf { folderId in it.folders } ?: throw HttpException(404, "Not found")
        val left = bookmark.folders - folderId
        if (left.isEmpty()) {
            bookmarks.remove(bookmarkId)
            trash += bookmarkId
        } else {
            bookmarks[bookmarkId] = bookmark.copy(folders = left)
        }
        return ok(null)
    }

    override suspend fun getFolderHierarchy(root: Int, layers: Int?): FolderResponseDTO {
        reach()
        if (treeFails) throw IllegalStateException("timeout")
        if (treeIsEmpty) return FolderResponseDTO(status = "success")
        fun inside(parent: Int): List<FolderDTO> = folders.values
            .filter { it.parentFolder == parent && it.id !in trashedFolders }
            .map { it.copy(children = inside(it.id)) }
        return FolderResponseDTO(status = "success", data = inside(root))
    }

    override suspend fun createFolder(request: CreateFolderRequestDTO): FolderResponseDTO {
        reach()
        whileCreating()
        val parent = request.parentFolder
        if (parent != -1 && parent !in folders) throw HttpException(400, "Could not find parent folder")
        val item = folderDTO(nextId++, title = request.title, parentFolder = parent)
        folders[item.id] = item
        return FolderResponseDTO(status = "success", item = item)
    }

    override suspend fun updateFolder(id: Int, request: UpdateFolderRequestDTO): FolderResponseDTO {
        reach()
        val folder = folders[id] ?: throw HttpException(404, "Not found")
        val updated = folder.copy(
            title = request.title ?: folder.title, parentFolder = request.parentFolder ?: folder.parentFolder
        )
        folders[id] = updated
        return FolderResponseDTO(status = "success", item = updated)
    }

    /** It says that all went well also when it does nothing. */
    override suspend fun deleteFolder(id: Int): FolderResponseDTO {
        reach()
        if (id !in readOnlyFolders) trashedFolders += id
        return FolderResponseDTO(status = "success")
    }
}
