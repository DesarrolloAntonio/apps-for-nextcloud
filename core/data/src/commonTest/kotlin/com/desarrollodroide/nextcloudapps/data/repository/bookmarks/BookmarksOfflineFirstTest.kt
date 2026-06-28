package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Offline-first behaviour of the Bookmarks repo (F3.1 of OFFLINE_FIRST_WRITES_PLAN.md):
 * optimistic create/update/delete via [BookmarksSyncStatus], temp negative ids that never collide
 * with -1 (root), soft-delete by detaching from every parent folder, and anti-pisado on cache.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksOfflineFirstTest {

    private lateinit var fakeApi: FakeBookmarksApi
    private lateinit var dao: FakeBookmarkDao
    private lateinit var folderDao: FakeBookmarkFolderDao
    private lateinit var repository: BookmarksRepository

    private val account = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "alice",
        appPassword = "pass",
        displayName = "Alice"
    )
    private val accId = "alice@https://cloud.test.com"

    @BeforeTest
    fun setup() {
        fakeApi = FakeBookmarksApi()
        dao = FakeBookmarkDao()
        folderDao = FakeBookmarkFolderDao()
        repository = BookmarksRepositoryImpl(
            bookmarksApi = fakeApi,
            bookmarkDao = dao,
            bookmarkFolderDao = folderDao,
            bookmarkTagDao = StubBookmarkTagDao()
        )
    }

    // ==================== create ====================

    @Test
    fun createBookmark_online_reconcilesTempIdToServerId() = runTest {
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            item = bookmarkDTO(id = 10, url = "https://x.com")
        )

        val result = repository.createBookmark(account, url = "https://x.com", title = "X")

        assertTrue(result.isSuccess)
        assertEquals(10, result.getOrThrow().id)
        val all = dao.getAllBookmarks(accId)
        assertEquals(1, all.size) // temp row replaced, not duplicated
        assertEquals(10, all[0].id)
        assertEquals(BookmarksSyncStatus.SYNCED, all[0].syncStatus)
    }

    @Test
    fun createBookmark_offline_keepsOptimisticPendingCreate() = runTest {
        fakeApi.shouldFail = true

        val result = repository.createBookmark(account, url = "https://x.com", title = "X")

        assertTrue(result.isSuccess) // offline-first: the UI never sees the network failure
        val all = dao.getAllBookmarks(accId)
        assertEquals(1, all.size)
        val row = all[0]
        assertTrue(row.id < 0, "temp id must be negative")
        assertTrue(row.id != -1, "temp id must never be -1 (the root-folder sentinel)")
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, row.syncStatus)
    }

    @Test
    fun createBookmark_offline_allocatesDistinctIdsNeverMinusOne() = runTest {
        fakeApi.shouldFail = true

        repeat(6) { repository.createBookmark(account, url = "https://x$it.com", title = "X$it") }

        val ids = dao.getAllBookmarks(accId).map { it.id }
        assertEquals(6, ids.toSet().size, "all temp ids must be distinct")
        assertTrue(ids.all { it < 0 && it != -1 })
    }

    // ==================== update ====================

    @Test
    fun updateBookmark_cachedRow_offline_marksPendingUpdate() = runTest {
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId, title = "Old"))
        fakeApi.shouldFail = true

        val result = repository.updateBookmark(account, 5, UpdateBookmarkRequest(title = "New"))

        assertTrue(result.isSuccess)
        val row = dao.getBookmarkById(5, accId)!!
        assertEquals("New", row.title)
        assertEquals(BookmarksSyncStatus.PENDING_UPDATE, row.syncStatus)
    }

    @Test
    fun updateBookmark_pendingCreateRow_staysPendingCreate_noOnlineCall() = runTest {
        dao.stored.add(
            bookmarkEntity(id = -500, accountId = accId, title = "Old", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )

        val result = repository.updateBookmark(account, -500, UpdateBookmarkRequest(title = "New"))

        assertTrue(result.isSuccess)
        val row = dao.getBookmarkById(-500, accId)!!
        assertEquals("New", row.title)
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, row.syncStatus)
        assertTrue("updateBookmark" !in fakeApi.calledMethods) // id<0 never reaches the server
    }

    // ==================== delete ====================

    @Test
    fun deleteBookmark_online_detachesFromEveryParentFolderThenHardDeletesLocal() = runTest {
        dao.stored.add(bookmarkEntity(id = 7, accountId = accId, folders = "1|2|3"))

        val result = repository.deleteBookmark(account, 7)

        assertTrue(result.isSuccess)
        assertEquals(3, fakeApi.calledMethods.count { it == "removeBookmarkFromFolder" })
        assertTrue("deleteBookmark" !in fakeApi.calledMethods) // never the hard server-side delete
        assertNull(dao.getBookmarkById(7, accId))
    }

    @Test
    fun deleteBookmark_offline_keepsPendingDeleteAndHidesFromVisible() = runTest {
        dao.stored.add(bookmarkEntity(id = 7, accountId = accId, folders = "1"))
        fakeApi.shouldFail = true

        val result = repository.deleteBookmark(account, 7)

        assertTrue(result.isSuccess)
        val row = dao.getBookmarkById(7, accId)
        assertNotNull(row)
        assertEquals(BookmarksSyncStatus.PENDING_DELETE, row!!.syncStatus)
        val visible = repository.observeBookmarks(account).first()
        assertTrue(visible.none { it.id == 7 }, "soft-deleted bookmark must vanish from the list")
    }

    @Test
    fun deleteBookmark_offlineCreatedTempId_dropsLocallyWithoutApi() = runTest {
        dao.stored.add(
            bookmarkEntity(id = -900, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )

        val result = repository.deleteBookmark(account, -900)

        assertTrue(result.isSuccess)
        assertNull(dao.getBookmarkById(-900, accId))
        assertTrue("removeBookmarkFromFolder" !in fakeApi.calledMethods)
    }

    // ==================== anti-pisado ====================

    @Test
    fun getBookmarks_cachingSkipsRowsWithUnsyncedLocalChanges() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 5, accountId = accId, title = "LocalEdit", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 5, title = "ServerVersion"), bookmarkDTO(id = 6, title = "New"))
        )

        repository.getBookmarks(account)

        assertEquals("LocalEdit", dao.getBookmarkById(5, accId)!!.title) // pending row not clobbered
        assertNotNull(dao.getBookmarkById(6, accId)) // clean server row cached
    }

    // ==================== folders (F3.2) ====================

    @Test
    fun createFolder_online_reconcilesTempIdToServerId() = runTest {
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 20, title = "Work"))

        val result = repository.createFolder(account, title = "Work")

        assertTrue(result.isSuccess)
        assertEquals(20, result.getOrThrow().id)
        val all = folderDao.getFolders(accId)
        assertEquals(1, all.size)
        assertEquals(20, all[0].id)
        assertEquals(BookmarksSyncStatus.SYNCED, all[0].syncStatus)
    }

    @Test
    fun createFolder_offline_keepsOptimisticPendingCreateNeverMinusOne() = runTest {
        fakeApi.shouldFail = true

        val result = repository.createFolder(account, title = "Work")

        assertTrue(result.isSuccess)
        val row = folderDao.getFolders(accId).single()
        assertTrue(row.id < 0 && row.id != -1)
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, row.syncStatus)
    }

    @Test
    fun deleteFolder_offline_keepsPendingDeleteAndHidesFromVisible() = runTest {
        folderDao.stored.add(folderEntity(id = 8, accountId = accId, title = "Trash me"))
        fakeApi.shouldFail = true

        val result = repository.deleteFolder(account, 8)

        assertTrue(result.isSuccess)
        assertEquals(BookmarksSyncStatus.PENDING_DELETE, folderDao.getFolderById(8, accId)!!.syncStatus)
        val visible = repository.observeFolders(account).first()
        assertTrue(visible.none { it.id == 8 })
    }

    @Test
    fun updateFolder_cachedRow_offline_marksPendingUpdate() = runTest {
        folderDao.stored.add(folderEntity(id = 8, accountId = accId, title = "Old"))
        fakeApi.shouldFail = true

        val result = repository.updateFolder(account, 8, UpdateFolderRequest(title = "New"))

        assertTrue(result.isSuccess)
        val row = folderDao.getFolderById(8, accId)!!
        assertEquals("New", row.title)
        assertEquals(BookmarksSyncStatus.PENDING_UPDATE, row.syncStatus)
    }
}

