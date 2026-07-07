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
 * [BookmarksSyncManager] drain behaviour (F3.1): CREATE dedups by url (adopt, don't duplicate),
 * UPDATE is a blind last-write-wins push, DELETE detaches from every parent folder, and the pull
 * never overwrites rows with unsynced local changes (anti-clobber, plan §5).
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
            bookmarkTagDao = tagDao
        )
    }

    @Test
    fun push_create_adoptsServerTwinByUrl_withoutPosting() = runTest {
        dao.stored.add(
            bookmarkEntity(id = -100, accountId = accId, url = "https://x.com", syncStatus = BookmarksSyncStatus.PENDING_CREATE)
        )
        // The server already has a bookmark with the same url (a create that landed before a crash).
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 50, url = "https://x.com"))
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertNull(dao.getBookmarkById(-100, accId)) // temp row reconciled away
        val adopted = dao.getBookmarkById(50, accId)
        assertNotNull(adopted)
        assertEquals(BookmarksSyncStatus.SYNCED, adopted!!.syncStatus)
        assertTrue("createBookmark" !in fakeApi.calledMethods) // adopted, never re-POSTed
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

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertTrue("updateBookmark" in fakeApi.calledMethods)
        assertEquals(BookmarksSyncStatus.SYNCED, dao.getBookmarkById(5, accId)!!.syncStatus)
    }

    @Test
    fun push_delete_detachesFromEveryFolderThenRemovesLocal() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 7, accountId = accId, folders = "1|2", syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        )

        val result = manager.pushPending(account)

        assertTrue(result.isSuccess)
        assertEquals(2, fakeApi.calledMethods.count { it == "removeBookmarkFromFolder" })
        assertNull(dao.getBookmarkById(7, accId))
    }

    @Test
    fun pull_skipsRowsWithUnsyncedLocalChanges() = runTest {
        dao.stored.add(
            bookmarkEntity(id = 5, accountId = accId, title = "Local", syncStatus = BookmarksSyncStatus.PENDING_UPDATE)
        )
        dao.stored.add(
            bookmarkEntity(id = 6, accountId = accId, title = "OldSynced", syncStatus = BookmarksSyncStatus.SYNCED)
        )
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(bookmarkDTO(id = 5, title = "Server"), bookmarkDTO(id = 6, title = "NewServer"))
        )

        val result = manager.pullUpdates(account)

        assertTrue(result.isSuccess)
        assertEquals("Local", dao.getBookmarkById(5, accId)!!.title) // pending edit protected
        assertEquals("NewServer", dao.getBookmarkById(6, accId)!!.title) // clean row refreshed
    }

    @Test
    fun observePendingSyncCount_countsAllPendingStates() = runTest {
        dao.stored.add(bookmarkEntity(id = 1, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_CREATE))
        dao.stored.add(bookmarkEntity(id = 2, accountId = accId, syncStatus = BookmarksSyncStatus.SYNCED))
        dao.stored.add(bookmarkEntity(id = 3, accountId = accId, syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        assertEquals(2, manager.observePendingSyncCount(account).first())
    }

    // ==================== folders (F3.2) ====================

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
        // The bookmark's logical FK was rewritten to the real folder id, so it was NOT deferred —
        // it got created and reconciled (proves folders→bookmarks ordering + FK rewrite).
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

    // ==================== tags (F3.3) ====================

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
        assertEquals("work", fakeApi.lastDeletedTag) // deletes the original server name, not "job"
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

    @Test
    fun pull_doesNotRevertBookmarkCsvWhileTagRenameIsPending() = runTest {
        // Offline rename work→job applied: bookmark 5 CSV rewritten to "job" but still SYNCED; the
        // catalog row is pending. The server still reports the old tag "work".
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

        val result = manager.pullUpdates(account)

        assertTrue(result.isSuccess)
        assertEquals("job", dao.getBookmarkById(5, accId)!!.tags) // pull skipped the shadowed row
    }
}
