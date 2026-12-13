package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// =============================================================================
// Test data factories
// =============================================================================

fun testAccount(
    id: String = "test-account",
    serverUrl: String = "https://cloud.example.com",
    username: String = "testuser",
    appPassword: String = "app-password-123"
) = NextcloudAccount(
    id = id,
    serverUrl = serverUrl,
    username = username,
    appPassword = appPassword
)

fun testBookmark(
    id: Int = 1,
    url: String = "https://example.com",
    title: String = "Test Bookmark",
    description: String = "A test bookmark",
    added: Long = 1700000000L,
    lastmodified: Long? = 1700000100L,
    clickcount: Int = 0,
    available: Boolean = true,
    archivedFile: Int? = null,
    tags: List<String> = emptyList(),
    folders: List<Int> = emptyList()
) = Bookmark(
    id = id,
    url = url,
    target = null,
    title = title,
    description = description,
    added = added,
    lastmodified = lastmodified,
    clickcount = clickcount,
    available = available,
    archivedFile = archivedFile,
    userId = "testuser",
    tags = tags,
    folders = folders,
    htmlContent = null,
    textContent = null
)

fun testFolder(
    id: Int = 1,
    title: String = "Test Folder",
    parentFolder: Int = -1,
    children: List<Folder>? = null
) = Folder(
    id = id,
    title = title,
    parentFolder = parentFolder,
    userId = "testuser",
    userDisplayName = "Test User",
    children = children
)

fun testShare(
    id: Int = 1,
    folderId: Int = 1,
    participant: String = "otheruser",
    type: Int = 0,
    canWrite: Boolean = false,
    canShare: Boolean = false
) = Share(
    id = id,
    folderId = folderId,
    participant = participant,
    type = type,
    canWrite = canWrite,
    canShare = canShare
)

// =============================================================================
// FakeBookmarksRepository
// =============================================================================

class FakeBookmarksRepository : BookmarksRepository {

    /** Veces que se llamó a [emptyTrash] (el purgado bulk server-side). */
    var emptyTrashCalls = 0
    var emptyTrashResult: Result<Unit> = Result.success(Unit)
    override suspend fun emptyTrash(account: NextcloudAccount): Result<Unit> {
        emptyTrashCalls++
        return emptyTrashResult
    }

    // --- Configurable results ---
    var getBookmarksResult: Result<List<Bookmark>> = Result.success(emptyList())
    var createBookmarkResult: Result<Bookmark> = Result.success(testBookmark())
    var getBookmarkResult: Result<Bookmark> = Result.success(testBookmark())
    var updateBookmarkResult: Result<Bookmark> = Result.success(testBookmark())
    var deleteBookmarkResult: Result<Unit> = Result.success(Unit)
    var getBookmarkImageResult: Result<ByteArray> = Result.success(ByteArray(0))
    var getBookmarkFaviconResult: Result<ByteArray> = Result.success(ByteArray(0))
    var exportBookmarksResult: Result<String> = Result.success("<html></html>")
    var clickBookmarkResult: Result<Unit> = Result.success(Unit)
    var quickCreateBookmarkResult: Result<Bookmark> = Result.success(testBookmark())

    var getFolderHierarchyResult: Result<List<Folder>> = Result.success(emptyList())
    var getFolderResult: Result<Folder> = Result.success(testFolder())
    var createFolderResult: Result<Folder> = Result.success(testFolder())
    var updateFolderResult: Result<Folder> = Result.success(testFolder())
    var deleteFolderResult: Result<Unit> = Result.success(Unit)
    var getFolderContentsResult: Result<List<FolderWithContents>> = Result.success(emptyList())
    var getFolderBookmarkCountResult: Result<Int> = Result.success(0)
    var getFolderChildOrderResult: Result<List<FolderChildOrder>> = Result.success(emptyList())
    var setFolderChildOrderResult: Result<Unit> = Result.success(Unit)
    var addBookmarkToFolderResult: Result<Unit> = Result.success(Unit)
    var removeBookmarkFromFolderResult: Result<Unit> = Result.success(Unit)
    var getFolderPublicTokenResult: Result<String> = Result.success("public-token-123")
    var createFolderPublicTokenResult: Result<String> = Result.success("new-public-token")
    var deleteFolderPublicTokenResult: Result<Unit> = Result.success(Unit)
    var getFolderHashResult: Result<String> = Result.success("abc123hash")

