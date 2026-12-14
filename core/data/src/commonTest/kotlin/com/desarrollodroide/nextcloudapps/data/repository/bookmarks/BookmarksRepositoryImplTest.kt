package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.model.response.bookmarks.*
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksRepositoryImplTest {

    private lateinit var fakeApi: FakeBookmarksApi
    private lateinit var repository: BookmarksRepository
    private val testAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        appPassword = "pass",
        displayName = "Test User"
    )

    private lateinit var bookmarkDao: NoopBookmarkDao

    @BeforeTest
    fun setup() {
        fakeApi = FakeBookmarksApi()
        bookmarkDao = NoopBookmarkDao()
        repository = BookmarksRepositoryImpl(
            bookmarksApi = fakeApi,
            bookmarkDao = bookmarkDao,
            bookmarkFolderDao = NoopBookmarkFolderDao(),
            // Stateful tag DAO: getTags() now returns the reconciled Room view, so it must persist.
            bookmarkTagDao = FakeBookmarkTagDao(),
            settings = MapSettings()
        )
    }

    // ==================== Bookmark Tests ====================

    @Test
    fun getBookmarks_success_returnsMappedList() = runTest {
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(
                createTestBookmarkDTO(id = 1, title = "First"),
                createTestBookmarkDTO(id = 2, title = "Second")
            )
        )

        val result = repository.getBookmarks(account = testAccount)

        assertTrue(result.isSuccess)
        val bookmarks = result.getOrNull()!!
        assertEquals(2, bookmarks.size)
        assertEquals(1, bookmarks[0].id)
        assertEquals("First", bookmarks[0].title)
        assertEquals(2, bookmarks[1].id)
        assertEquals("Second", bookmarks[1].title)
        assertTrue(fakeApi.calledMethods.contains("getBookmarks"))
    }

    @Test
    fun getBookmarks_apiFailure_returnsError() = runTest {
        fakeApi.shouldFail = true

        val result = repository.getBookmarks(account = testAccount)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is RuntimeException)
    }

    @Test
    fun createBookmark_success_returnsBookmark() = runTest {
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            item = createTestBookmarkDTO(id = 10, title = "New Bookmark")
        )

        val result = repository.createBookmark(
            account = testAccount,
            url = "https://example.com",
            title = "New Bookmark",
            tags = listOf("test")
        )

        assertTrue(result.isSuccess)
        val bookmark = result.getOrNull()!!
        assertEquals(10, bookmark.id)
        assertEquals("New Bookmark", bookmark.title)
        assertTrue(fakeApi.calledMethods.contains("createBookmark"))
    }

    @Test
    fun updateBookmark_success_returnsUpdated() = runTest {
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            item = createTestBookmarkDTO(id = 5, title = "Updated Title")
        )

        val result = repository.updateBookmark(
            account = testAccount,
            bookmarkId = 5,
            request = UpdateBookmarkRequest(title = "Updated Title")
        )

        assertTrue(result.isSuccess)
        val bookmark = result.getOrNull()!!
        assertEquals(5, bookmark.id)
        assertEquals("Updated Title", bookmark.title)
        assertTrue(fakeApi.calledMethods.contains("updateBookmark"))
    }

    @Test
    fun deleteBookmark_softDeletes_byDetachingFromParentFolders() = runTest {
        // Without a cached row a delete is no longer possible (it used to say "success" without deleting
        // anything), so it is seeded, which is what really happens when deleting from the list.
        bookmarkDao.seeded = BookmarkEntity(
            id = 5, url = "https://x.test", title = "x", description = "", added = 0,
            lastmodified = 0, clickcount = 0, available = true, tags = "", folders = "7",
            accountId = "testuser@https://cloud.test.com", cachedAt = 0
        )
        // DELETE /bookmark/{id} is a HARD delete server-side: the repo must
        // soft-delete by detaching the bookmark from its parent folders (the
        // server treats that as trash) and must NOT call the hard-delete API.
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            item = createTestBookmarkDTO(id = 5)
        )

        val result = repository.deleteBookmark(account = testAccount, bookmarkId = 5)

        assertTrue(result.isSuccess)
        assertTrue(fakeApi.calledMethods.contains("removeBookmarkFromFolder"))
        assertTrue("deleteBookmark" !in fakeApi.calledMethods)
    }

    // ==================== Folder Tests ====================

    @Test
    fun getFolderHierarchy_success_returnsFolders() = runTest {
        fakeApi.folderResponse = FolderResponseDTO(
            status = "success",
            data = listOf(
                createTestFolderDTO(id = 1, title = "Work"),
                createTestFolderDTO(id = 2, title = "Personal")
            )
        )

        val result = repository.getFolderHierarchy(account = testAccount)

        assertTrue(result.isSuccess)
        val folders = result.getOrNull()!!
        assertEquals(2, folders.size)
        assertEquals("Work", folders[0].title)
        assertEquals("Personal", folders[1].title)
        assertTrue(fakeApi.calledMethods.contains("getFolderHierarchy"))
    }

    @Test
    fun createFolder_success_returnsFolder() = runTest {
        fakeApi.folderResponse = FolderResponseDTO(
            status = "success",
            item = createTestFolderDTO(id = 3, title = "New Folder")
        )

        val result = repository.createFolder(
            account = testAccount,
            title = "New Folder"
        )

        assertTrue(result.isSuccess)
        val folder = result.getOrNull()!!
        assertEquals(3, folder.id)
        assertEquals("New Folder", folder.title)
        assertTrue(fakeApi.calledMethods.contains("createFolder"))
    }

    // ==================== Tag Tests ====================

    @Test
    fun getTags_success_returnsTags() = runTest {
        fakeApi.tagsResponse = listOf("kotlin", "android", "news")

        val result = repository.getTags(account = testAccount)

        assertTrue(result.isSuccess)
        val tags = result.getOrNull()!!
        assertEquals(3, tags.size)
        assertEquals("kotlin", tags[0])
        assertEquals("android", tags[1])
        assertEquals("news", tags[2])
        assertTrue(fakeApi.calledMethods.contains("getTags"))
    }

    // ==================== Search Tests ====================

    @Test
    fun searchBookmarks_success_returnsResults() = runTest {
        fakeApi.bookmarkResponse = BookmarkResponseDTO(
            status = "success",
            data = listOf(
                createTestBookmarkDTO(id = 7, title = "Kotlin Guide")
            )
        )

        val result = repository.searchBookmarks(
            account = testAccount,
            query = "kotlin guide"
        )

        assertTrue(result.isSuccess)
        val bookmarks = result.getOrNull()!!
        assertEquals(1, bookmarks.size)
        assertEquals("Kotlin Guide", bookmarks[0].title)
        // searchBookmarks delegates to getBookmarks internally
        assertTrue(fakeApi.calledMethods.contains("getBookmarks"))
    }

    // ==================== Export Tests ====================

    @Test
    fun exportBookmarks_success_returnsString() = runTest {
        fakeApi.exportResponse = "<html><body><a href=\"https://example.com\">Example</a></body></html>"

        val result = repository.exportBookmarks(account = testAccount)

        assertTrue(result.isSuccess)
        val html = result.getOrNull()!!
        assertTrue(html.contains("example.com"))
        assertTrue(fakeApi.calledMethods.contains("exportBookmarks"))
    }

    // ==================== Test Helpers ====================

    private fun createTestBookmarkDTO(
        id: Int,
        title: String = "Bookmark $id"
    ) = BookmarkDTO(
        id = id,
        url = "https://example.com/$id",
        title = title,
        description = "Description for $id",
        added = 1000L,
        lastmodified = 2000L,
        clickcount = 0,
        available = true,
        tags = emptyList(),
        folders = listOf(-1)
    )

    private fun createTestFolderDTO(
        id: Int,
        title: String = "Folder $id"
    ) = FolderDTO(
        id = id,
        title = title,
        parentFolder = -1,
        userId = "testuser"
    )
}