// ==================== Shared offline-first test fakes ====================

fun bookmarkEntity(
    id: Int,
    accountId: String,
    url: String = "https://example.com/$id",
    title: String = "Bookmark $id",
    description: String = "",
    folders: String = "",
    tags: String = "",
    lastmodified: Long = 1000L,
    syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED
) = BookmarkEntity(
    id = id,
    url = url,
    title = title,
    description = description,
    added = 1000L,
    lastmodified = lastmodified,
    tags = tags,
    folders = folders,
    accountId = accountId,
    syncStatus = syncStatus
)

fun bookmarkDTO(
    id: Int,
    url: String = "https://example.com/$id",
    title: String = "Bookmark $id",
    folders: List<Int> = listOf(-1),
    tags: List<String> = emptyList()
) = BookmarkDTO(
    id = id,
    url = url,
    title = title,
    description = "",
    added = 1000L,
    lastmodified = 2000L,
    clickcount = 0,
    available = true,
    tags = tags,
    folders = folders
)

fun folderEntity(
    id: Int,
    accountId: String,
    title: String = "Folder $id",
    parentFolder: Int = -1,
    syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED
) = BookmarkFolderEntity(
    id = id,
    title = title,
    parentFolder = parentFolder,
    accountId = accountId,
    syncStatus = syncStatus
)