    var getTagsResult: Result<List<String>> = Result.success(emptyList())
    var deleteTagResult: Result<Unit> = Result.success(Unit)
    var renameTagResult: Result<Unit> = Result.success(Unit)

    var getFolderSharesResult: Result<List<Share>> = Result.success(emptyList())
    var createShareResult: Result<Share> = Result.success(testShare())
    var getShareResult: Result<Share> = Result.success(testShare())
    var updateShareResult: Result<Share> = Result.success(testShare())
    var deleteShareResult: Result<Unit> = Result.success(Unit)

    var searchBookmarksResult: Result<List<Bookmark>> = Result.success(emptyList())

    // --- Flow sources ---
    var observeBookmarksFlow: Flow<List<Bookmark>> = flowOf(emptyList())
    var observeFoldersFlow: Flow<List<Folder>> = flowOf(emptyList())
    var observeTagsFlow: Flow<List<String>> = flowOf(emptyList())

    // --- Call tracking ---
    data class GetBookmarksCall(
        val account: NextcloudAccount,
        val tags: List<String>,
        val folder: Int,
        val page: Int,
        val limit: Int,
        val sortBy: String,
        val search: List<String>,
        val conjunction: String,
        val unavailable: Boolean?,
        val archived: Boolean?,
        val untagged: Boolean?,
        val duplicated: Boolean?
    )
    val getBookmarksCalls = mutableListOf<GetBookmarksCall>()
    val createBookmarkCalls = mutableListOf<Any>()
    val getBookmarkByIdCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val updateBookmarkCalls = mutableListOf<Triple<NextcloudAccount, Int, UpdateBookmarkRequest>>()
    val deleteBookmarkCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val exportBookmarksCalls = mutableListOf<NextcloudAccount>()
    val clickBookmarkCalls = mutableListOf<Pair<NextcloudAccount, String>>()
    val quickCreateBookmarkCalls = mutableListOf<Triple<NextcloudAccount, String, String?>>()

    val getFolderHierarchyCalls = mutableListOf<Any>()
    val getFolderCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val createFolderCalls = mutableListOf<Triple<NextcloudAccount, String, Int>>()
    val updateFolderCalls = mutableListOf<Triple<NextcloudAccount, Int, UpdateFolderRequest>>()
    val deleteFolderCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val getFolderContentsCalls = mutableListOf<Any>()
    val getFolderBookmarkCountCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val getFolderChildOrderCalls = mutableListOf<Any>()
    val setFolderChildOrderCalls = mutableListOf<Any>()
    val addBookmarkToFolderCalls = mutableListOf<Triple<NextcloudAccount, Int, Int>>()
    val removeBookmarkFromFolderCalls = mutableListOf<Triple<NextcloudAccount, Int, Int>>()
    val getFolderPublicTokenCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val createFolderPublicTokenCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val deleteFolderPublicTokenCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val getFolderHashCalls = mutableListOf<Any>()

    val getTagsCalls = mutableListOf<NextcloudAccount>()
    val deleteTagCalls = mutableListOf<Pair<NextcloudAccount, String>>()
    val renameTagCalls = mutableListOf<Triple<NextcloudAccount, String, String>>()

    val getFolderSharesCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val createShareCalls = mutableListOf<Any>()
    val getShareCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val updateShareCalls = mutableListOf<Any>()
    val deleteShareCalls = mutableListOf<Pair<NextcloudAccount, Int>>()

    val searchBookmarksCalls = mutableListOf<Any>()

    // --- Implementations ---