// ==================== Fake Implementation ====================

class FakeBookmarksApi : BookmarksApi {

    var emptyTrashCalls = 0
    override suspend fun emptyTrash() { emptyTrashCalls++ }
    var shouldFail = false
    var bookmarkResponse = BookmarkResponseDTO(status = "success")
    var folderResponse = FolderResponseDTO(status = "success")
    var folderContentsResponse = FolderContentsResponseDTO(status = "success", data = emptyList())
    var folderCountResponse = FolderCountResponseDTO(status = "success", item = 0)
    var folderChildOrderResponse = FolderChildOrderResponseDTO(status = "success")
    var publicTokenResponse = PublicTokenResponseDTO(status = "success", item = "token-123")
    var folderHashResponse = FolderHashResponseDTO(status = "success", data = "abc123")
    var shareResponse = ShareResponseDTO(status = "success")
    var tagsResponse = listOf<String>()
    var tagResponse = TagResponseDTO(status = "success")
    var exportResponse = ""
    var lastDeletedTag: String? = null
    var lastRenamedFrom: String? = null
    val calledMethods = mutableListOf<String>()

    /** (page, limit) of each `getBookmarks`, to be able to assert how it is paged. */
    val getBookmarksCalls = mutableListOf<Pair<Int, Int>>()

