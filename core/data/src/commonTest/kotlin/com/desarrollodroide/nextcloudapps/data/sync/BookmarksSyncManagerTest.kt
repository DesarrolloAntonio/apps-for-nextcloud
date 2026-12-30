package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.FakeBookmarksApi
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.bookmarkDTO
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.bookmarkEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.folderDTO
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.folderEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.tagEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.BookmarkResponseDTO
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.FolderResponseDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [BookmarksSyncManager] drain behaviour: CREATE always POSTs (the server upserts by url),
 * UPDATE is a blind last-write-wins push, DELETE detaches from every parent folder, and the pull
 * never overwrites rows with unsynced local changes (anti-clobber).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksSyncManagerTest {

    private lateinit var fakeApi: FakeBookmarksApi
    private lateinit var dao: FakeBookmarkDao
    private lateinit var folderDao: FakeBookmarkFolderDao
    private lateinit var tagDao: FakeBookmarkTagDao
    private lateinit var manager: BookmarksSyncManager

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
        manager = BookmarksSyncManager(
            bookmarksApi = fakeApi,
            bookmarkDao = dao,
            bookmarkFolderDao = folderDao,
            bookmarkTagDao = tagDao,
            signOutGuard = SignOutGuard()
        )
    }

    @Test
    fun `a bookmark created offline is uploaded even if the web already has that URL`() = runTest {
        // A bookmark created offline whose URL someone else adds from the web in the meantime. The server does
        // not duplicate by URL —a POST on a URL it already has updates it—, so it always POSTs: adopting the
        // server's one instead would lose the title, description and folder written here.
        fakeApi.liveFolders = listOf(folderDTO(id = 149))
        dao.stored.add(
            bookmarkEntity(
                id = -100, accountId = accId, url = "https://x.com", title = "Mine",
                description = "mia", folders = "149", syncStatus = BookmarksSyncStatus.PENDING_CREATE
            )
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 50, url = "https://x.com", title = "Web")),
            item = bookmarkDTO(id = 50, url = "https://x.com", title = "Mine")
        )

        manager.pushPending(account)

        assertEquals(1, fakeApi.createRequests.size, "what was created here has to be POSTed, not adopted")
        val post = fakeApi.createRequests.single()
        assertEquals("Mine", post.title, "what was created here has to reach the server")
        assertEquals("mia", post.description)
        assertEquals(listOf(149), post.folders)
        assertNull(dao.getBookmarkById(-100, accId))
        assertEquals("Mine", dao.getBookmarkById(50, accId)!!.title)
    }

    @Test
    fun `a repeated POST whose response was lost leaves a single row`() = runTest {
        // The pair: no duplicate either. The server returns the same id (updates by URL) and the temporary row
        // is reconciled onto the one the pull brought: there is ONE left.
        dao.stored.add(
            bookmarkEntity(id = -100, accountId = accId, url = "https://x.com", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        dao.stored.add(bookmarkEntity(id = 50, accountId = accId, url = "https://x.com"))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            item = bookmarkDTO(id = 50, url = "https://x.com")
        )

        manager.pushPending(account)

        assertEquals(1, dao.stored.count { it.accountId == accId && it.url == "https://x.com" })
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(50, accId)!!.syncStatus)
    }

    @Test
    fun push_create_postsWhenNoServerTwin() = runTest {
        dao.stored.add(
            bookmarkEntity(id = -100, accountId = accId, url = "https://x.com", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = emptyList(),
            item = bookmarkDTO(id = 60, url = "https://x.com")
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("createBookmark" in fakeApi.calledMethods)
        assertNull(dao.getBookmarkById(-100, accId))
        assertNotNull(dao.getBookmarkById(60, accId))
    }

    @Test
    fun push_update_blindPush_marksSynced() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 5, accountId = accId, title = "Edited", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO("success", item = bookmarkDTO(5))

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("updateBookmark" in fakeApi.calledMethods)
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(5, accId)!!.syncStatus)
    }

    @Test
    fun `draining an offline edit sends only what the user changed`() = runTest {
        // The TITLE is changed offline and, meanwhile, the DESCRIPTION is written from the web. The Bookmarks
        // PUT is partial: sending the whole row —including the local copy's empty description— would erase what
        // is on the web.
        dao.stored.add(
            bookmarkEntity(
                id = 5,
                accountId = accId,
                title = "QA_One_off",
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
                pendingFields = "title"
            )
        )

        manager.pushPending(account)

        val sent = fakeApi.updateRequests.single()
        assertEquals("QA_One_off", sent.title, "the title edited offline does have to upload")
        assertNull(sent.description, "what was not touched is not sent: the server keeps it")
    }

    @Test
    fun `without knowing which fields were touched - the whole row is sent`() = runTest {
        // The pair: a queued row that does not record its fields has to be uploaded in full.
        dao.stored.add(
            bookmarkEntity(id = 6, accountId = accId, title = "Local", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )

        manager.pushPending(account)

        val sent = fakeApi.updateRequests.single()
        assertEquals("Local", sent.title)
        assertNotNull(sent.description)
    }

    @Test
    fun push_delete_detachesFromEveryFolderThenRemovesLocal() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 7, accountId = accId, folders = "1|2", syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO("success", item = bookmarkDTO(7, folders = listOf(1, 2)))

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertEquals(2, fakeApi.calledMethods.count { it == "removeBookmarkFromFolder" })
        assertNull(dao.getBookmarkById(7, accId))
    }

    @Test
    fun `a delete the server rejects leaves the queue and the bookmark comes back`() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 790, accountId = accId, folders = "167", syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        )
        fakeApi.failWith = com.desarrollodroide.nextcloudapps.model.HttpException(400, "Not found")

        manager.pushPending(account)

        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(790, accId)?.syncStatus)
        assertTrue(manager.notices.value.isNotEmpty(), "the rejection has to reach the user")
    }

    @Test
    fun observePendingSyncCount_countsAllPendingStates() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        dao.stored.add(bookmarkEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.SYNCED))
        dao.stored.add(bookmarkEntity(id = 3, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        assertEquals(2, manager.observePendingSyncCount(account).first())
    }

    // ==================== folders ====================

    @Test
    fun `a folder whose POST is going out from the repository is not created again`() = runTest {
        // The repository inserts the temporary row and does its POST: a drain that runs in that gap must not
        // take it for pending, or the folder would be duplicated on the server.
        folderDao.stored.add(
            folderEntity(id = -100, accountId = accId, title = "QA_F1", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 50, title = "QA_F1"))

        InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, -100) { manager.pushPending(account) }

        assertTrue(
            "createFolder" !in fakeApi.calledMethods,
            "the drain cannot create the one that is already going out"
        )
        assertEquals(BookmarksSyncStatus.PENDING_CREATE, folderDao.getFolderById(-100, accId)?.syncStatus)
    }

    @Test
    fun `with no POST in flight - the pending folder is created as usual`() = runTest {
        // The negative pair: without it, the previous one would pass with a drain that uploaded no folders.
        folderDao.stored.add(
            folderEntity(id = -100, accountId = accId, title = "QA_F1", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 50, title = "QA_F1"))

        manager.pushPending(account)

        assertEquals(1, fakeApi.calledMethods.count { it == "createFolder" })
        assertNull(folderDao.getFolderById(-100, accId))
        assertNotNull(folderDao.getFolderById(50, accId))
    }


    @Test
    fun push_folderCreate_reconcilesAndRewritesBookmarkFolderReference() = runTest {
        // A folder created offline (-100) with a bookmark created offline inside it (folders="-100").
        folderDao.stored.add(
            folderEntity(id = -100, accountId = accId, title = "Work", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        dao.stored.add(
            bookmarkEntity(
                id = -200, accountId = accId, url = "https://x.com", folders = "-100",
                syncStatus = BookmarksSyncStatus.PENDING_CREATE
            )
        )
        fakeApi.folderResponse = FolderResponseDTO(status = "success", item = folderDTO(id = 50, title = "Work"))
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = emptyList(),
            item = bookmarkDTO(id = 60, url = "https://x.com", folders = listOf(50))
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        // Folder reconciled temp -> real.
        assertNull(folderDao.getFolderById(-100, accId))
        assertNotNull(folderDao.getFolderById(50, accId))
        // The bookmark's logical FK is rewritten to the real folder id, so it is NOT deferred: it gets created
        // and reconciled (folders → bookmarks order + FK rewrite).
        assertNull(dao.getBookmarkById(-200, accId))
        assertNotNull(dao.getBookmarkById(60, accId))
    }

    @Test
    fun push_folderDelete_deletesOnServerAndLocally() = runTest {
        folderDao.stored.add(folderEntity(id = 9, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("deleteFolder" in fakeApi.calledMethods)
        assertNull(folderDao.getFolderById(9, accId))
    }

    @Test
    fun observePendingSyncCount_combinesBookmarksAndFolders() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        folderDao.stored.add(folderEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        assertEquals(2, manager.observePendingSyncCount(account).first())
    }

    // ==================== tags ====================

    @Test
    fun push_tagRename_pushesRenameAndMarksSynced() = runTest {
        // Renamed work→job offline: the row's name is the NEW name, pendingOldName the original.
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("renameTag" in fakeApi.calledMethods)
        assertEquals("work", fakeApi.lastRenamedFrom) // pushes the ORIGINAL name, not "job"
        val row = tagDao.getTagByName("job", accId)!!
        assertEquals(BookmarksSyncStatus.SYNCED, row.syncStatus)
        assertNull(row.pendingOldName)
    }

    @Test
    fun push_tagDelete_pushesDeleteThenRemovesLocal() = runTest {
        tagDao.stored.add(tagEntity(name = "work", accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("deleteTag" in fakeApi.calledMethods)
        assertEquals("work", fakeApi.lastDeletedTag)
        assertNull(tagDao.getTagByName("work", accId))
    }

    @Test
    fun push_tagDelete_afterOfflineRename_deletesOriginalServerName() = runTest {
        // Renamed work→job then deleted before the rename drained: the server still knows it as "work".
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_DELETE, pendingOldName = "work"
            )
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        // And the new one, if the rename got there and only its answer was lost.
        assertEquals(listOf("work", "job"), fakeApi.deletedTags)
        assertNull(tagDao.getTagByName("job", accId))
    }

    @Test
    fun observePendingSyncCount_includesTags() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        folderDao.stored.add(folderEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        tagDao.stored.add(
            tagEntity(
                name = "job", accountId = accId,
                syncStatus = BookmarksSyncStatus.PENDING_UPDATE, pendingOldName = "work"
            )
        )

        assertEquals(3, manager.observePendingSyncCount(account).first())
    }
}