    override suspend fun getBookmarks(
        account: NextcloudAccount, tags: List<String>, folder: Int,
        url: String?, page: Int, limit: Int, sortBy: String,
        search: List<String>, conjunction: String,
        unavailable: Boolean?, archived: Boolean?,
        untagged: Boolean?, duplicated: Boolean?, rootOnly: Boolean
    ): Result<List<Bookmark>> {
        getBookmarksCalls.add(GetBookmarksCall(account, tags, folder, page, limit, sortBy, search, conjunction, unavailable, archived, untagged, duplicated))
        return getBookmarksResult
    }

    val prunedServerIds = mutableListOf<List<Int>>()
    override suspend fun pruneBookmarksNotIn(account: NextcloudAccount, serverIds: List<Int>): Result<Unit> {
        prunedServerIds.add(serverIds)
        return Result.success(Unit)
    }

    override suspend fun createBookmark(
        account: NextcloudAccount, url: String, title: String?,
        description: String?, tags: List<String>, folders: List<Int>
    ): Result<Bookmark> {
        createBookmarkCalls.add(Unit)
        return createBookmarkResult
    }

    override suspend fun getBookmark(account: NextcloudAccount, bookmarkId: Int): Result<Bookmark> {
        getBookmarkByIdCalls.add(account to bookmarkId)
        return getBookmarkResult
    }

    override suspend fun updateBookmark(
        account: NextcloudAccount, bookmarkId: Int, request: UpdateBookmarkRequest
    ): Result<Bookmark> {
        updateBookmarkCalls.add(Triple(account, bookmarkId, request))
        return updateBookmarkResult
    }

    override suspend fun deleteBookmark(account: NextcloudAccount, bookmarkId: Int): Result<Unit> {
        deleteBookmarkCalls.add(account to bookmarkId)
        return deleteBookmarkResult
    }

    override suspend fun getBookmarkImage(account: NextcloudAccount, bookmarkId: Int): Result<ByteArray> = getBookmarkImageResult
    override suspend fun getBookmarkFavicon(account: NextcloudAccount, bookmarkId: Int): Result<ByteArray> = getBookmarkFaviconResult

    override suspend fun exportBookmarks(account: NextcloudAccount): Result<String> {
        exportBookmarksCalls.add(account)
        return exportBookmarksResult
    }

    override suspend fun clickBookmark(account: NextcloudAccount, url: String): Result<Unit> {
        clickBookmarkCalls.add(account to url)
        return clickBookmarkResult
    }

    override suspend fun getFolderHierarchy(account: NextcloudAccount, root: Int, layers: Int?): Result<List<Folder>> {
        getFolderHierarchyCalls.add(Unit)
        return getFolderHierarchyResult
    }

    override suspend fun getFolder(account: NextcloudAccount, folderId: Int): Result<Folder> {
        getFolderCalls.add(account to folderId)
        return getFolderResult
    }

    override suspend fun createFolder(account: NextcloudAccount, title: String, parentFolder: Int): Result<Folder> {
        createFolderCalls.add(Triple(account, title, parentFolder))
        return createFolderResult
    }