    /** Response per page; if null, every page returns [bookmarkResponse]. */
    var bookmarkPages: List<BookmarkResponseDTO>? = null

    /** To tell "offline" from "the server says no". */
    var failWith: Throwable? = null

    private fun <T> checkFail(block: () -> T): T {
        failWith?.let { throw it }
        if (shouldFail) throw RuntimeException("API failure")
        return block()
    }

    override suspend fun getBookmarks(
        tags: List<String>,
        folder: Int,
        url: String?,
        page: Int,
        limit: Int,
        sortBy: String,
        search: List<String>,
        conjunction: String,
        unavailable: Boolean?,
        archived: Boolean?,
        untagged: Boolean?,
        duplicated: Boolean?,
        rootOnly: Boolean
    ): BookmarkResponseDTO = checkFail {
        calledMethods.add("getBookmarks")
        getBookmarksCalls.add(page to limit)
        bookmarkPages?.getOrNull(page) ?: bookmarkResponse
    }

    /** What each bookmark POST carried. */
    val createRequests = mutableListOf<CreateBookmarkRequestDTO>()

    override suspend fun createBookmark(request: CreateBookmarkRequestDTO): BookmarkResponseDTO = checkFail {
        calledMethods.add("createBookmark")
        createRequests.add(request)
        bookmarkResponse
    }

    override suspend fun getBookmark(id: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("getBookmark")
        bookmarkResponse
    }

    /** What each PUT carried: it is what the partial drain looks at. */
    val updateRequests = mutableListOf<UpdateBookmarkRequestDTO>()

    override suspend fun updateBookmark(id: Int, request: UpdateBookmarkRequestDTO): BookmarkResponseDTO = checkFail {
        calledMethods.add("updateBookmark")
        updateRequests.add(request)
        bookmarkResponse
    }

    override suspend fun deleteBookmark(id: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("deleteBookmark")
        bookmarkResponse
    }

    override suspend fun getBookmarkImage(id: Int): ByteArray = checkFail {
        calledMethods.add("getBookmarkImage")
        ByteArray(0)
    }

    override suspend fun getBookmarkFavicon(id: Int): ByteArray = checkFail {
        calledMethods.add("getBookmarkFavicon")
        ByteArray(0)
    }

    override suspend fun exportBookmarks(): String = checkFail {
        calledMethods.add("exportBookmarks")
        exportResponse
    }

    override suspend fun clickBookmark(url: String): BookmarkResponseDTO = checkFail {
        calledMethods.add("clickBookmark")
        bookmarkResponse
    }

    override suspend fun getFolderHierarchy(root: Int, layers: Int?): FolderResponseDTO = checkFail {
        calledMethods.add("getFolderHierarchy")
        folderResponse
    }

    override suspend fun getFolder(id: Int): FolderResponseDTO = checkFail {
        calledMethods.add("getFolder")
        folderResponse
    }

    override suspend fun createFolder(request: CreateFolderRequestDTO): FolderResponseDTO = checkFail {
        calledMethods.add("createFolder")
        folderResponse
    }

    override suspend fun updateFolder(id: Int, request: UpdateFolderRequestDTO): FolderResponseDTO = checkFail {
        calledMethods.add("updateFolder")
        folderResponse
    }

    override suspend fun deleteFolder(id: Int): FolderResponseDTO = checkFail {
        calledMethods.add("deleteFolder")
        folderResponse
    }

