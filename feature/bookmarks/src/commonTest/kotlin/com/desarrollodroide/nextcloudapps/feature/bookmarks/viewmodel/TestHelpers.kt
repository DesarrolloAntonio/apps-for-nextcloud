package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.model.news.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    title: String = "Example",
    description: String = "",
    added: Long = 1000L,
    clickcount: Int = 0,
    available: Boolean = true,
    archivedFile: Int? = null,
    tags: List<String> = emptyList(),
    folders: List<Int> = emptyList()
) = Bookmark(
    id = id,
    url = url,
    title = title,
    description = description,
    added = added,
    clickcount = clickcount,
    available = available,
    archivedFile = archivedFile,
    tags = tags,
    folders = folders
)

fun testShare(
    id: Int = 1,
    folderId: Int = 1,
    participant: String = "testuser",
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

fun testFolder(
    id: Int = 1,
    title: String = "Test Folder",
    parentFolder: Int = -1,
    /** `null` = own folder (the server does not annotate it); another uid = shared with you. */
    userId: String? = null,
    children: List<Folder>? = null
) = Folder(
    id = id,
    title = title,
    parentFolder = parentFolder,
    userId = userId,
    children = children
)

// =============================================================================
// FakeBookmarksRepository
// =============================================================================

class FakeBookmarksRepository : BookmarksRepository {

    /** Times [emptyTrash] was called (the bulk server-side purge). */
    var emptyTrashCalls = 0
    var emptyTrashResult: Result<Unit> = Result.success(Unit)
    override suspend fun emptyTrash(account: NextcloudAccount): Result<Unit> {
        emptyTrashCalls++
        return emptyTrashResult
    }

    var getBookmarksResult: Result<List<Bookmark>> = Result.success(emptyList())
    var getBookmarksGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    /** If set, getBookmarks returns the page at the requested index (for pagination tests). */
    var getBookmarksPages: List<List<Bookmark>>? = null
    var createBookmarkResult: Result<Bookmark> = Result.success(testBookmark())
    var getBookmarkResult: Result<Bookmark> = Result.success(testBookmark())
    var updateBookmarkResult: Result<Bookmark> = Result.success(testBookmark())
    var deleteBookmarkResult: Result<Unit> = Result.success(Unit)
    var clickBookmarkResult: Result<Unit> = Result.success(Unit)
    var getFolderHierarchyResult: Result<List<Folder>> = Result.success(emptyList())
    var getTagsResult: Result<List<String>> = Result.success(emptyList())

    // --- Trash / Shared-with-you (added in the Trash refactor) ---

    /** Result returned by [getSharedWithMeFolders]. Defaults to empty list. */
    var sharedWithMeFoldersResult: Result<List<Folder>> = Result.success(emptyList())

    /** Shares per folder, for [getFolderShares]. No entry = no shares. */
    var folderSharesById: Map<Int, List<Share>> = emptyMap()

    /** Result returned by [getDeletedBookmarks]. Defaults to empty list. */
    var deletedBookmarksResult: Result<List<Bookmark>> = Result.success(emptyList())

    /** Result returned by [getDeletedFolders]. Defaults to empty list. */
    var deletedFoldersResult: Result<List<Folder>> = Result.success(emptyList())

    /**
     * If non-null, [permanentlyDeleteBookmark] fails with this exception for
     * the given folderId. Used to test the multi-folder fallback behavior:
     * set `permanentDeleteBookmarkFailFor = setOf(5, 7)` so the VM needs to
     * try folder id -1 (or another) before succeeding.
     */
    var permanentDeleteBookmarkFailFor: Set<Int> = emptySet()

    /** Global failure override for [permanentlyDeleteBookmark]. */
    var permanentDeleteBookmarkResult: Result<Unit> = Result.success(Unit)

    var restoreBookmarkResult: Result<Unit> = Result.success(Unit)
    var restoreFolderResult: Result<Unit> = Result.success(Unit)
    var permanentDeleteFolderResult: Result<Unit> = Result.success(Unit)

    val getBookmarksCalls = mutableListOf<String>() // track sortBy param
    val createBookmarkCalls = mutableListOf<String>() // track url
    val createBookmarkFolders = mutableListOf<List<Int>>()
    /** The title that reaches the repository on each `createBookmark` (`null` = let the server set it). */
    val createBookmarkTitles = mutableListOf<String?>()
    /** If set, `createBookmark` does not answer until it completes: a slow network. */
    var createBookmarkGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val deleteBookmarkCalls = mutableListOf<Int>()
    val clickBookmarkCalls = mutableListOf<String>()
    val updateBookmarkCalls = mutableListOf<Triple<NextcloudAccount, Int, UpdateBookmarkRequest>>()

    /** Every (folderId, bookmarkId) pair passed to [permanentlyDeleteBookmark]. */
    val permanentDeleteBookmarkCalls = mutableListOf<Pair<Int, Int>>()

    /** Every (folderId, bookmarkId) pair passed to [restoreBookmark]. */
    val restoreBookmarkCalls = mutableListOf<Pair<Int, Int>>()

    val restoreFolderCalls = mutableListOf<Int>()
    val permanentDeleteFolderCalls = mutableListOf<Int>()
    var getSharedWithMeFoldersCalls = 0
    var getDeletedBookmarksCalls = 0
    var getDeletedFoldersCalls = 0
    var performInitialSyncCalls = 0
    var clearLocalCacheCalls = 0
    /** The last `limit` the ViewModel asked for. */
    var lastRequestedLimit: Int? = null

    override suspend fun getBookmarks(
        account: NextcloudAccount, tags: List<String>, folder: Int,
        url: String?, page: Int, limit: Int, sortBy: String,
        search: List<String>, conjunction: String,
        unavailable: Boolean?, archived: Boolean?,
        untagged: Boolean?, duplicated: Boolean?, rootOnly: Boolean
    ): Result<List<Bookmark>> {
        getBookmarksCalls.add(sortBy)
        // A slow network: the request does not return until the test says so.
        getBookmarksGate?.await()
        // The server never returns more than `limit`. Respecting that is what allows testing the
        // "there is more" probe (limit+1 is requested and we check whether limit+1 come back).
        lastRequestedLimit = limit
        getBookmarksPages?.let { pages -> return Result.success(pages.getOrElse(page) { emptyList() }) }
        return getBookmarksResult.map { it.take(limit) }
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
        createBookmarkCalls.add(url)
        createBookmarkFolders.add(folders)
        createBookmarkTitles.add(title)
        createBookmarkGate?.await()
        return createBookmarkResult
    }

    override suspend fun getBookmark(account: NextcloudAccount, bookmarkId: Int) = getBookmarkResult

    override suspend fun updateBookmark(
        account: NextcloudAccount, bookmarkId: Int, request: UpdateBookmarkRequest
    ): Result<Bookmark> {
        updateBookmarkCalls.add(Triple(account, bookmarkId, request))
        return updateBookmarkResult
    }

    override suspend fun deleteBookmark(account: NextcloudAccount, bookmarkId: Int): Result<Unit> {
        deleteBookmarkCalls.add(bookmarkId)
        return deleteBookmarkResult
    }

    override suspend fun getBookmarkImage(account: NextcloudAccount, bookmarkId: Int) = Result.success(ByteArray(0))
    override suspend fun getBookmarkFavicon(account: NextcloudAccount, bookmarkId: Int) = Result.success(ByteArray(0))
    override suspend fun exportBookmarks(account: NextcloudAccount) = Result.success("<html></html>")

    override suspend fun clickBookmark(account: NextcloudAccount, url: String): Result<Unit> {
        clickBookmarkCalls.add(url)
        return clickBookmarkResult
    }

    override suspend fun getFolderHierarchy(
        account: NextcloudAccount,
        root: Int,
        layers: Int?
    ): Result<List<Folder>> {
        // Only the ROOT query redefines the whole tree, as in the real repository.
        if (root == -1) getFolderHierarchyResult.getOrNull()?.let { foldersFlow.value = it }
        return getFolderHierarchyResult
    }
    override suspend fun getFolder(account: NextcloudAccount, folderId: Int) = Result.success(testFolder())
    override suspend fun createFolder(account: NextcloudAccount, title: String, parentFolder: Int) = Result.success(testFolder())
    override suspend fun updateFolder(account: NextcloudAccount, folderId: Int, request: UpdateFolderRequest) = Result.success(testFolder())
    /** Folder ids whose deletion the server rejects, to test half-done batches. */
    val deleteFolderFailsFor = mutableSetOf<Int>()
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Int): Result<Unit> =
        if (folderId in deleteFolderFailsFor) {
            Result.failure(IllegalStateException("You do not have permission on that folder"))
        } else {
            Result.success(Unit)
        }
    override suspend fun getFolderContents(account: NextcloudAccount, folderId: Int, layers: Int) = Result.success(emptyList<FolderWithContents>())
    override suspend fun getFolderBookmarkCount(account: NextcloudAccount, folderId: Int) = Result.success(0)
    override suspend fun getFolderChildOrder(account: NextcloudAccount, folderId: Int, layers: Int) = Result.success(emptyList<FolderChildOrder>())
    override suspend fun setFolderChildOrder(account: NextcloudAccount, folderId: Int, order: List<FolderChildOrder>) = Result.success(Unit)
    /** Pares (folderId, bookmarkId) pasados a [addBookmarkToFolder]. */
    val addBookmarkToFolderCalls = mutableListOf<Pair<Int, Int>>()

    /** Pares (folderId, bookmarkId) pasados a [removeBookmarkFromFolder]. */
    val removeBookmarkFromFolderCalls = mutableListOf<Pair<Int, Int>>()

    override suspend fun addBookmarkToFolder(account: NextcloudAccount, folderId: Int, bookmarkId: Int): Result<Unit> {
        addBookmarkToFolderCalls.add(folderId to bookmarkId)
        return Result.success(Unit)
    }

    override suspend fun removeBookmarkFromFolder(account: NextcloudAccount, folderId: Int, bookmarkId: Int): Result<Unit> {
        removeBookmarkFromFolderCalls.add(folderId to bookmarkId)
        return Result.success(Unit)
    }
    override suspend fun getFolderPublicToken(account: NextcloudAccount, folderId: Int) = Result.success("token")
    override suspend fun createFolderPublicToken(account: NextcloudAccount, folderId: Int) = Result.success("token")
    override suspend fun deleteFolderPublicToken(account: NextcloudAccount, folderId: Int) = Result.success(Unit)
    var folderHash = "hash"
    override suspend fun getFolderHash(account: NextcloudAccount, folderId: Int, fields: List<String>) = Result.success(folderHash)

    private var persistedRootHash: String? = null

    /** Sealed hashes. Sealing after an incomplete paged fetch freezes the loss. */
    val setPersistedRootHashCalls = mutableListOf<String>()

    override suspend fun getPersistedRootHash(account: NextcloudAccount): String? = persistedRootHash
    override suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String) {
        persistedRootHash = hash
        setPersistedRootHashCalls.add(hash)
    }

    override suspend fun getTags(account: NextcloudAccount) = getTagsResult
    override suspend fun deleteTag(account: NextcloudAccount, tag: String) = Result.success(Unit)
    override suspend fun renameTag(account: NextcloudAccount, oldTag: String, newTag: String) = Result.success(Unit)

    override suspend fun getFolderShares(account: NextcloudAccount, folderId: Int) =
        Result.success(folderSharesById[folderId].orEmpty())
    override suspend fun createShare(account: NextcloudAccount, folderId: Int, participant: String, type: Int, canWrite: Boolean, canShare: Boolean) = Result.failure<Share>(NotImplementedError())
    override suspend fun getShare(account: NextcloudAccount, shareId: Int) = Result.failure<Share>(NotImplementedError())
    override suspend fun updateShare(account: NextcloudAccount, shareId: Int, canWrite: Boolean, canShare: Boolean) = Result.failure<Share>(NotImplementedError())
    override suspend fun deleteShare(account: NextcloudAccount, shareId: Int) = Result.success(Unit)

    /**
     * Backing list for [observeBookmarks] — simulates the Room cache (the SOT). Backed by a
     * MutableStateFlow so tests can seed it either BEFORE or AFTER the ViewModel is created and the
     * observer re-emits reactively (mirrors real Room invalidation). Setting it pushes the new value.
     */
    private val observeBookmarksFlow = MutableStateFlow<List<Bookmark>>(emptyList())
    var observeBookmarksResult: List<Bookmark>
        get() = observeBookmarksFlow.value
        set(value) { observeBookmarksFlow.value = value }
    override fun observeBookmarks(account: NextcloudAccount, folder: Int): Flow<List<Bookmark>> = observeBookmarksFlow
    /**
     * The folder tree is Room-sourced, so the fake has to behave like Room and not like an empty
     * stub. The hierarchy returned by the network is persisted and the flow re-emits — which is what
     * `BookmarksRepositoryImpl.getFolderHierarchy` does with its `upsertFolders`. With
     * `flowOf(emptyList())` the ViewModel would never see anything and the tests would measure a
     * false empty state.
     */
    val foldersFlow = MutableStateFlow<List<Folder>>(emptyList())

    override fun observeFolders(account: NextcloudAccount): Flow<List<Folder>> = foldersFlow
    override fun observeTags(account: NextcloudAccount) = flowOf(emptyList<String>())
    override suspend fun searchBookmarks(account: NextcloudAccount, query: String, tags: List<String>, folder: Int) = Result.success(emptyList<Bookmark>())
    override suspend fun quickCreateBookmark(account: NextcloudAccount, url: String, title: String?) = Result.success(testBookmark())

    // --- Offline sync / Trash / Shared-with-you ---

    override suspend fun performInitialSync(account: NextcloudAccount): Result<Unit> {
        performInitialSyncCalls++
        return Result.success(Unit)
    }

    override suspend fun clearLocalCache() {
        clearLocalCacheCalls++
    }

    override suspend fun getSharedWithMeFolderIds(account: NextcloudAccount): Result<List<Int>> {
        getSharedWithMeFoldersCalls++
        return sharedWithMeFoldersResult.map { folders -> folders.map { it.id } }
    }

    override suspend fun getSharedWithMeFolders(account: NextcloudAccount): Result<List<Folder>> {
        getSharedWithMeFoldersCalls++
        return sharedWithMeFoldersResult
    }

    override suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>> {
        getDeletedBookmarksCalls++
        return deletedBookmarksResult
    }

    override suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>> {
        getDeletedFoldersCalls++
        return deletedFoldersResult
    }

    override suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> {
        restoreBookmarkCalls.add(folderId to bookmarkId)
        return restoreBookmarkResult
    }

    override suspend fun restoreFolder(account: NextcloudAccount, folderId: Int): Result<Unit> {
        restoreFolderCalls.add(folderId)
        return restoreFolderResult
    }

    override suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> {
        permanentDeleteBookmarkCalls.add(folderId to bookmarkId)
        if (folderId in permanentDeleteBookmarkFailFor) {
            return Result.failure(IllegalStateException("Folder $folderId rejected the delete"))
        }
        return permanentDeleteBookmarkResult
    }

    override suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        permanentDeleteFolderCalls.add(folderId)
        return permanentDeleteFolderResult
    }
}