fun folderDTO(
    id: Int,
    title: String = "Folder $id",
    parentFolder: Int = -1
) = FolderDTO(
    id = id,
    title = title,
    parentFolder = parentFolder,
    userId = "alice"
)

/** Stateful in-memory [BookmarkDao] for offline-first tests (mirrors the Notes FakeNoteDao). */
class FakeBookmarkDao : BookmarkDao {
    val stored = mutableListOf<BookmarkEntity>()

    override fun observeAllBookmarks(accountId: String): Flow<List<BookmarkEntity>> =
        flowOf(stored.filter { it.accountId == accountId })

    override fun observeVisibleBookmarks(accountId: String): Flow<List<BookmarkEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.PENDING_DELETE })

    override suspend fun getAllBookmarks(accountId: String): List<BookmarkEntity> =
        stored.filter { it.accountId == accountId }

    override suspend fun getBookmarkById(bookmarkId: Int, accountId: String): BookmarkEntity? =
        stored.firstOrNull { it.id == bookmarkId && it.accountId == accountId }

    override suspend fun getMaxLastModified(accountId: String): Long? =
        stored.filter { it.accountId == accountId }.mapNotNull { it.lastmodified }.maxOrNull()

    override suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>) {
        bookmarks.forEach { upsertBookmark(it) }
    }

    override suspend fun upsertBookmark(bookmark: BookmarkEntity) {
        stored.removeAll { it.id == bookmark.id && it.accountId == bookmark.accountId }
        stored.add(bookmark)
    }

    override suspend fun deleteBookmark(bookmarkId: Int, accountId: String) {
        stored.removeAll { it.id == bookmarkId && it.accountId == accountId }
    }

    override suspend fun deleteAllForAccount(accountId: String) {
        stored.removeAll { it.accountId == accountId }
    }

    override suspend fun deleteAll() {
        stored.clear()
    }

    override suspend fun getPendingBookmarks(accountId: String): List<BookmarkEntity> =
        stored.filter {
            it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED
        }

    override fun observePendingSyncCount(accountId: String): Flow<Int> =
        flowOf(stored.count { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED })

    override suspend fun markBookmarkAsSynced(bookmarkId: Int, accountId: String) {
        val i = stored.indexOfFirst { it.id == bookmarkId && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(syncStatus = BookmarksSyncStatus.SYNCED)
    }
}

/** Stateful in-memory [BookmarkFolderDao] for offline-first folder tests (F3.2). */
class FakeBookmarkFolderDao : BookmarkFolderDao {
    val stored = mutableListOf<BookmarkFolderEntity>()

    override fun observeFolders(accountId: String): Flow<List<BookmarkFolderEntity>> =
        flowOf(stored.filter { it.accountId == accountId })

    override fun observeVisibleFolders(accountId: String): Flow<List<BookmarkFolderEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.PENDING_DELETE })

    override suspend fun getFolders(accountId: String): List<BookmarkFolderEntity> =
        stored.filter { it.accountId == accountId }

    override suspend fun getFolderById(folderId: Int, accountId: String): BookmarkFolderEntity? =
        stored.firstOrNull { it.id == folderId && it.accountId == accountId }

    override suspend fun upsertFolders(folders: List<BookmarkFolderEntity>) {
        folders.forEach { upsertFolder(it) }
    }

    override suspend fun upsertFolder(folder: BookmarkFolderEntity) {
        stored.removeAll { it.id == folder.id && it.accountId == folder.accountId }
        stored.add(folder)
    }

    override suspend fun deleteFolder(folderId: Int, accountId: String) {
        stored.removeAll { it.id == folderId && it.accountId == accountId }
    }

    override suspend fun deleteAllForAccount(accountId: String) {
        stored.removeAll { it.accountId == accountId }
    }

    override suspend fun deleteAll() {
        stored.clear()
    }

    override suspend fun getPendingFolders(accountId: String): List<BookmarkFolderEntity> =
        stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED }

    override fun observePendingSyncCount(accountId: String): Flow<Int> =
        flowOf(stored.count { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED })

    override suspend fun markFolderAsSynced(folderId: Int, accountId: String) {
        val i = stored.indexOfFirst { it.id == folderId && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(syncStatus = BookmarksSyncStatus.SYNCED)
    }
}

class StubBookmarkTagDao : BookmarkTagDao {
    override fun observeTags(accountId: String): Flow<List<BookmarkTagEntity>> = flowOf(emptyList())
    override suspend fun getTags(accountId: String): List<BookmarkTagEntity> = emptyList()
    override suspend fun upsertTags(tags: List<BookmarkTagEntity>) = Unit
    override suspend fun deleteAllForAccount(accountId: String) = Unit
    override suspend fun deleteAll() = Unit
}