    override suspend fun getFolderContents(folderId: Int, layers: Int): FolderContentsResponseDTO = checkFail {
        calledMethods.add("getFolderContents")
        folderContentsResponse
    }

    override suspend fun getFolderCount(folderId: Int): FolderCountResponseDTO = checkFail {
        calledMethods.add("getFolderCount")
        folderCountResponse
    }

    override suspend fun getFolderChildOrder(folderId: Int, layers: Int): FolderChildOrderResponseDTO = checkFail {
        calledMethods.add("getFolderChildOrder")
        folderChildOrderResponse
    }

    override suspend fun setFolderChildOrder(
        folderId: Int,
        order: List<FolderChildOrderDTO>
    ): FolderChildOrderResponseDTO = checkFail {
        calledMethods.add("setFolderChildOrder")
        folderChildOrderResponse
    }

    override suspend fun addBookmarkToFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("addBookmarkToFolder")
        bookmarkResponse
    }

    override suspend fun removeBookmarkFromFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("removeBookmarkFromFolder")
        bookmarkResponse
    }

    override suspend fun getFolderPublicToken(folderId: Int): PublicTokenResponseDTO = checkFail {
        calledMethods.add("getFolderPublicToken")
        publicTokenResponse
    }

    override suspend fun createFolderPublicToken(folderId: Int): PublicTokenResponseDTO = checkFail {
        calledMethods.add("createFolderPublicToken")
        publicTokenResponse
    }

    override suspend fun deleteFolderPublicToken(folderId: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("deleteFolderPublicToken")
        bookmarkResponse
    }

    override suspend fun getFolderHash(folderId: Int, fields: List<String>): FolderHashResponseDTO = checkFail {
        calledMethods.add("getFolderHash")
        folderHashResponse
    }

    override suspend fun getTags(): List<String> = checkFail {
        calledMethods.add("getTags")
        tagsResponse
    }

    override suspend fun deleteTag(tag: String): TagResponseDTO = checkFail {
        calledMethods.add("deleteTag")
        lastDeletedTag = tag
        tagResponse
    }

    /**
     * A server that REALLY renames reflects the change in `getTags()`. The repository now checks it
     * (some servers answer `success` without applying anything when the tag's bookmarks belong to
     * another user), so the fake has to apply it or it would be simulating exactly the broken case.
     * To simulate that lying server, set `renameTagSilentlyIgnored = true`.
     */
    var renameTagSilentlyIgnored = false

    override suspend fun renameTag(oldTag: String, request: RenameTagRequestDTO): TagResponseDTO = checkFail {
        calledMethods.add("renameTag")
        lastRenamedFrom = oldTag
        if (!renameTagSilentlyIgnored) {
            tagsResponse = tagsResponse.map { if (it == oldTag) request.name else it }
                .let { if (oldTag in tagsResponse) it else it + request.name }
        }
        tagResponse
    }

    override suspend fun getFolderShares(folderId: Int): ShareResponseDTO = checkFail {
        calledMethods.add("getFolderShares")
        shareResponse
    }

    override suspend fun createShare(folderId: Int, request: CreateShareRequestDTO): ShareResponseDTO = checkFail {
        calledMethods.add("createShare")
        shareResponse
    }

    override suspend fun getShare(shareId: Int): ShareResponseDTO = checkFail {
        calledMethods.add("getShare")
        shareResponse
    }

    override suspend fun updateShare(shareId: Int, request: UpdateShareRequestDTO): ShareResponseDTO = checkFail {
        calledMethods.add("updateShare")
        shareResponse
    }

    override suspend fun deleteShare(shareId: Int): ShareResponseDTO = checkFail {
        calledMethods.add("deleteShare")
        shareResponse
    }

    override suspend fun getSharedFolders(): SharedFoldersResponseDTO = checkFail {
        calledMethods.add("getSharedFolders")
        SharedFoldersResponseDTO(status = "success")
    }

    override suspend fun getDeletedBookmarks(): BookmarkResponseDTO = checkFail {
        calledMethods.add("getDeletedBookmarks")
        bookmarkResponse
    }

    override suspend fun getDeletedFolders(): FolderResponseDTO = checkFail {
        calledMethods.add("getDeletedFolders")
        folderResponse
    }

    override suspend fun undeleteBookmark(folderId: Int, bookmarkId: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("undeleteBookmark")
        bookmarkResponse
    }

    override suspend fun undeleteFolder(folderId: Int): FolderResponseDTO = checkFail {
        calledMethods.add("undeleteFolder")
        folderResponse
    }

    override suspend fun hardDeleteBookmarkInFolder(folderId: Int, bookmarkId: Int): BookmarkResponseDTO = checkFail {
        calledMethods.add("hardDeleteBookmarkInFolder")
        bookmarkResponse
    }

    override suspend fun hardDeleteFolder(folderId: Int): FolderResponseDTO = checkFail {
        calledMethods.add("hardDeleteFolder")
        folderResponse
    }
}