// =============================================================================
// FakeAuthRepository (minimal for SessionUseCase)
// =============================================================================

class FakeAuthRepository : AuthRepository {
    private val _sessionState = MutableStateFlow<NextcloudAccount?>(null)
    override val sessionState: StateFlow<NextcloudAccount?> = _sessionState

    override val sessionRejected = MutableStateFlow(false)
    override fun currentSessionInfo(): SessionInfo? = null

    var currentSession: NextcloudAccount? = null
    var validateSessionResult: Boolean = true
    var savedCredentials: SavedCredentials? = null

    override suspend fun exchangeOneTimePassword(serverUrl: String, loginName: String, oneTimePassword: String) =
        Result.failure<String>(NotImplementedError())

    override suspend fun loginDirect(serverUrl: String, username: String, password: String) = AuthResult.Success(testAccount()) as AuthResult
    override suspend fun startLoginFlow(serverUrl: String) = AuthResult.Success(testAccount()) as AuthResult
    override suspend fun pollLoginFlow(pollEndpoint: String, token: String): PollResponse? = null
    override suspend fun createAccountFromPollResponse(pollResponse: PollResponse, originalServerUrl: String) = testAccount()
    override suspend fun verifyServer(serverUrl: String) = true
    override suspend fun validateServer(
        serverUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            version = "33.0.2.2",
            versionString = "33.0.2",
            productName = "Nextcloud",
        )
    override suspend fun probeLoginEndpoint(
        pollEndpointUrl: String,
    ): com.desarrollodroide.nextcloudapps.model.ServerValidationResult =
        com.desarrollodroide.nextcloudapps.model.ServerValidationResult.Valid(
            version = "",
            versionString = "",
            productName = "",
        )
    override suspend fun getCurrentSession() = currentSession
    override suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        _sessionState.value = account
        return Result.success(Unit)
    }
    override suspend fun clearSession() { _sessionState.value = null }
    override suspend fun clearPersistedSession() {}
    override suspend fun validateSession() = validateSessionResult
    override suspend fun saveCredentials(credentials: SavedCredentials) { savedCredentials = credentials }
    override suspend fun getSavedCredentials() = savedCredentials
    override suspend fun clearSavedCredentials() { savedCredentials = null }
    override suspend fun updateRememberCredentialsState(remember: Boolean) {}
}

