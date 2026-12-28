package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeTags
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.serverNames
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import com.russhwolf.settings.MapSettings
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
 * Offline-first behaviour of the Bookmarks repo:
 * optimistic create/update/delete via [BookmarksSyncStatus], temp negative ids that never collide
 * with -1 (root), soft-delete by detaching from every parent folder, and anti-clobber on cache.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksOfflineFirstTest {

    private lateinit var fakeApi: FakeBookmarksApi
    private lateinit var dao: FakeBookmarkDao
    private lateinit var folderDao: FakeBookmarkFolderDao
    private lateinit var tagDao: FakeBookmarkTagDao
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
        tagDao = FakeBookmarkTagDao()
        repository = BookmarksRepositoryImpl(
            bookmarksApi = fakeApi,
            bookmarkDao = dao,
            bookmarkFolderDao = folderDao,
            bookmarkTagDao = tagDao,
            settings = MapSettings(),
            signOutGuard = SignOutGuard()
        )
    }

    // ==================== visits ====================

    @Test
    fun `a visit is counted here too once the server has recorded it`() = runTest {
        dao.upsertBookmark(bookmarkEntity(id = 1, accountId = accId, url = "https://x.com").copy(clickcount = 5))

        repository.clickBookmark(account, "https://x.com")
        assertEquals(6, dao.getBookmarkById(1, accId)?.clickcount)

        fakeApi.shouldFail = true
        repository.clickBookmark(account, "https://x.com")
        assertEquals(6, dao.getBookmarkById(1, accId)?.clickcount)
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
    fun `a 401 on create leaves the bookmark queued - it is the session`() = runTest {
        // With the session revoked, the server is not rejecting the bookmark: it waits in the queue. The pair
        // is the 400 below.
        fakeApi.failWith = HttpException(401, "Unauthorized")

        val result = repository.createBookmark(account, url = "https://x.com", title = "X")

        assertTrue(result.isSuccess)
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, dao.getAllBookmarks(accId).single().syncStatus)
    }

    @Test
    fun `a server rejection on create does not leave the bookmark pending forever`() = runTest {
        // Inside a folder that someone else shares READ-ONLY, the server answers 400 "Could not add bookmark"
        // and will never accept it: left PENDING_CREATE, it would be retried forever and stay in the list as if
        // it existed.
        fakeApi.failWith = HttpException(400, "Could not add bookmark")

        val result = repository.createBookmark(account, url = "https://x.com", title = "X")

        assertTrue(result.isFailure, "the user has to be told it was not created")
        assertTrue(dao.getAllBookmarks(accId).isEmpty(), "and the optimistic one is removed: it will never exist")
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
    fun `a title changed offline is uploaded with the next online edit`() = runTest {
        // The title is changed offline and, with the network back but the queue not drained yet, the
        // description is edited. If the PUT carried only the description and the row were counted as uploaded,
        // the next refresh would overwrite the title with the server's.
        dao.stored.add(
            bookmarkEntity(
                id = 5, accountId = accId, title = "Title offline",
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingFields = "title"
            )
        )

        repository.updateBookmark(account, 5, UpdateBookmarkRequest(description = "online"))

        val put = fakeApi.updateRequests.single()
        assertEquals("Title offline", put.title, "what was pending from before has to upload")
        assertEquals("online", put.description)
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(5, accId)!!.syncStatus)
    }

    @Test
    fun `with nothing pending - the online edit sends only what was edited`() = runTest {
        // The pair: sending the whole row would overwrite what someone else changed on the web.
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId, title = "Same", description = "from the web"))

        repository.updateBookmark(account, 5, UpdateBookmarkRequest(title = "Nuevo"))

        val put = fakeApi.updateRequests.single()
        assertEquals("Nuevo", put.title)
        assertNull(put.description, "the description was not touched: it is not sent")
        assertNull(put.url)
        assertNull(put.tags)
        assertNull(put.folders)
    }

    @Test
    fun `a tag with a vertical bar is still one tag after editing it offline`() = runTest {
        // The column joins the tags with `|`, which is also valid inside a tag.
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId))
        fakeApi.shouldFail = true
        repository.updateBookmark(account, 5, UpdateBookmarkRequest(tags = listOf("a|b", "c")))

        val row = dao.getBookmarkById(5, accId)!!

        assertEquals(listOf("a|b", "c"), row.toDomain().tags, "on the screen")
        assertEquals(listOf("a|b", "c"), row.pendingUpdateRequest().tags, "and in what the queue uploads")
    }

    @Test
    fun `a tag with a backslash is read as it was written`() = runTest {
        // `\\p` is how a vertical bar is stored.
        val tags = listOf("C:\\pics", "a|b", "\\\\server\\|x", "\\")
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId, tags = encodeTags(tags)))

        assertEquals(tags, dao.getBookmarkById(5, accId)!!.toDomain().tags)
    }

    @Test
    fun `a tag with a vertical bar can be renamed and deleted`() = runTest {
        fakeApi.shouldFail = true
        tagDao.stored.add(tagEntity(name = "a|b", accountId = accId))
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, tags = encodeTags(listOf("a|b", "c"))))

        repository.renameTag(account, oldTag = "a|b", newTag = "x|y")
        assertEquals(listOf("x|y", "c"), dao.getBookmarkById(1, accId)!!.toDomain().tags)

        repository.deleteTag(account, "x|y")
        assertEquals(listOf("c"), dao.getBookmarkById(1, accId)!!.toDomain().tags)
    }

    @Test
    fun `loading the bookmarks does not overwrite what is pending`() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 5, accountId = accId, title = "Local", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )
        dao.stored.add(bookmarkEntity(id = 6, accountId = accId, title = "Old"))
        // A tag renamed offline rewrites the bookmarks that carry it without marking them as pending.
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )
        dao.stored.add(bookmarkEntity(id = 7, accountId = accId, tags = "job"))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(
                bookmarkDTO(id = 5, title = "Server"),
                bookmarkDTO(id = 6, title = "Server"),
                bookmarkDTO(id = 7, tags = listOf("work"))
            )
        )

        repository.getBookmarks(account).getOrThrow()

        assertEquals("Local", dao.getBookmarkById(5, accId)!!.title)
        assertEquals("Server", dao.getBookmarkById(6, accId)!!.title, "with nothing pending, the server rules")
        assertEquals("job", dao.getBookmarkById(7, accId)!!.tags)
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
        fakeApi.bookmarkResponse = BookmarkResponseDTO("success", item = bookmarkDTO(7, folders = listOf(1, 2, 3)))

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
    fun `deleting a bookmark from a read-only folder owned by someone else is NOT counted as done`() = runTest {
        // The bookmark is in a folder that another user shares read-only: the server answers 400 "Not found"
        // when removing it. Read as "offline", it would stay PENDING_DELETE forever and the app would say "1
        // bookmark deleted".
        dao.stored.add(bookmarkEntity(id = 790, accountId = accId, folders = "167"))
        fakeApi.failWith = HttpException(400, "Not found")

        val result = repository.deleteBookmark(account, 790)

        assertTrue(result.isFailure, "a server rejection is not a delete")
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(790, accId)?.syncStatus)
        val visible = repository.observeBookmarks(account).first()
        assertTrue(visible.any { it.id == 790 }, "the bookmark has to come back to the list")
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

    // ==================== anti-clobber ====================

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

    // ==================== folders ====================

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

    @Test
    fun `a folder renamed offline keeps its name when it is moved online`() = runTest {
        folderDao.stored.add(
            folderEntity(
                id = 8, accountId = accId, title = "Title offline",
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE
            )
        )

        fakeApi.liveFolders = listOf(folderDTO(id = 8), folderDTO(id = 3))
        repository.updateFolder(account, 8, UpdateFolderRequest(parentFolder = 3))

        val put = fakeApi.updateFolderRequests.single()
        assertEquals("Title offline", put.title, "the row is counted as uploaded, so the title has to go along")
        assertEquals(3, put.parentFolder)
    }

    @Test
    fun `with nothing pending - moving a folder sends only its parent`() = runTest {
        folderDao.stored.add(folderEntity(id = 8, accountId = accId, title = "Same"))

        fakeApi.liveFolders = listOf(folderDTO(id = 8), folderDTO(id = 3))
        repository.updateFolder(account, 8, UpdateFolderRequest(parentFolder = 3))

        assertNull(fakeApi.updateFolderRequests.single().title)
    }

    // ==================== tags ====================

    @Test
    fun renameTag_offline_swapsCatalogRowAndRewritesBookmarkCsvs() = runTest {
        fakeApi.shouldFail = true
        tagDao.stored.add(tagEntity(name = "work", accountId = accId))
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, tags = "work|personal"))

        val result = repository.renameTag(account, oldTag = "work", newTag = "job")

        assertTrue(result.isSuccess)
        // Catalog row (representation #1) swapped: PENDING_UPDATE, remembers the original server name.
        assertNull(tagDao.getTagByName("work", accId))
        val renamed = tagDao.getTagByName("job", accId)!!
        assertEquals(BookmarksSyncStatus.PENDING_UPDATE, renamed.syncStatus)
        assertEquals("work", renamed.pendingOldName)
        // Bookmark CSV (representation #2) rewritten in place.
        assertEquals("job|personal", dao.getBookmarkById(1, accId)!!.tags)
    }

    @Test
    fun renameTag_online_pushesAndMarksSynced() = runTest {
        tagDao.stored.add(tagEntity(name = "work", accountId = accId))

        val result = repository.renameTag(account, oldTag = "work", newTag = "job")

        assertTrue(result.isSuccess)
        assertTrue("renameTag" in fakeApi.calledMethods)
        val row = tagDao.getTagByName("job", accId)!!
        assertEquals(BookmarksSyncStatus.SYNCED, row.syncStatus)
        assertNull(row.pendingOldName)
    }

    @Test
    fun renameTag_serverSaysSuccessButDidNotApply_revertsAndFails() = runTest {
        // When the bookmarks that carry the tag belong to ANOTHER user and are only seen through a shared
        // folder, `PUT /tag/{old}` finds nothing to rename, does nothing… and answers 200 {"status":"success"}.
        // Trusting it would leave the new name on screen until the next refresh silently brought the old one
        // back.
        tagDao.stored.add(tagEntity(name = "work", accountId = accId))
        fakeApi.tagsResponse = listOf("work")
        fakeApi.renameTagSilentlyIgnored = true

        val result = repository.renameTag(account, oldTag = "work", newTag = "job")

        assertTrue(result.isFailure, "a rename that was not applied cannot be reported as success")
        // And the local state goes back to the old name.
        assertNull(tagDao.getTagByName("job", accId))
        assertNotNull(tagDao.getTagByName("work", accId))
    }

    @Test
    fun renameTag_chainedOffline_keepsOriginalServerName() = runTest {
        fakeApi.shouldFail = true
        tagDao.stored.add(tagEntity(name = "a", accountId = accId))

        repository.renameTag(account, "a", "b")
        repository.renameTag(account, "b", "c")

        // The server knows it as "a", and also as "b" if what was lost was only the answer.
        assertEquals(listOf("a", "b"), tagDao.getTagByName("c", accId)!!.serverNames)
    }

    @Test
    fun deleteTag_offline_softDeletesAndStripsFromBookmarkCsvs() = runTest {
        fakeApi.shouldFail = true
        tagDao.stored.add(tagEntity(name = "work", accountId = accId))
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, tags = "work|personal"))

        val result = repository.deleteTag(account, "work")

        assertTrue(result.isSuccess)
        assertEquals(BookmarksSyncStatus.PENDING_DELETE, tagDao.getTagByName("work", accId)!!.syncStatus)
        assertTrue(tagDao.observeTags(accId).first().none { it.name == "work" }) // hidden from sidebar
        assertEquals("personal", dao.getBookmarkById(1, accId)!!.tags) // stripped from CSV
    }

    @Test
    fun deleteTag_online_hardDeletesAndCallsApi() = runTest {
        tagDao.stored.add(tagEntity(name = "work", accountId = accId))

        val result = repository.deleteTag(account, "work")

        assertTrue(result.isSuccess)
        assertTrue("deleteTag" in fakeApi.calledMethods)
        assertNull(tagDao.getTagByName("work", accId))
    }

    @Test
    fun getTags_offline_servesRoomCacheExcludingPendingDeletes() = runTest {
        fakeApi.shouldFail = true
        tagDao.stored.add(tagEntity(name = "keep", accountId = accId))
        tagDao.stored.add(
            tagEntity(name = "gone", accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        )

        val result = repository.getTags(account)

        assertTrue(result.isSuccess)
        assertEquals(listOf("keep"), result.getOrNull())
    }

    @Test
    fun getTags_online_antiClobberDoesNotResurrectPendingRename() = runTest {
        // Local pending rename work→job; the server still reports the old name "work".
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )
        fakeApi.tagsResponse = listOf("work", "other")

        val result = repository.getTags(account)

        assertTrue(result.isSuccess)
        assertNull(tagDao.getTagByName("work", accId)) // not resurrected as a SYNCED row
        assertNotNull(tagDao.getTagByName("job", accId))
        assertNotNull(tagDao.getTagByName("other", accId))
        assertTrue(result.getOrNull()!!.contains("job"))
        assertTrue(!result.getOrNull()!!.contains("work"))
    }

    @Test
    fun getBookmarks_afterOfflineRename_doesNotRevertRewrittenCsv() = runTest {
        // Offline rename work→job already applied: catalog row pending, bookmark 5 CSV rewritten,
        // but the bookmark row stays SYNCED. The server still reports the OLD tag "work".
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId, tags = "job", syncStatus = BookmarksSyncStatus.SYNCED))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 5, tags = listOf("work")))
        )

        repository.getBookmarks(account)

        // The pull must NOT revert the optimistic CSV: bookmark 5 still reads "job".
        assertEquals("job", dao.getBookmarkById(5, accId)!!.tags)
    }

    @Test
    fun getBookmarks_afterOfflineDelete_doesNotReAddStrippedTag() = runTest {
        tagDao.stored.add(tagEntity(name = "work", accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId, tags = "", syncStatus = BookmarksSyncStatus.SYNCED))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 5, tags = listOf("work")))
        )

        repository.getBookmarks(account)

        // The pull must NOT re-add the offline-deleted tag: bookmark 5 CSV stays empty.
        assertEquals("", dao.getBookmarkById(5, accId)!!.tags)
    }

    @Test
    fun renameTag_intoNameWithPendingOp_isRefusedToAvoidLosingIt() = runTest {
        fakeApi.shouldFail = true
        // "old" was deleted offline (PENDING_DELETE); now rename "work" into that freed name.
        tagDao.stored.add(tagEntity(name = "old", accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        tagDao.stored.add(tagEntity(name = "work", accountId = accId))

        val result = repository.renameTag(account, oldTag = "work", newTag = "old")

        assertTrue(result.isFailure)
        // The queued delete survives and "work" is untouched (no silent data loss).
        assertEquals(BookmarksSyncStatus.PENDING_DELETE, tagDao.getTagByName("old", accId)!!.syncStatus)
        assertNotNull(tagDao.getTagByName("work", accId))
    }

    // ==================== prune (sync reconciliation) ====================

    @Test
    fun pruneBookmarksNotIn_dropsServerRemovedSyncedRows_keepsPendingAndPresent() = runTest {
        // Local cache: 5,6 still on server; 7 removed on the server (web/other device);
        // -500 created offline (PENDING_CREATE); 8 edited offline (PENDING_UPDATE, still on server).
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId))
        dao.stored.add(bookmarkEntity(id = 6, accountId = accId))
        dao.stored.add(bookmarkEntity(id = 7, accountId = accId, title = "gone-on-server"))
        dao.stored.add(bookmarkEntity(id = -500, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        dao.stored.add(bookmarkEntity(id = 8, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_UPDATE))

        // A complete full fetch returned 5, 6, 8.
        val result = repository.pruneBookmarksNotIn(account, serverIds = listOf(5, 6, 8))

        assertTrue(result.isSuccess)
        // Only 7 (SYNCED, absent from the server) is pruned. Pending rows are never touched.
        assertEquals(setOf(5, 6, -500, 8), dao.getAllBookmarks(accId).map { it.id }.toSet())
    }

    @Test
    fun pruneBookmarksNotIn_deletesNothingWhenServerSetMatches() = runTest {
        dao.stored.add(bookmarkEntity(id = 5, accountId = accId))
        dao.stored.add(bookmarkEntity(id = 6, accountId = accId))

        repository.pruneBookmarksNotIn(account, serverIds = listOf(5, 6))

        assertEquals(setOf(5, 6), dao.getAllBookmarks(accId).map { it.id }.toSet())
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
    syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED,
    pendingFields: String? = null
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
    syncStatus = syncStatus,
    pendingFields = pendingFields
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

/** Stateful in-memory [BookmarkDao] for offline-first tests. */
class FakeBookmarkDao : BookmarkDao {
    val stored = mutableListOf<BookmarkEntity>()

    override fun observeVisibleBookmarks(accountId: String): Flow<List<BookmarkEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.PENDING_DELETE })

    override suspend fun getAllBookmarks(accountId: String): List<BookmarkEntity> =
        stored.filter { it.accountId == accountId }

    override suspend fun getBookmarkById(bookmarkId: Int, accountId: String): BookmarkEntity? =
        stored.firstOrNull { it.id == bookmarkId && it.accountId == accountId }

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

    override suspend fun countClick(url: String, accountId: String) {
        stored.filter { it.url == url && it.accountId == accountId }
            .forEach { upsertBookmark(it.copy(clickcount = it.clickcount + 1)) }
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

    override fun observePendingBookmarkIds(accountId: String): Flow<List<Int>> =
        flowOf(stored.filter {
            it.accountId == accountId &&
                (it.syncStatus == BookmarksSyncStatus.PENDING_CREATE || it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE)
        }.map { it.id })

    override suspend fun markBookmarkSent(bookmarkId: Int, accountId: String, sentAt: Long?) {
        val i = stored.indexOfFirst { it.id == bookmarkId && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(sentAt = sentAt)
    }

    override suspend fun markBookmarkAsSynced(bookmarkId: Int, accountId: String) {
        val i = stored.indexOfFirst { it.id == bookmarkId && it.accountId == accountId }
        if (i < 0) return
        stored[i] = stored[i].copy(syncStatus = BookmarksSyncStatus.SYNCED, pendingFields = null, serverUrl = null)
    }

    override suspend fun getSyncedBookmarkIds(accountId: String): List<Int> =
        stored.filter { it.accountId == accountId && it.syncStatus == BookmarksSyncStatus.SYNCED }
            .map { it.id }

    override suspend fun deleteBookmarksByIds(accountId: String, ids: List<Int>) {
        stored.removeAll { it.accountId == accountId && it.id in ids }
    }
}

/** Stateful in-memory [BookmarkFolderDao] for offline-first folder tests. */
class FakeBookmarkFolderDao : BookmarkFolderDao {

    val stored = mutableListOf<BookmarkFolderEntity>()

    /** Pruning of folders that are no longer on the server. */
    override suspend fun getSyncedFolderIds(accountId: String): List<Int> =
        stored.filter { it.accountId == accountId && it.syncStatus == BookmarksSyncStatus.SYNCED }
            .map { it.id }

    override suspend fun deleteFoldersByIds(accountId: String, ids: List<Int>) {
        stored.removeAll { it.accountId == accountId && it.id in ids }
    }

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

    override suspend fun deleteAll() {
        stored.clear()
    }

    override suspend fun getPendingFolders(accountId: String): List<BookmarkFolderEntity> =
        stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED }

    override fun observePendingSyncCount(accountId: String): Flow<Int> =
        flowOf(stored.count { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED })

    override suspend fun markFolderSent(folderId: Int, accountId: String, sentAfter: Int?) {
        val i = stored.indexOfFirst { it.id == folderId && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(sentAfter = sentAfter)
    }

    override suspend fun markFolderAsSynced(folderId: Int, accountId: String) {
        val i = stored.indexOfFirst { it.id == folderId && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(syncStatus = BookmarksSyncStatus.SYNCED, pendingFields = null)
    }
}

fun tagEntity(
    name: String,
    accountId: String,
    syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED,
    pendingOldName: String? = null
) = BookmarkTagEntity(
    name = name,
    accountId = accountId,
    syncStatus = syncStatus,
    pendingOldName = pendingOldName
)

/** Stateful in-memory [BookmarkTagDao] for offline-first tag tests. */
class FakeBookmarkTagDao : BookmarkTagDao {
    val stored = mutableListOf<BookmarkTagEntity>()

    override fun observeTags(accountId: String): Flow<List<BookmarkTagEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.PENDING_DELETE })

    override suspend fun getTags(accountId: String): List<BookmarkTagEntity> =
        stored.filter { it.accountId == accountId }

    override suspend fun getTagByName(name: String, accountId: String): BookmarkTagEntity? =
        stored.firstOrNull { it.name == name && it.accountId == accountId }

    override suspend fun upsertTags(tags: List<BookmarkTagEntity>) {
        tags.forEach { upsertTag(it) }
    }

    override suspend fun upsertTag(tag: BookmarkTagEntity) {
        stored.removeAll { it.name == tag.name && it.accountId == tag.accountId }
        stored.add(tag)
    }

    override suspend fun deleteTag(name: String, accountId: String) {
        stored.removeAll { it.name == name && it.accountId == accountId }
    }

    override suspend fun deleteAll() {
        stored.clear()
    }

    override suspend fun getPendingTags(accountId: String): List<BookmarkTagEntity> =
        stored.filter { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED }

    override fun observePendingSyncCount(accountId: String): Flow<Int> =
        flowOf(stored.count { it.accountId == accountId && it.syncStatus != BookmarksSyncStatus.SYNCED })

    override suspend fun markTagPendingDelete(name: String, accountId: String) {
        val i = stored.indexOfFirst { it.name == name && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE)
    }

    override suspend fun markTagAsSynced(name: String, accountId: String) {
        val i = stored.indexOfFirst { it.name == name && it.accountId == accountId }
        if (i >= 0) stored[i] = stored[i].copy(syncStatus = BookmarksSyncStatus.SYNCED, pendingOldName = null)
    }
}