// ==================== No-op DAO Fakes ====================
// Tests verify API mapping; persistence side-effects are out of scope.

private class NoopBookmarkDao : BookmarkDao {
    /**
     * The delete needs the local row to know which folders the bookmark has to be detached from. With
     * a fixed `null`, the test was exercising exactly the broken path —the one that fell back to the
     * root and returned success without deleting anything—, so now it can be seeded.
     */
    var seeded: BookmarkEntity? = null
    override fun observeAllBookmarks(accountId: String): Flow<List<BookmarkEntity>> = flowOf(emptyList())
    override fun observeVisibleBookmarks(accountId: String): Flow<List<BookmarkEntity>> = flowOf(emptyList())
    override suspend fun getAllBookmarks(accountId: String): List<BookmarkEntity> = emptyList()
    override suspend fun getBookmarkById(bookmarkId: Int, accountId: String): BookmarkEntity? =
        seeded?.takeIf { it.id == bookmarkId }
    override suspend fun getMaxLastModified(accountId: String): Long? = null
    override suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>) = Unit
    override suspend fun upsertBookmark(bookmark: BookmarkEntity) = Unit
    override suspend fun deleteBookmark(bookmarkId: Int, accountId: String) = Unit
    override suspend fun deleteAllForAccount(accountId: String) = Unit
    override suspend fun deleteAll() = Unit
    override suspend fun getPendingBookmarks(accountId: String): List<BookmarkEntity> = emptyList()
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(0)
    override fun observePendingBookmarkIds(accountId: String) = kotlinx.coroutines.flow.flowOf(emptyList<Int>())
    override suspend fun markBookmarkAsSynced(bookmarkId: Int, accountId: String) = Unit
    override suspend fun getSyncedBookmarkIds(accountId: String): List<Int> = emptyList()
    override suspend fun deleteBookmarksByIds(accountId: String, ids: List<Int>) = Unit
}

private class NoopBookmarkFolderDao : BookmarkFolderDao {

    override suspend fun getSyncedFolderIds(accountId: String): List<Int> = emptyList()
    override suspend fun deleteFoldersByIds(accountId: String, ids: List<Int>) {}
    override fun observeFolders(accountId: String): Flow<List<BookmarkFolderEntity>> = flowOf(emptyList())
    override fun observeVisibleFolders(accountId: String): Flow<List<BookmarkFolderEntity>> = flowOf(emptyList())
    override suspend fun getFolders(accountId: String): List<BookmarkFolderEntity> = emptyList()
    override suspend fun getFolderById(folderId: Int, accountId: String): BookmarkFolderEntity? = null
    override suspend fun upsertFolders(folders: List<BookmarkFolderEntity>) = Unit
    override suspend fun upsertFolder(folder: BookmarkFolderEntity) = Unit
    override suspend fun deleteFolder(folderId: Int, accountId: String) = Unit
    override suspend fun deleteAllForAccount(accountId: String) = Unit
    override suspend fun deleteAll() = Unit
    override suspend fun getPendingFolders(accountId: String): List<BookmarkFolderEntity> = emptyList()
    override fun observePendingSyncCount(accountId: String): Flow<Int> = flowOf(0)
    override suspend fun markFolderAsSynced(folderId: Int, accountId: String) = Unit
}

// (Tag DAO fake: reuse the stateful FakeBookmarkTagDao from BookmarksOfflineFirstTest — same package.)