// =============================================================================
// Minimal FakeBoardRepository & FakeNewsRepository
// =============================================================================

class MinimalFakeBoardRepository : BoardRepository {
    override suspend fun clearLocalCache() {}
    override suspend fun clearBoardsCache() {}
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observeBoard(account: NextcloudAccount, boardId: Int) = flowOf<com.desarrollodroide.nextcloudapps.model.deck.Board?>(null)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): com.desarrollodroide.nextcloudapps.model.deck.Board? = null
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<com.desarrollodroide.nextcloudapps.model.deck.Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(false)
    override suspend fun hasPendingOperations() = false
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Board>(NotImplementedError())
    override suspend fun hasCachedBoards() = false
    override suspend fun getPendingCreateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingUpdateBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun getPendingDeleteBoards() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>()
    override suspend fun replacePendingBoard(oldId: Int, newBoard: com.desarrollodroide.nextcloudapps.model.deck.Board) {}
    override suspend fun markBoardAsSynced(boardId: Int) {}
    override suspend fun undoPendingBoardDelete(boardId: Int) {}
    override suspend fun deletePendingBoard(boardId: Int) {}
    override suspend fun getPendingCreateBoardsCount() = 0
    override suspend fun getPendingUpdateBoardsCount() = 0
    override suspend fun getPendingDeleteBoardsCount() = 0
    override fun observePendingCreateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingUpdateBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override fun observePendingDeleteBoards() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Board>())
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, userName: String) = Result.success(Unit)
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int) = Result.success(Unit)
    override suspend fun updateBoardPermissions(account: NextcloudAccount, boardId: Int, aclId: Int, canEdit: Boolean, canShare: Boolean, canManage: Boolean) = Result.success(Unit)
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String) = Result.success(Unit)
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = Result.failure<com.desarrollodroide.nextcloudapps.model.deck.Label>(NotImplementedError())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.success(Unit)
    override suspend fun getPendingCreateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: com.desarrollodroide.nextcloudapps.model.deck.Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    override fun observePendingCreateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Label>())
    override suspend fun getBoardActivity(boardId: Int) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
    override suspend fun getCardActivity(cardId: Int) = Result.success(emptyList<com.desarrollodroide.nextcloudapps.model.deck.Activity>())
}