    override suspend fun updateFolder(account: NextcloudAccount, folderId: Int, request: UpdateFolderRequest): Result<Folder> {
        updateFolderCalls.add(Triple(account, folderId, request))
        return updateFolderResult
    }

    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Int): Result<Unit> {
        deleteFolderCalls.add(account to folderId)
        return deleteFolderResult
    }

    override suspend fun getFolderContents(account: NextcloudAccount, folderId: Int, layers: Int): Result<List<FolderWithContents>> {
        getFolderContentsCalls.add(Unit)
        return getFolderContentsResult
    }

    override suspend fun getFolderBookmarkCount(account: NextcloudAccount, folderId: Int): Result<Int> {
        getFolderBookmarkCountCalls.add(account to folderId)
        return getFolderBookmarkCountResult
    }

    override suspend fun getFolderChildOrder(account: NextcloudAccount, folderId: Int, layers: Int): Result<List<FolderChildOrder>> {
        getFolderChildOrderCalls.add(Unit)
        return getFolderChildOrderResult
    }

    override suspend fun setFolderChildOrder(account: NextcloudAccount, folderId: Int, order: List<FolderChildOrder>): Result<Unit> {
        setFolderChildOrderCalls.add(Unit)
        return setFolderChildOrderResult
    }

    override suspend fun addBookmarkToFolder(account: NextcloudAccount, folderId: Int, bookmarkId: Int): Result<Unit> {
        addBookmarkToFolderCalls.add(Triple(account, folderId, bookmarkId))
        return addBookmarkToFolderResult
    }

    override suspend fun removeBookmarkFromFolder(account: NextcloudAccount, folderId: Int, bookmarkId: Int): Result<Unit> {
        removeBookmarkFromFolderCalls.add(Triple(account, folderId, bookmarkId))
        return removeBookmarkFromFolderResult
    }

    override suspend fun getFolderPublicToken(account: NextcloudAccount, folderId: Int): Result<String> {
        getFolderPublicTokenCalls.add(account to folderId)
        return getFolderPublicTokenResult
    }

    override suspend fun createFolderPublicToken(account: NextcloudAccount, folderId: Int): Result<String> {
        createFolderPublicTokenCalls.add(account to folderId)
        return createFolderPublicTokenResult
    }

    override suspend fun deleteFolderPublicToken(account: NextcloudAccount, folderId: Int): Result<Unit> {
        deleteFolderPublicTokenCalls.add(account to folderId)
        return deleteFolderPublicTokenResult
    }

    override suspend fun getFolderHash(account: NextcloudAccount, folderId: Int, fields: List<String>): Result<String> {
        getFolderHashCalls.add(Unit)
        camposDelUltimoHash = fields
        return getFolderHashResult
    }

    /** Campos pedidos en el último `getFolderHash` (QA-A3-07). */
    var camposDelUltimoHash: List<String> = emptyList()

    var persistedRootHash: String? = null
    override suspend fun getPersistedRootHash(account: NextcloudAccount): String? = persistedRootHash
    override suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String) {
        persistedRootHash = hash
    }

    override suspend fun getTags(account: NextcloudAccount): Result<List<String>> {
        getTagsCalls.add(account)
        return getTagsResult
    }

    override suspend fun deleteTag(account: NextcloudAccount, tag: String): Result<Unit> {
        deleteTagCalls.add(account to tag)
        return deleteTagResult
    }

    override suspend fun renameTag(account: NextcloudAccount, oldTag: String, newTag: String): Result<Unit> {
        renameTagCalls.add(Triple(account, oldTag, newTag))
        return renameTagResult
    }

    override suspend fun getFolderShares(account: NextcloudAccount, folderId: Int): Result<List<Share>> {
        getFolderSharesCalls.add(account to folderId)
        return getFolderSharesResult
    }

    override suspend fun createShare(
        account: NextcloudAccount, folderId: Int, participant: String,
        type: Int, canWrite: Boolean, canShare: Boolean
    ): Result<Share> {
        createShareCalls.add(Unit)
        return createShareResult
    }

    override suspend fun getShare(account: NextcloudAccount, shareId: Int): Result<Share> {
        getShareCalls.add(account to shareId)
        return getShareResult
    }

    override suspend fun updateShare(
        account: NextcloudAccount, shareId: Int, canWrite: Boolean, canShare: Boolean
    ): Result<Share> {
        updateShareCalls.add(Unit)
        return updateShareResult
    }

    override suspend fun deleteShare(account: NextcloudAccount, shareId: Int): Result<Unit> {
        deleteShareCalls.add(account to shareId)
        return deleteShareResult
    }

    override fun observeBookmarks(account: NextcloudAccount, folder: Int): Flow<List<Bookmark>> = observeBookmarksFlow
    override fun observeFolders(account: NextcloudAccount): Flow<List<Folder>> = observeFoldersFlow
    override fun observeTags(account: NextcloudAccount): Flow<List<String>> = observeTagsFlow

    override suspend fun searchBookmarks(
        account: NextcloudAccount, query: String, tags: List<String>, folder: Int
    ): Result<List<Bookmark>> {
        searchBookmarksCalls.add(Unit)
        return searchBookmarksResult
    }

    override suspend fun quickCreateBookmark(account: NextcloudAccount, url: String, title: String?): Result<Bookmark> {
        quickCreateBookmarkCalls.add(Triple(account, url, title))
        return quickCreateBookmarkResult
    }

    // --- Trash + sharing endpoints (introduced by Bookmarks P0 refactor) ---

    var performInitialSyncResult: Result<Unit> = Result.success(Unit)
    var getSharedWithMeFoldersResult: Result<List<Folder>> = Result.success(emptyList())
    var getSharedWithMeFolderIdsResult: Result<List<Int>> = Result.success(emptyList())
    var getDeletedBookmarksResult: Result<List<Bookmark>> = Result.success(emptyList())
    var getDeletedFoldersResult: Result<List<Folder>> = Result.success(emptyList())
    var restoreBookmarkResult: Result<Unit> = Result.success(Unit)
    var restoreFolderResult: Result<Unit> = Result.success(Unit)
    var permanentlyDeleteBookmarkResult: Result<Unit> = Result.success(Unit)
    var permanentlyDeleteFolderResult: Result<Unit> = Result.success(Unit)

    val performInitialSyncCalls = mutableListOf<NextcloudAccount>()
    val clearLocalCacheCalls = mutableListOf<Unit>()
    val getSharedWithMeFoldersCalls = mutableListOf<NextcloudAccount>()
    val getSharedWithMeFolderIdsCalls = mutableListOf<NextcloudAccount>()
    val getDeletedBookmarksCalls = mutableListOf<NextcloudAccount>()
    val getDeletedFoldersCalls = mutableListOf<NextcloudAccount>()
    val restoreBookmarkCalls = mutableListOf<Triple<NextcloudAccount, Int, Int>>()
    val restoreFolderCalls = mutableListOf<Pair<NextcloudAccount, Int>>()
    val permanentlyDeleteBookmarkCalls = mutableListOf<Triple<NextcloudAccount, Int, Int>>()
    val permanentlyDeleteFolderCalls = mutableListOf<Pair<NextcloudAccount, Int>>()

    override suspend fun performInitialSync(account: NextcloudAccount): Result<Unit> {
        performInitialSyncCalls.add(account)
        return performInitialSyncResult
    }

    override suspend fun clearLocalCache() {
        clearLocalCacheCalls.add(Unit)
    }

    override suspend fun getSharedWithMeFolders(account: NextcloudAccount): Result<List<Folder>> {
        getSharedWithMeFoldersCalls.add(account)
        return getSharedWithMeFoldersResult
    }

    override suspend fun getSharedWithMeFolderIds(account: NextcloudAccount): Result<List<Int>> {
        getSharedWithMeFolderIdsCalls.add(account)
        return getSharedWithMeFolderIdsResult
    }

    override suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>> {
        getDeletedBookmarksCalls.add(account)
        return getDeletedBookmarksResult
    }

    override suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>> {
        getDeletedFoldersCalls.add(account)
        return getDeletedFoldersResult
    }

    override suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int,
    ): Result<Unit> {
        restoreBookmarkCalls.add(Triple(account, folderId, bookmarkId))
        return restoreBookmarkResult
    }

    override suspend fun restoreFolder(account: NextcloudAccount, folderId: Int): Result<Unit> {
        restoreFolderCalls.add(account to folderId)
        return restoreFolderResult
    }

    override suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int,
    ): Result<Unit> {
        permanentlyDeleteBookmarkCalls.add(Triple(account, folderId, bookmarkId))
        return permanentlyDeleteBookmarkResult
    }

    override suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int,
    ): Result<Unit> {
        permanentlyDeleteFolderCalls.add(account to folderId)
        return permanentlyDeleteFolderResult
    }
}
