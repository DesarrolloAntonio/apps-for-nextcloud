package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import kotlinx.coroutines.CompletableDeferred
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageSharesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageTagsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.SyncPendingBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest {

    private lateinit var bookmarksRepo: FakeBookmarksRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: MinimalFakeNewsRepository
    private lateinit var syncManager: FakeBookmarksSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        bookmarksRepo = FakeBookmarksRepository()
        authRepo = FakeAuthRepository()
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = MinimalFakeNewsRepository()
        syncManager = FakeBookmarksSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(withAccount: Boolean = true): BookmarksViewModel {
        if (withAccount) {
            authRepo.currentSession = testAccount()
        }
        return BookmarksViewModel(
            getBookmarksUseCase = GetBookmarksUseCase(bookmarksRepo),
            manageBookmarksUseCase = ManageBookmarksUseCase(bookmarksRepo),
            manageFoldersUseCase = ManageFoldersUseCase(bookmarksRepo),
            manageTagsUseCase = ManageTagsUseCase(bookmarksRepo),
            manageSharesUseCase = ManageSharesUseCase(bookmarksRepo),
            syncPendingBookmarksUseCase = SyncPendingBookmarksUseCase(syncManager),
            sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo, clearWebViewCookies = {})
        )
    }

    // MARK: - Search debounce

    @Test
    fun `rapid typing debounces into the same load count as a single query`() = runTest {
        // Baseline: one finished query in isolation.
        val vmSingle = createViewModel()
        advanceUntilIdle()
        val baseSingle = bookmarksRepo.getBookmarksCalls.size
        vmSingle.updateSearchQuery("kotlin")
        advanceUntilIdle()
        val deltaSingle = bookmarksRepo.getBookmarksCalls.size - baseSingle

        // Rapid typing: three keystrokes within the debounce window must
        // collapse into exactly the same number of loads as one query.
        val vmTyping = createViewModel()
        advanceUntilIdle()
        val baseTyping = bookmarksRepo.getBookmarksCalls.size
        vmTyping.updateSearchQuery("ko")
        vmTyping.updateSearchQuery("kot")
        vmTyping.updateSearchQuery("kotl")
        advanceUntilIdle()
        val deltaTyping = bookmarksRepo.getBookmarksCalls.size - baseTyping

        assertEquals(deltaSingle, deltaTyping)
    }

    @Test
    fun `clearing the search re-derives the full list locally without a network fetch`() = runTest {
        // Room-SOT: search is a LOCAL projection over the cached set now — no debounce, no network.
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 1, title = "Kotlin guide"),
            testBookmark(id = 2, title = "Android docs")
        )
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Narrowing the query filters the cached set instantly.
        viewModel.updateSearchQuery("kotlin")
        assertEquals(listOf(1), viewModel.uiState.value.bookmarks.map { it.id })
        val callsAfterSearch = bookmarksRepo.getBookmarksCalls.size

        // Clearing restores the whole cached set immediately and hits no network.
        viewModel.updateSearchQuery("")
        assertEquals(listOf(1, 2), viewModel.uiState.value.bookmarks.map { it.id })
        assertEquals(callsAfterSearch, bookmarksRepo.getBookmarksCalls.size)
    }

    // MARK: - Init behavior

    @Test
    fun `saving the edit dialog sends only the fields the user changed`() = runTest {
        // The dialog returns all its fields. The description was not touched, so it must not be
        // sent: the server may have a newer one written from the web.
        val viewModel = createViewModel()
        val original = testBookmark(id = 7, title = "Old", description = "the one from when it was opened")

        viewModel.updateBookmark(
            original, title = "New", description = "the one from when it was opened", tags = original.tags, url = original.url
        )

        val request = bookmarksRepo.updateBookmarkCalls.last().third
        assertEquals("New", request.title)
        assertNull(request.description)
        assertNull(request.url)
        assertNull(request.tags)
    }

    @Test
    fun `a field the user did change is sent`() = runTest {
        // Counterpart: what was changed must be sent.
        val viewModel = createViewModel()
        val original = testBookmark(id = 7, title = "T", description = "old")

        viewModel.updateBookmark(original, title = "T", description = "new", tags = original.tags, url = original.url)

        assertEquals("new", bookmarksRepo.updateBookmarkCalls.last().third.description)
    }

    @Test
    fun `init with valid session loads bookmarks`() = runTest {
        // Room is the SOT now: the list is derived from the Room observer, not the network fetch.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1), testBookmark(id = 2))

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.bookmarks.size)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `init without session shows error`() = runTest {
        val viewModel = createViewModel(withAccount = false)

        assertEquals("No active session found", viewModel.uiState.value.error)
    }

    @Test
    fun `init loads folders and tags`() = runTest {
        bookmarksRepo.getFolderHierarchyResult = Result.success(
            listOf(testFolder(id = 1, title = "Folder1"))
        )
        bookmarksRepo.getTagsResult = Result.success(listOf("kotlin", "android"))

        val viewModel = createViewModel()

        assertEquals(1, viewModel.uiState.value.folders.size)
        assertEquals(2, viewModel.uiState.value.tags.size)
    }

    @Test
    fun `loadBookmarkCounts pages through all bookmarks for accurate sidebar counts`() = runTest {
        // 200 in page 0 (full page → keep paging) + 30 in page 1 (short → stop) = 230.
        // A single capped fetch (limit=500) would have undercounted once past the cap;
        // here we just assert the boundary is crossed and everything is summed.
        bookmarksRepo.getBookmarksPages = listOf(
            (1..200).map { testBookmark(id = it, tags = listOf("work"), folders = listOf(7)) },
            (201..230).map { testBookmark(id = it, tags = listOf("work"), folders = listOf(7)) }
        )

        val viewModel = createViewModel()
        viewModel.refreshBookmarks()

        assertEquals(230, viewModel.uiState.value.totalBookmarkCount)
        assertEquals(230, viewModel.uiState.value.tagCounts["work"])
        assertEquals(230, viewModel.uiState.value.folderCounts[7])
    }

    // MARK: - loadBookmarks

    @Test
    fun `loadBookmarks with failure sets error`() = runTest {
        val viewModel = createViewModel()
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("Network error"))

        viewModel.loadBookmarks()

        assertEquals("Network error", viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `refreshBookmarks reloads bookmarks`() = runTest {
        val viewModel = createViewModel()
        // The refresh writes the network result into Room; here we model that by seeding the Room
        // cache the observer reads from (the list is Room-driven now, not the fetch's return value).
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 5))

        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.bookmarks.size)
        assertEquals(5, viewModel.uiState.value.bookmarks.first().id)
    }

    // MARK: - createBookmark

    @Test
    fun `createBookmark calls repository and reloads`() = runTest {
        bookmarksRepo.createBookmarkResult = Result.success(testBookmark())
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark()))
        val viewModel = createViewModel()

        viewModel.createBookmark("https://new.com", "New Bookmark")

        assertTrue(bookmarksRepo.createBookmarkCalls.contains("https://new.com"))
    }

    @Test
    fun `creating a bookmark inside a folder created offline saves it in that folder`() = runTest {
        // Folders created offline carry a NEGATIVE temporary id, and `folderIdOverride < 0` used to
        // be read as "root": the bookmark ended up outside the folder.
        val viewModel = createViewModel()

        viewModel.createBookmark("https://new.com", "New", folderId = -1_388_430_905)

        assertEquals(listOf(listOf(-1_388_430_905)), bookmarksRepo.createBookmarkFolders)
    }

    @Test
    fun `creating a bookmark with -1 still goes to the root`() = runTest {
        val viewModel = createViewModel()

        viewModel.createBookmark("https://new.com", "New", folderId = -1)

        assertEquals(listOf(emptyList()), bookmarksRepo.createBookmarkFolders)
    }

    @Test
    fun `createBookmark with failure shows snackbar instead of banner error`() = runTest {
        // The Trash refactor changed failure reporting for `createBookmark`
        // from a full-screen error banner (`uiState.error`) to a snackbar
        // (`uiState.snackbarMessage`) so the list stays visible and the user
        // can retry without losing context.
        bookmarksRepo.createBookmarkResult = Result.failure(RuntimeException("Failed"))
        val viewModel = createViewModel()

        viewModel.createBookmark("https://fail.com", "Fail")

        val snack = viewModel.uiState.value.snackbarMessage ?: ""
        assertTrue(snack.contains("Failed"), "Expected snackbar to mention the failure, got: '$snack'")
    }

    // MARK: - deleteBookmark

    @Test
    fun `deleteBookmark calls repository`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success(emptyList())
        val viewModel = createViewModel()

        viewModel.deleteBookmark(42)

        assertTrue(bookmarksRepo.deleteBookmarkCalls.contains(42))
    }

    @Test
    fun `a rejected delete is told without covering the list`() = runTest {
        bookmarksRepo.deleteBookmarkResult = Result.failure(RuntimeException("Delete failed"))
        val viewModel = createViewModel()

        viewModel.deleteBookmark(1)

        assertTrue(viewModel.uiState.value.snackbarMessage?.contains("Delete failed") == true)
        assertNull(viewModel.uiState.value.error)
    }

    // MARK: - updateSearchQuery

    @Test
    fun `updateSearchQuery sets query in state`() = runTest {
        val viewModel = createViewModel()

        viewModel.updateSearchQuery("kotlin")

        assertEquals("kotlin", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun `updateSearchQuery with empty string clears and reloads`() = runTest {
        val viewModel = createViewModel()
        viewModel.updateSearchQuery("test")

        viewModel.updateSearchQuery("")

        assertEquals("", viewModel.uiState.value.searchQuery)
    }

    // MARK: - toggleTag

    @Test
    fun `toggleTag adds tag to selection`() = runTest {
        val viewModel = createViewModel()

        viewModel.toggleTag("kotlin")

        assertTrue(viewModel.uiState.value.selectedTags.contains("kotlin"))
    }

    @Test
    fun `toggleTag removes already selected tag`() = runTest {
        val viewModel = createViewModel()
        viewModel.toggleTag("kotlin")

        viewModel.toggleTag("kotlin")

        assertFalse(viewModel.uiState.value.selectedTags.contains("kotlin"))
    }

    // MARK: - selectTag

    @Test
    fun `selectTag replaces the selection instead of accumulating it`() = runTest {
        // The sidebar row used to call toggleTag and navigate, so entering several tags in a row left
        // ALL of them on, filtering at the same time. Entering a tag is like entering a folder: one at
        // a time.
        val viewModel = createViewModel()
        viewModel.selectTag("kotlin")

        viewModel.selectTag("compose")

        assertEquals(setOf("compose"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `toggleTag still accumulates since the chips are multi-select`() = runTest {
        // Negative counterpart of the previous one: if `selectTag` had been implemented by changing
        // `toggleTag`, the chips inside the list could no longer filter by two tags and this test
        // catches it.
        val viewModel = createViewModel()

        viewModel.toggleTag("kotlin")
        viewModel.toggleTag("compose")

        assertEquals(setOf("kotlin", "compose"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `selectTag leaves the folder you were in`() = runTest {
        // Entering through a tag is not being inside any folder; if it were not cleared, the filter
        // would stay scoped to the previous folder and the tag would look empty.
        val viewModel = createViewModel()

        viewModel.selectTag("kotlin")

        assertNull(viewModel.uiState.value.selectedFolder)
        assertTrue(viewModel.uiState.value.folderStack.isEmpty())
    }

    @Test
    fun `selectTag goes back to the ALL filter as entering a folder does`() = runTest {
        // `navigateToFolder` sets `activeFilter = ALL` and `selectTag` did not. Tapping a tag from
        // "Trash" left the filter on with the tag on top — the deleted ones with that tag — and on iOS
        // it was not even visible, because the chips are only drawn with ALL.
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)

        viewModel.selectTag("kotlin")

        assertEquals(BookmarkFilter.ALL, viewModel.uiState.value.activeFilter)
        assertEquals(setOf("kotlin"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `searching also filters in the filters that come from the network`() = runTest {
        // The search box IS VISIBLE in Trash / Duplicated / Broken links / Shared with you, but typing
        // in it did nothing: `applyBookmarksFilter` discards itself for those filters and nobody
        // else touched the list. A visible control that does not respond (seen typing inside *Trash*
        // with ~40 items in front).
        bookmarksRepo.deletedBookmarksResult = Result.success(
            listOf(
                testBookmark(id = 1, title = "TRASH_E2E_4359978"),
                testBookmark(id = 2, title = "Something else")
            )
        )
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.bookmarks.size)

        viewModel.updateSearchQuery("E2E_43")
        advanceUntilIdle()

        assertEquals(
            listOf("TRASH_E2E_4359978"),
            viewModel.uiState.value.bookmarks.map { it.title }
        )
    }

    @Test
    fun `clearing the term returns the whole list of the network filter`() = runTest {
        // The negative counterpart: without it, "it filters" would also pass with code that kept the
        // trimmed list forever.
        bookmarksRepo.deletedBookmarksResult = Result.success(
            listOf(
                testBookmark(id = 1, title = "TRASH_E2E_4359978"),
                testBookmark(id = 2, title = "Something else")
            )
        )
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()
        viewModel.updateSearchQuery("E2E_43")
        advanceUntilIdle()

        viewModel.updateSearchQuery("")
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.bookmarks.size)
    }

    // MARK: - navigateToFolder / navigateToRoot
    //
    // The old `selectFolder(folder)` / `selectFolder(null)` API was replaced
    // during the Trash refactor by the explicit navigation helpers
    // `navigateToFolder(folder)` and `navigateToRoot()`. The semantics are the
    // same: setting `uiState.selectedFolder`.

    @Test
    fun `navigateToFolder sets selected folder`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 5, title = "Selected")

        viewModel.navigateToFolder(folder)

        assertEquals(5, viewModel.uiState.value.selectedFolder?.id)
    }

    @Test
    fun `navigateToRoot clears selected folder`() = runTest {
        val viewModel = createViewModel()
        viewModel.navigateToFolder(testFolder())

        viewModel.navigateToRoot()

        assertNull(viewModel.uiState.value.selectedFolder)
    }

    // `toggleShowArchived` / `toggleShowUnavailable` were removed during the
    // Trash refactor — the "show archived" and "show unavailable" concepts
    // are now exposed as BookmarkFilter values instead (see selectFilter
    // coverage below).

    // MARK: - changeSortBy / changeViewMode

    @Test
    fun `changeSortBy updates sort order`() = runTest {
        val viewModel = createViewModel()

        viewModel.changeSortBy(BookmarkSortBy.TITLE)

        assertEquals(BookmarkSortBy.TITLE, viewModel.uiState.value.sortBy)
    }

    @Test
    fun `changeViewMode updates view mode`() = runTest {
        val viewModel = createViewModel()

        viewModel.changeViewMode(BookmarkViewMode.LIST)

        assertEquals(BookmarkViewMode.LIST, viewModel.uiState.value.viewMode)
    }

    // MARK: - clickBookmark

    @Test
    fun `clickBookmark increments local click count`() = runTest {
        val bookmark = testBookmark(id = 1, clickcount = 5)
        bookmarksRepo.observeBookmarksResult = listOf(bookmark)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.clickBookmark(bookmark)

        val updated = viewModel.uiState.value.bookmarks.find { it.id == 1 }
        assertEquals(6, updated?.clickcount)
        assertTrue(bookmarksRepo.clickBookmarkCalls.contains(bookmark.url))
    }

    // ========================================================================
    // Trash — restore / permanent delete / empty trash
    // ========================================================================
    //
    // These tests cover the Trash behaviour:
    //   - restore and permanent-delete call the repository with the right args
    //   - permanent-delete retries across parent folders when the first call
    //     fails (multi-folder bookmarks)
    //   - emptyTrash delegates to a single bulk server call
    //   - post-action refresh is debounced (tested via scheduleTrashRefresh
    //     coalescing)

    @Test
    fun `restoreBookmark uses first parent folder id`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 42, folders = listOf(7, 9))

        viewModel.restoreBookmark(trashed)

        assertEquals(1, bookmarksRepo.restoreBookmarkCalls.size)
        assertEquals(7 to 42, bookmarksRepo.restoreBookmarkCalls.single())
    }

    @Test
    fun `restoreBookmark with no parent folders falls back to root`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 42, folders = emptyList())

        viewModel.restoreBookmark(trashed)

        assertEquals(-1 to 42, bookmarksRepo.restoreBookmarkCalls.single())
    }

    @Test
    fun `permanentlyDeleteBookmark iterates every parent folder then root`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        // All three candidates (3, 5, -1) should be tried in order when none
        // fail; with the default Fake (all succeed) only the first call is
        // issued because the helper short-circuits on success.
        assertEquals(1, bookmarksRepo.permanentDeleteBookmarkCalls.size)
        assertEquals(3 to 11, bookmarksRepo.permanentDeleteBookmarkCalls.first())
    }

    @Test
    fun `permanentlyDeleteBookmark falls through to next folder on failure`() = runTest {
        val viewModel = createViewModel()
        // Folder 3 rejects; folder 5 accepts. The VM must try 3 first then 5
        // and stop there — it should NOT also call -1.
        bookmarksRepo.permanentDeleteBookmarkFailFor = setOf(3)
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        assertEquals(
            listOf(3 to 11, 5 to 11),
            bookmarksRepo.permanentDeleteBookmarkCalls
        )
    }

    @Test
    fun `permanentlyDeleteBookmark falls back to root when every folder fails`() = runTest {
        val viewModel = createViewModel()
        // Folders 3 and 5 reject, only root (-1) accepts.
        bookmarksRepo.permanentDeleteBookmarkFailFor = setOf(3, 5)
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        assertEquals(
            listOf(3 to 11, 5 to 11, -1 to 11),
            bookmarksRepo.permanentDeleteBookmarkCalls
        )
    }

    @Test
    fun `restoreTrashedFolder calls repository with folder id`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 88, title = "Deleted Folder")

        viewModel.restoreTrashedFolder(folder)

        assertEquals(listOf(88), bookmarksRepo.restoreFolderCalls)
    }

    @Test
    fun `permanentlyDeleteFolder calls repository with folder id`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 99)

        viewModel.permanentlyDeleteFolder(folder)

        assertEquals(listOf(99), bookmarksRepo.permanentDeleteFolderCalls)
    }

    @Test
    fun `emptyTrash delegates to the server and never iterates over what the UI has loaded`() = runTest {
        // This test used to assert the opposite — that emptyTrash deleted whatever was in
        // uiState.bookmarks — which enshrined the bug: those fields could contain LIVE items. Now it
        // is a single bulk call (`DELETE /folder/deleted`, like the web client), so the client does
        // not even pick the target.
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 500, folders = listOf(9)) // LIVE: visible in the list, NOT in the trash
        )

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.emptyTrash()
        advanceUntilIdle()

        assertEquals(1, bookmarksRepo.emptyTrashCalls)
        assertTrue(
            bookmarksRepo.permanentDeleteBookmarkCalls.isEmpty(),
            "emptyTrash went back to deleting item by item from the UI state"
        )
        assertTrue(
            bookmarksRepo.permanentDeleteFolderCalls.isEmpty(),
            "emptyTrash went back to deleting folders item by item from the UI state"
        )
    }

    @Test
    fun `a push the server rejected is told to the user - not just logged`() = runTest {
        // The real case: a subfolder created inside a folder SHARED by another user. The API answers
        // 400 "Could not find parent folder", the retry will never work, and it used to leave only a
        // logger.e: the user had a folder that only existed on their phone.
        syncManager.lastPushErrors = listOf("Couldn't create the folder \"X\" on the server: 400")

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(
            "Couldn't create the folder \"X\" on the server: 400",
            viewModel.uiState.value.snackbarMessage
        )
    }

    @Test
    fun `the sidebar tree keeps refreshing after navigating into a folder`() = runTest {
        // Inside a folder, `loadFolders()` only wrote `folders` when rootId was -1, so the tree stayed
        // frozen and the "Move to folder" picker — which reads that field — only offered "Root
        // folder".
        val root = testFolder(id = 1, title = "Root")
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(root))

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(listOf(1), viewModel.uiState.value.folders.map { it.id })

        viewModel.navigateToFolder(root)
        advanceUntilIdle()

        // The tree stays available while INSIDE a folder: it is what the picker needs.
        assertEquals(listOf(1), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `a folder created offline shows up in the tree without waiting for the network`() = runTest {
        // The other half: the optimistic write the repository does in Room has to reach the screen.
        // The tree used to be repopulated only by asking the network, so offline the success snackbar
        // appeared and the sidebar did not change.
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.folders.isEmpty())

        // What the repository does when creating a folder offline: write to Room.
        bookmarksRepo.foldersFlow.value = listOf(testFolder(id = 9, title = "Offline"))
        advanceUntilIdle()

        assertEquals(listOf(9), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `loadFolders does not overwrite the trashed-folder list while the TRASH filter is active`() = runTest {
        // The exact mechanism of the data loss:
        // `currentFolderChildren` is an overloaded field (under TRASH = deleted folders,
        // under SHARED_WITH_YOU = shared ones, otherwise = live hierarchy). scheduleTrashRefresh
        // called loadDeletedFolders() and THEN loadFolders(), which put the LIVE folders into that
        // same field. From then on, any destructive action on the trash screen pointed at folders
        // that were never deleted.
        val trashedFolder = testFolder(id = 77)
        val liveFolder = testFolder(id = 3)
        bookmarksRepo.deletedFoldersResult = Result.success(listOf(trashedFolder))
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(liveFolder))

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()
        assertEquals(listOf(77), viewModel.uiState.value.currentFolderChildren.map { it.id })

        // This is what scheduleTrashRefresh(refreshFolders = true) does after deleting a folder.
        viewModel.loadFolders()
        advanceUntilIdle()

        assertEquals(
            listOf(77),
            viewModel.uiState.value.currentFolderChildren.map { it.id },
            "loadFolders put the LIVE hierarchy into the trash list"
        )
        // The live sidebar tree must have been refreshed.
        assertEquals(listOf(3), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `emptyTrash surfaces the error and refreshes when the server rejects it`() = runTest {
        bookmarksRepo.emptyTrashResult = Result.failure(RuntimeException("offline"))

        val viewModel = createViewModel()
        advanceUntilIdle()
        val loadsBefore = bookmarksRepo.getBookmarksCalls.size

        viewModel.emptyTrash()
        advanceUntilIdle()

        assertEquals(1, bookmarksRepo.emptyTrashCalls)
        // The failure cannot go silent: it used to be counted in `failed` and "Trash emptied" was
        // shown anyway, which is how a half-done deletion passed as a success.
        assertTrue(
            viewModel.uiState.value.snackbarMessage?.contains("Failed to empty trash") == true,
            "the emptyTrash failure did not reach the user: ${viewModel.uiState.value.snackbarMessage}"
        )
        // And it refreshes anyway, to reflect what really remained in the trash.
        assertTrue(bookmarksRepo.getBookmarksCalls.size > loadsBefore)
    }

    @Test
    fun `offline the emptyTrash notice is not overwritten by the reload one`() = runTest {
        // In airplane mode "Empty trash" failed and the user saw "Couldn't sync — showing saved
        // bookmarks", because the reload launched after the failure finishes AFTER (the network is
        // slow) and its snackbar replaced the emptying one.
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark()))
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark())   // what is in Room
        val viewModel = createViewModel()
        advanceUntilIdle()

        bookmarksRepo.emptyTrashResult = Result.failure(RuntimeException("offline"))
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("offline"))
        bookmarksRepo.folderHash = "other"            // so the reload really goes to the network
        val network = CompletableDeferred<Unit>()
        bookmarksRepo.getBookmarksGate = network

        viewModel.emptyTrash()
        network.complete(Unit)                        // the reload answers late
        advanceUntilIdle()

        assertTrue(
            viewModel.uiState.value.snackbarMessage?.contains("Failed to empty trash") == true,
            "the emptying notice was lost: ${viewModel.uiState.value.snackbarMessage}"
        )
    }

    // ========================================================================
    // Offline-first wiring
    // ========================================================================

    @Test
    fun `loadBookmarks on failure falls back to the Room cache`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        // Simulate an offline cache hit (e.g. an optimistic offline create) with a dead network.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 99, title = "Cached"))
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("offline"))

        viewModel.loadBookmarks()
        advanceUntilIdle()

        assertEquals(listOf(99), viewModel.uiState.value.bookmarks.map { it.id })
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `refreshBookmarks drains pending offline changes via sync push`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = syncManager.pushCalls

        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertTrue(syncManager.pushCalls > before)
    }

    @Test
    fun `pending sync count is mirrored into ui state`() = runTest {
        syncManager.pendingCount.value = 3

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.pendingSyncCount)
    }

    @Test
    fun `loadBookmarkCounts falls back to Room cache when network fails`() = runTest {
        // Network paging fails (offline); the sidebar counts must still reflect the local cache
        // (which includes optimistic offline edits) instead of going stale.
        bookmarksRepo.getBookmarksResult = Result.failure(RuntimeException("offline"))
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 1, tags = listOf("work"), folders = listOf(7)),
            testBookmark(id = 2, tags = listOf("work"), folders = listOf(7))
        )

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.totalBookmarkCount)
        assertEquals(2, viewModel.uiState.value.tagCounts["work"])
        assertEquals(2, viewModel.uiState.value.folderCounts[7])
    }

    // MARK: - "Move to folder" really moves

    @Test
    fun `moving a bookmark changes its folders in one update and does not detach it`() = runTest {
        // Removing it from the source left it in the server's trash.
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 7, folders = listOf(2, 3)), targetFolderId = 9)
        advanceUntilIdle()

        assertEquals(listOf(9), bookmarksRepo.updateBookmarkCalls.single().third.folders)
        assertTrue(bookmarksRepo.removeBookmarkFromFolderCalls.isEmpty(), "removing from a folder sends it to the trash")
        assertTrue(bookmarksRepo.addBookmarkToFolderCalls.isEmpty())
    }

    @Test
    fun `moveBookmarkToFolder removes the bookmark from its source folders`() = runTest {
        // It used to only call addBookmarkToFolder: in Bookmarks a bookmark can be in several
        // folders, so it stayed in the source too and the UI said "Bookmark moved".
        // Fallback path: the folders PUT fails.
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("no"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        val bookmark = testBookmark(id = 7, folders = listOf(2, 3))

        viewModel.moveBookmarkToFolder(bookmark, targetFolderId = 9)
        advanceUntilIdle()

        assertEquals(listOf(9 to 7), bookmarksRepo.addBookmarkToFolderCalls)
        assertEquals(
            listOf(2 to 7, 3 to 7),
            bookmarksRepo.removeBookmarkFromFolderCalls,
            "it was not removed from the source: the bookmark ends up duplicated"
        )
    }

    @Test
    fun `moveBookmarkToFolder from root removes the root link too`() = runTest {
        // Without folders, the source is the root (-1); if it is not removed, it still shows in "No folder".
        // Fallback path: the folders PUT fails.
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("no"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 8, folders = emptyList()), targetFolderId = 4)
        advanceUntilIdle()

        assertEquals(listOf(-1 to 8), bookmarksRepo.removeBookmarkFromFolderCalls)
    }

    @Test
    fun `moveBookmarkToFolder does not remove the target folder itself`() = runTest {
        // Fallback path: the folders PUT fails.
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("no"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 9, folders = listOf(5)), targetFolderId = 5)
        advanceUntilIdle()

        assertTrue(
            bookmarksRepo.removeBookmarkFromFolderCalls.isEmpty(),
            "it was removed from the target folder: the bookmark would disappear"
        )
    }

    // MARK: - Do not prune on an incomplete paged fetch

    @Test
    fun `an incomplete paged sync does not prune and does not seal the hash`() = runTest {
        // 50 FULL pages = the cap ran out without reaching the end. Pruning with that list would
        // delete from Room everything beyond it, and sealing the hash would make the next start skip
        // the download: the loss would be frozen.
        bookmarksRepo.getBookmarksPages = (0 until 50).map { page ->
            (1..200).map { testBookmark(id = page * 200 + it) }
        }

        val viewModel = createViewModel()
        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertTrue(
            bookmarksRepo.prunedServerIds.isEmpty(),
            "Room was pruned with an incomplete traversal"
        )
        assertTrue(
            bookmarksRepo.setPersistedRootHashCalls.isEmpty(),
            "the hash was sealed with an incomplete traversal: the loss would not recover by itself"
        )
    }

    @Test
    fun `a complete paged sync does prune`() = runTest {
        // Short page = the end was reached; pruning is correct here.
        bookmarksRepo.getBookmarksPages = listOf((1..10).map { testBookmark(id = it) })

        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = bookmarksRepo.prunedServerIds.size

        viewModel.refreshBookmarks()
        advanceUntilIdle()

        assertEquals(before + 1, bookmarksRepo.prunedServerIds.size)
    }

    @Test
    fun `what is created while the pages are downloading is not pruned`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1), testBookmark(id = 2))
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark(id = 1)))
        val network = CompletableDeferred<Unit>()
        bookmarksRepo.getBookmarksGate = network
        createViewModel()

        bookmarksRepo.observeBookmarksResult += testBookmark(id = 900)
        network.complete(Unit)
        advanceUntilIdle()

        // 2 is gone from the server; 900 is not in the list because it did not exist yet.
        assertEquals(listOf(1, 900), bookmarksRepo.prunedServerIds.single())
    }

    // ── Each view only writes in itself ──

    @Test
    fun `the trash that answers late does not end up in another view`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1))
        bookmarksRepo.deletedBookmarksResult = Result.success(listOf(testBookmark(id = 66)))
        bookmarksRepo.deletedFoldersResult = Result.success(listOf(testFolder(id = 77)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        val network = CompletableDeferred<Unit>()
        bookmarksRepo.trashGate = network

        viewModel.selectFilter(BookmarkFilter.TRASH)
        viewModel.navigateToFolder(testFolder(id = 3))
        viewModel.navigateToRoot()
        network.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(1), viewModel.uiState.value.bookmarks.map { it.id })
        assertTrue(viewModel.uiState.value.currentFolderChildren.isEmpty())
        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `leaving the trash right after restoring does not bring its folders along`() = runTest {
        bookmarksRepo.deletedFoldersResult = Result.success(listOf(testFolder(id = 77)))
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)
        advanceUntilIdle()

        viewModel.restoreTrashedFolder(testFolder(id = 77))
        viewModel.navigateToRoot()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.currentFolderChildren.isEmpty())
    }

    @Test
    fun `the whole account keeps syncing while a server view is open`() = runTest {
        val network = CompletableDeferred<Unit>()
        bookmarksRepo.getBookmarksGate = network
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark(id = 1)))
        val viewModel = createViewModel()

        viewModel.selectFilter(BookmarkFilter.TRASH)
        network.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, bookmarksRepo.setPersistedRootHashCalls.size)
        assertTrue(viewModel.uiState.value.bookmarks.isEmpty())
    }

    @Test
    fun `a view that fails after leaving it says nothing`() = runTest {
        bookmarksRepo.deletedBookmarksResult = Result.failure(RuntimeException("offline"))
        val network = CompletableDeferred<Unit>()
        bookmarksRepo.trashGate = network
        val viewModel = createViewModel()

        viewModel.selectFilter(BookmarkFilter.TRASH)
        viewModel.navigateToRoot()
        network.complete(Unit)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `the end of the account sync does not turn off the loader of a server view`() = runTest {
        val account = CompletableDeferred<Unit>()
        bookmarksRepo.getBookmarksGate = account
        bookmarksRepo.trashGate = CompletableDeferred()
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)

        account.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `going to the root leaves the search and the tags behind`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1, title = "One"), testBookmark(id = 2, title = "Two"))
        val viewModel = createViewModel()
        viewModel.toggleTag("kotlin")
        viewModel.updateSearchQuery("one")

        viewModel.navigateToRoot()

        assertEquals("", viewModel.uiState.value.searchQuery)
        assertTrue(viewModel.uiState.value.selectedTags.isEmpty())
        assertEquals(2, viewModel.uiState.value.bookmarks.size)
    }

    @Test
    fun `a folder shows its subfolders without network`() = runTest {
        val child = testFolder(id = 4, parentFolder = 3)
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 3, children = listOf(child)))
        bookmarksRepo.getFolderHierarchyResult = Result.failure(RuntimeException("offline"))

        viewModel.navigateToFolder(testFolder(id = 3))
        advanceUntilIdle()

        assertEquals(listOf(4), viewModel.uiState.value.currentFolderChildren.map { it.id })
    }

    @Test
    fun `sorting also works in the views of the server that offer it`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark(id = 1, title = "B"), testBookmark(id = 2, title = "A")))
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.UNTAGGED)
        advanceUntilIdle()

        viewModel.changeSortBy(BookmarkSortBy.TITLE)

        assertEquals(listOf(2, 1), viewModel.uiState.value.bookmarks.map { it.id })
    }

    // ── Deleting where you are ──

    @Test
    fun `deleting the open folder or one above it goes to the root`() = runTest {
        val grandchild = testFolder(id = 5, parentFolder = 4)
        val child = testFolder(id = 4, parentFolder = 3, children = listOf(grandchild))
        val tree = testFolder(id = 3, children = listOf(child))
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(tree)
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(tree))

        for (deleted in listOf(grandchild, tree)) {
            viewModel.jumpToFolder(grandchild)
            viewModel.deleteFolder(deleted)
            assertNull(viewModel.uiState.value.selectedFolder, "it stayed inside after deleting ${deleted.id}")
        }
        viewModel.jumpToFolder(grandchild)
        viewModel.toggleFolderSelection(4)
        viewModel.deleteSelectedFolders()
        assertNull(viewModel.uiState.value.selectedFolder)
    }

    @Test
    fun `deleting another folder leaves you where you are`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 3), testFolder(id = 8))
        viewModel.jumpToFolder(testFolder(id = 3))

        viewModel.deleteFolder(testFolder(id = 8))

        assertEquals(3, viewModel.uiState.value.selectedFolder?.id)
    }

    @Test
    fun `a new folder goes to the root when the open one is read-only`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.jumpToFolder(testFolder(id = 7, userId = "another"))
        viewModel.createFolder("New")
        viewModel.jumpToFolder(testFolder(id = 3))
        viewModel.createFolder("New")

        assertEquals(listOf(-1, 3), bookmarksRepo.createFolderParents)
    }

    @Test
    fun `moving several bookmarks does not leave copies in the trash either`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1, folders = listOf(2)), testBookmark(id = 5, folders = listOf(2)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(5)

        viewModel.moveSelectedToFolder(9)
        advanceUntilIdle()

        assertEquals(listOf(1, 5), bookmarksRepo.updateBookmarkCalls.map { it.second })
        assertTrue(bookmarksRepo.removeBookmarkFromFolderCalls.isEmpty())
        assertEquals("2 bookmarks moved", viewModel.uiState.value.snackbarMessage)
    }

    // ── Foreign folders must not enter a batch ──

    /** Seeds the folder tree the ViewModel sees and waits for it to arrive. */
    private suspend fun givenFolders(vararg folders: Folder) {
        bookmarksRepo.foldersFlow.value = folders.toList()
    }

    @Test
    fun `an own folder can be selected`() = runTest {
        // The positive counterpart: without it, a test that only checks the block would pass even if
        // toggleFolderSelection did nothing at all.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1, userId = null), testFolder(id = 2, userId = "testuser"))
        advanceUntilIdle()

        viewModel.toggleFolderSelection(1)
        viewModel.toggleFolderSelection(2)
        advanceUntilIdle()

        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedFolders)
        assertTrue(viewModel.uiState.value.isFolderSelectionMode)
    }

    @Test
    fun `a folder from another user does not enter the selection`() = runTest {
        // Shared WITH YOU: the server rejects deleting or moving it, so it cannot go in the batch. It
        // used to be selectable anyway and the deletion half-failed.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        viewModel.toggleFolderSelection(7)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
        assertFalse(viewModel.uiState.value.isFolderSelectionMode)
    }

    @Test
    fun `neither does a foreign subfolder`() = runTest {
        // Children can also be selected from the tree, so the check has to go down through
        // `children`.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(
            testFolder(id = 1, userId = null, children = listOf(testFolder(id = 9, userId = "otrousuario")))
        )
        advanceUntilIdle()

        viewModel.toggleFolderSelection(9)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
    }

    // ── canWrite: being the owner is not the only way to be able to touch a folder ──

    /**
     * A user reported it: a subfolder shared with them only offered *Details*. The app decided
     * "you are not the owner => read-only" by comparing names, and never asked the server. But
     * Nextcloud shares each folder with its own `canWrite`, and the web lets you rename, move and
     * delete inside a folder shared with write access.
     */
    @Test
    fun `a foreign folder WITH canWrite can be managed`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = true))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        assertEquals(setOf(7), viewModel.uiState.value.writableSharedFolders)

        viewModel.toggleFolderSelection(7)
        advanceUntilIdle()

        assertEquals(setOf(7), viewModel.uiState.value.selectedFolders)
    }

    /**
     * The negative counterpart. Without it, "can be managed" would pass even if the permission were
     * granted to everything shared, which is the other extreme of the same failure.
     */
    @Test
    fun `a foreign folder WITHOUT canWrite stays read-only`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = false))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.writableSharedFolders.isEmpty())

        viewModel.toggleFolderSelection(7)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
    }

    /**
     * The permission is granted on the ROOT of the shared subtree, so the children have to inherit
     * it. Without this the user could touch the shared folder but not what is inside, which is
     * exactly what they came to do.
     */
    @Test
    fun `the child of a folder shared with write access can also be managed`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = true))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(
            testFolder(
                id = 7,
                userId = "otrousuario",
                children = listOf(testFolder(id = 9, parentFolder = 7, userId = "otrousuario"))
            )
        )
        advanceUntilIdle()

        // Everybody who offers a destination reads it from here, so the ones inside have to be in it.
        assertEquals(setOf(7, 9), viewModel.uiState.value.writableSharedFolders)
        viewModel.toggleFolderSelection(9)
        advanceUntilIdle()

        assertEquals(setOf(9), viewModel.uiState.value.selectedFolders)
    }

    /** A share of ANOTHER participant does not give me permission. */
    @Test
    fun `another participant's canWrite does not grant me permission`() = runTest {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "alguien-mas", canWrite = true))
        )
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, userId = "otrousuario"))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.writableSharedFolders.isEmpty())
    }

    @Test
    fun `deselecting always works`() = runTest {
        // Removing something from the selection can never fail: if a foreign one slipped in some
        // other way, the user has to be able to take it out.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1, userId = null))
        advanceUntilIdle()

        viewModel.toggleFolderSelection(1)
        advanceUntilIdle()
        assertEquals(setOf(1), viewModel.uiState.value.selectedFolders)

        viewModel.toggleFolderSelection(1)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.selectedFolders.isEmpty())
        assertFalse(viewModel.uiState.value.isFolderSelectionMode)
    }

    // ── A half-done batch cannot be announced as a success ──

    @Test
    fun `a batch deletion that half-fails says so`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1), testFolder(id = 2), testFolder(id = 3))
        advanceUntilIdle()
        bookmarksRepo.deleteFolderFailsFor += 3

        listOf(1, 2, 3).forEach { viewModel.toggleFolderSelection(it) }
        advanceUntilIdle()
        viewModel.deleteSelectedFolders()
        advanceUntilIdle()

        val msg = viewModel.uiState.value.snackbarMessage
        assertNotNull(msg)
        assertTrue(msg.contains("2 deleted"), "it should say how many were deleted: $msg")
        assertTrue(msg.contains("1 failed"), "and above all how many were NOT: $msg")
    }

    @Test
    fun `if all go well the message stays the usual one`() = runTest {
        // The positive counterpart: the good path must not start talking about failures.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 1), testFolder(id = 2))
        advanceUntilIdle()

        listOf(1, 2).forEach { viewModel.toggleFolderSelection(it) }
        advanceUntilIdle()
        viewModel.deleteSelectedFolders()
        advanceUntilIdle()

        val msg = viewModel.uiState.value.snackbarMessage
        assertNotNull(msg)
        assertEquals("2 folders deleted", msg)
        assertFalse(msg.contains("failed"))
    }

    // ── If the list is cut, it says so ──

    @Test
    fun `with more than 100 archived it warns there are more`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success((1..250).map { testBookmark(id = it) })
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(BookmarkFilter.ARCHIVED)
        advanceUntilIdle()

        assertEquals(101, bookmarksRepo.lastRequestedLimit, "one extra must be requested to know")
        assertEquals(100, viewModel.uiState.value.bookmarks.size)
        val msg = viewModel.uiState.value.snackbarMessage
        assertNotNull(msg)
        assertTrue(msg.contains("there are more"), "the cut must not be silent: $msg")
    }

    @Test
    fun `if everything fits there is no warning`() = runTest {
        // Counterpart: the normal case must not start emitting warnings.
        bookmarksRepo.getBookmarksResult = Result.success((1..12).map { testBookmark(id = it) })
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(BookmarkFilter.ARCHIVED)
        advanceUntilIdle()

        assertEquals(12, viewModel.uiState.value.bookmarks.size)
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    // MARK: - Multi-selection when navigating

    @Test
    fun `changing folder clears a bulk selection`() = runTest {
        // On a tablet: with two bookmarks selected in one folder and then opening another, the bar
        // kept saying "2 selected" over a list where they are not visible, and moving or deleting in
        // bulk would have acted on those of the previous folder.
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(2)
        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedBookmarks)

        viewModel.navigateToFolder(testFolder(id = 7, title = "Other"))
        advanceUntilIdle()

        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "the selection belongs to the previous view")
        assertFalse(viewModel.uiState.value.isBulkMode, "and the selection bar has to go with it")
    }

    @Test
    fun `changing filter - tag or going to root also clears it`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleBookmarkSelection(1)
        viewModel.selectFilter(BookmarkFilter.ARCHIVED)
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "when changing filter")

        viewModel.toggleBookmarkSelection(1)
        viewModel.selectTag("kotlin")
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "when picking a tag")

        viewModel.toggleBookmarkSelection(1)
        viewModel.navigateToRoot()
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.selectedBookmarks, "when going back to the root")
    }

    @Test
    fun `selecting two in the same view keeps both`() = runTest {
        // Counterpart: without it, a fix that cleared the selection on every emission would pass too
        // and nothing could be selected.
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(2)
        advanceUntilIdle()

        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedBookmarks)
        assertTrue(viewModel.uiState.value.isBulkMode)
    }
}