// =============================================================================
// FakeBookmarksSyncManager
// =============================================================================

class FakeBookmarksSyncManager : BookmarksSyncManagerContract {
    var pushCalls = 0
    override var lastPushErrors: List<String> = emptyList()
    var fullSyncCalls = 0
    val pendingCount = MutableStateFlow(0)

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        pushCalls++
        return Result.success(0)
    }

    override suspend fun pullUpdates(account: NextcloudAccount): Result<Unit> = Result.success(Unit)

    override suspend fun performFullSync(account: NextcloudAccount): Result<Unit> {
        fullSyncCalls++
        return Result.success(Unit)
    }

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = pendingCount
}

class MinimalFakeNewsRepository : NewsRepository {
    override suspend fun clearLocalCache() {}
    override suspend fun getFolders(account: NextcloudAccount) = Result.success(emptyList<NewsFolder>())
    override suspend fun createFolder(account: NextcloudAccount, name: String) = Result.failure<NewsFolder>(NotImplementedError())
    override suspend fun deleteFolder(account: NextcloudAccount, folderId: Long) = Result.success(Unit)
    override suspend fun renameFolder(account: NextcloudAccount, folderId: Long, name: String) = Result.success(Unit)
    override suspend fun markFolderRead(account: NextcloudAccount, folderId: Long, newestItemId: Long) = Result.success(Unit)
    override suspend fun getFeeds(account: NextcloudAccount) = Result.success(emptyList<NewsFeed>())
    override suspend fun createFeed(account: NextcloudAccount, url: String, folderId: Long?) = Result.failure<NewsFeed>(NotImplementedError())
    override suspend fun deleteFeed(account: NextcloudAccount, feedId: Long) = Result.success(Unit)
    override suspend fun moveFeed(account: NextcloudAccount, feedId: Long, folderId: Long?) = Result.success(Unit)
    override suspend fun renameFeed(account: NextcloudAccount, feedId: Long, feedTitle: String) = Result.success(Unit)
    override suspend fun markFeedRead(account: NextcloudAccount, feedId: Long, newestItemId: Long) = Result.success(Unit)
    override suspend fun getItems(account: NextcloudAccount, batchSize: Int, offset: Long, type: NewsItemType, id: Long, getRead: Boolean, oldestFirst: Boolean) = Result.success(emptyList<NewsItem>())
    override suspend fun getUnreadItems(account: NextcloudAccount) = Result.success(emptyList<NewsItem>())
    override suspend fun getStarredItems(account: NextcloudAccount) = Result.success(emptyList<NewsItem>())
    override suspend fun getUpdatedItems(account: NextcloudAccount, lastModified: Long, type: NewsItemType, id: Long) = Result.success(emptyList<NewsItem>())
    override suspend fun markItemRead(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnread(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsRead(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnread(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markItemStarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markItemUnstarred(account: NextcloudAccount, itemId: Long) = Result.success(Unit)
    override suspend fun markMultipleItemsStarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markMultipleItemsUnstarred(account: NextcloudAccount, itemIds: List<Long>) = Result.success(Unit)
    override suspend fun markAllItemsRead(account: NextcloudAccount, newestItemId: Long) = Result.success(Unit)
    override suspend fun markItemsRead(account: NextcloudAccount, itemIds: List<Long>): Result<Unit> =
        Result.success(Unit)
    override suspend fun getFullItem(account: NextcloudAccount, itemId: Long) = null
    override suspend fun getVersion(account: NextcloudAccount) = Result.success("15.3.0")
    override suspend fun getStatus(account: NextcloudAccount) = Result.success(NewsStatus("15.3.0", NewsWarnings(false, false)))
    override fun observeFolders(account: NextcloudAccount) = flowOf(emptyList<NewsFolder>())
    override fun observeFeeds(account: NextcloudAccount) = flowOf(emptyList<NewsFeed>())
    override fun observeItems(account: NextcloudAccount, type: NewsItemType, id: Long) = flowOf(emptyList<NewsItem>())
    override fun observeUnreadItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredItems(account: NextcloudAccount) = flowOf(emptyList<NewsItem>())
    override fun observeStarredCount(account: NextcloudAccount) = flowOf(0)
    override suspend fun performInitialSync(account: NextcloudAccount, onProgress: ((itemsSynced: Int) -> Unit)?) = Result.success(Unit)
    override suspend fun syncItems(account: NextcloudAccount, lastModified: Long) = Result.success(Unit)
}
