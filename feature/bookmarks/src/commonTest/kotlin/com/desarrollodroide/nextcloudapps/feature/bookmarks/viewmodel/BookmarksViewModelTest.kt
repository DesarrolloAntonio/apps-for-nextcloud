package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageSharesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageTagsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.SyncPendingBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksPlace
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.canManage
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.canOpen
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.place
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.because
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest {

    private lateinit var bookmarksRepo: FakeBookmarksRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var syncManager: FakeBookmarksSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        bookmarksRepo = FakeBookmarksRepository()
        authRepo = FakeAuthRepository()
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
            sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {})
        )
    }

    // MARK: - Search

    @Test
    fun `typing in the search does not ask the server`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = bookmarksRepo.getBookmarksCalls.size

        listOf("ko", "kot", "kotl").forEach(viewModel::updateSearchQuery)
        advanceUntilIdle()

        assertEquals(before, bookmarksRepo.getBookmarksCalls.size)
    }

    @Test
    fun `clearing the search re-derives the full list locally without a network fetch`() = runTest {
        // Search is a local filter over the cached set: no debounce, no network.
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
        // The list is derived from the Room observer, not from the network fetch.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1), testBookmark(id = 2))

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.bookmarks.size)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `init without session shows error`() = runTest {
        val viewModel = createViewModel(withAccount = false)

        assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel.uiState.value.error)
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
    fun `the sync pages through all bookmarks for accurate sidebar counts`() = runTest {
        // 200 in page 0 (full page → keep paging) + 30 in page 1 (short → stop) = 230.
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

        assertEquals(UiText.Raw("Network error"), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `an error that has been read does not come back with the next change`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.failure(Exception("No network"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(UiText.Raw("No network"), viewModel.uiState.value.error)

        viewModel.clearError()
        viewModel.updateSearchQuery("kotlin")

        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `refreshBookmarks reloads bookmarks`() = runTest {
        val viewModel = createViewModel()
        // The refresh writes the network result into Room, so here it is seeded in the cache the observer reads from.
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
        // Folders created offline carry a NEGATIVE temporary id, which must not be taken for the root.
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
        // A full-screen error would cover the list; with a snackbar the user can retry without losing context.
        bookmarksRepo.createBookmarkResult = Result.failure(RuntimeException("Failed"))
        val viewModel = createViewModel()

        viewModel.createBookmark("https://fail.com", "Fail")

        assertEquals(
            UiMessage.BOOKMARK_NOT_CREATED.because(RuntimeException("Failed")),
            viewModel.uiState.value.snackbarMessage
        )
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

        assertEquals(
            UiMessage.BOOKMARK_NOT_DELETED.because(Exception("Delete failed")),
            viewModel.uiState.value.snackbarMessage
        )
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
        // If it toggled, entering several tags in a row would leave ALL of them on, filtering at the same time.
        val viewModel = createViewModel()
        viewModel.selectTag("kotlin")

        viewModel.selectTag("compose")

        assertEquals(setOf("compose"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `toggleTag still accumulates since the chips are multi-select`() = runTest {
        // Negative counterpart: the chips inside the list have to be able to filter by two tags.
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
        viewModel.navigateToFolder(testFolder(id = 3))

        viewModel.selectTag("kotlin")

        assertNull(viewModel.uiState.value.selectedFolder)
        assertTrue(viewModel.uiState.value.folderStack.isEmpty())
    }

    @Test
    fun `selectTag goes back to the ALL filter as entering a folder does`() = runTest {
        // Otherwise, coming from "Trash", the list would be the deleted bookmarks with that tag, and on iOS the tag
        // would not even be visible: the chips are only drawn with ALL.
        val viewModel = createViewModel()
        viewModel.selectFilter(BookmarkFilter.TRASH)

        viewModel.selectTag("kotlin")

        assertEquals(BookmarkFilter.ALL, viewModel.uiState.value.activeFilter)
        assertEquals(setOf("kotlin"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `searching also filters in the filters that come from the network`() = runTest {
        // The search box is visible in Trash / Duplicated / Broken links / Shared with you too, so it has to work
        // there.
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
        // The negative counterpart: without it, the test above would also pass with code that
        // kept the trimmed list forever.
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
    fun `a visit is told to the server`() = runTest {
        val bookmark = testBookmark(id = 1, clickcount = 5)
        val viewModel = createViewModel()

        viewModel.clickBookmark(bookmark)

        assertEquals(listOf(bookmark.url), bookmarksRepo.clickBookmarkCalls)
    }

    // ========================================================================
    // Trash — restore / permanent delete / empty trash
    // ========================================================================
    //
    // These tests cover the Trash behaviour:
    // - restore and permanent-delete call the repository with the right args
    // - permanent-delete retries across parent folders when the first call fails (multi-folder bookmarks)
    // - emptyTrash delegates to a single bulk server call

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
    fun `permanentlyDeleteBookmark stops at the first folder that accepts`() = runTest {
        val viewModel = createViewModel()
        val trashed = testBookmark(id = 11, folders = listOf(3, 5))

        viewModel.permanentlyDeleteBookmark(trashed)

        // The first folder accepts, so the rest (5, -1) are not tried.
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
        // What the UI has loaded can be LIVE items, so the client must not pick the target: it is a
        // single call for the whole trash.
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
    fun `what the server refused is told also when the queue is drained from elsewhere`() = runTest {
        // As soon as there is network, the queue is drained in the background, with the list open or closed.
        syncManager.notices.value = listOf(UiText.Raw("A"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(UiText.Raw("A"), viewModel.uiState.value.snackbarMessage)

        syncManager.notices.value = listOf(UiText.Raw("B"), UiText.Raw("C"))
        advanceUntilIdle()

        assertEquals(UiText.Lines(listOf(UiText.Raw("B"), UiText.Raw("C"))), viewModel.uiState.value.snackbarMessage)
        assertTrue(syncManager.notices.value.isEmpty(), "each one is told once")
    }

    @Test
    fun `the sidebar tree keeps refreshing after navigating into a folder`() = runTest {
        // The "Move to folder" picker reads this tree. If it froze on entering a folder, the picker
        // would only offer "Root folder".
        val root = testFolder(id = 1, title = "Root")
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(root))

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(listOf(1), viewModel.uiState.value.folders.map { it.id })

        viewModel.navigateToFolder(root)
        advanceUntilIdle()

        // The tree stays available while INSIDE a folder.
        assertEquals(listOf(1), viewModel.uiState.value.folders.map { it.id })
    }

    @Test
    fun `a folder created offline shows up in the tree without waiting for the network`() = runTest {
        // The optimistic write the repository does in Room has to reach the screen. Otherwise, offline, the success
        // snackbar would appear and the sidebar would not change.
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
        // `currentFolderChildren` holds the deleted folders under TRASH, and other folders in the other
        // views. If the LIVE ones got into it here, any destructive action on the trash screen would point
        // at folders that are not deleted.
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
        // The failure cannot go silent: a half-done deletion must not pass as a success.
        assertEquals(
            UiMessage.TRASH_NOT_EMPTIED.because(RuntimeException("offline")),
            viewModel.uiState.value.snackbarMessage
        )
        // And it refreshes anyway, to reflect what really remained in the trash.
        assertTrue(bookmarksRepo.getBookmarksCalls.size > loadsBefore)
    }

    @Test
    fun `offline the emptyTrash notice is not overwritten by the reload one`() = runTest {
        // The reload launched after the failure fails too, and finishes AFTER it: its "Couldn't sync"
        // snackbar would replace this one.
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

        assertEquals(
            UiMessage.TRASH_NOT_EMPTIED.because(RuntimeException("offline")),
            viewModel.uiState.value.snackbarMessage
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
    fun `the sidebar counts come from Room when the network fails`() = runTest {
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
    fun `moving a bookmark changes its folders`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 7, folders = listOf(2, 3)), targetFolderId = 9)
        advanceUntilIdle()

        assertEquals(listOf(9), bookmarksRepo.updateBookmarkCalls.single().third.folders)
    }

    @Test
    fun `a move the server does not accept says why`() = runTest {
        bookmarksRepo.updateBookmarkResult = Result.failure(Exception("that folder no longer exists"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.moveBookmarkToFolder(testBookmark(id = 7, folders = listOf(2)), targetFolderId = 9)
        advanceUntilIdle()

        assertEquals(
            UiMessage.BOOKMARK_NOT_MOVED.because(Exception("that folder no longer exists")),
            viewModel.uiState.value.snackbarMessage
        )
    }

    // MARK: - Do not prune on an incomplete paged fetch

    @Test
    fun `an incomplete paged sync does not prune and does not seal the hash`() = runTest {
        // 50 FULL pages = the cap runs out without reaching the end. Pruning with that list would delete from Room
        // everything beyond it, and sealing the hash would make the next start skip the download.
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

    @Test
    fun `an unchanged account is not downloaded again unless what is here is something else`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1))
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark(id = 1)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.refreshBookmarks()
        advanceUntilIdle()
        assertEquals(1, bookmarksRepo.getBookmarksCalls.size)

        // One that waits to be uploaded says nothing about the server.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1), testBookmark(id = -5))
        viewModel.refreshBookmarks()
        advanceUntilIdle()
        assertEquals(1, bookmarksRepo.getBookmarksCalls.size)

        // Added here and deleted on the web: the server is as it was in the last download.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1), testBookmark(id = 900))
        viewModel.refreshBookmarks()
        advanceUntilIdle()
        assertEquals(2, bookmarksRepo.getBookmarksCalls.size)
        assertEquals(listOf(1), bookmarksRepo.prunedServerIds.last())
    }

    @Test
    fun `what changes while the pages are downloading is looked for again`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark(id = 1)))
        val network = CompletableDeferred<Unit>()
        bookmarksRepo.getBookmarksGate = network
        createViewModel()
        advanceUntilIdle()

        bookmarksRepo.folderHash = "other"
        network.complete(Unit)
        advanceUntilIdle()

        assertTrue(bookmarksRepo.setPersistedRootHashCalls.isEmpty())
    }

    @Test
    fun `the pages are asked for in an order that an edit does not change`() = runTest {
        // By date of change, one edited meanwhile would jump to a page already read, and would be taken for deleted.
        createViewModel()
        advanceUntilIdle()
        assertEquals(listOf("added"), bookmarksRepo.getBookmarksCalls)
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
    fun `several bookmarks can be moved at once`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1, folders = listOf(2)), testBookmark(id = 5, folders = listOf(2)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(5)

        viewModel.moveSelectedToFolder(9)
        advanceUntilIdle()

        assertEquals(listOf(1, 5), bookmarksRepo.updateBookmarkCalls.map { it.second })
        assertEquals(UiMessage.BOOKMARKS_MOVED.count(2), viewModel.uiState.value.snackbarMessage)
    }

    // ── The open folder follows its own ──

    @Test
    fun `renaming the open folder or the one above it changes the title and the way up`() = runTest {
        val child = testFolder(id = 4, title = "Child", parentFolder = 3)
        val parent = testFolder(id = 3, title = "Parent", children = listOf(child))
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(parent)
        viewModel.navigateToFolder(parent)
        viewModel.navigateToFolder(child)

        givenFolders(parent.copy(title = "New parent", children = listOf(child.copy(title = "New child"))))

        assertEquals("New child", viewModel.uiState.value.selectedFolder?.title)
        assertEquals(listOf("New parent"), viewModel.uiState.value.folderStack.map { it.title })
    }

    @Test
    fun `a folder created offline stays open with its bookmarks when the server gives it its id`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1, folders = listOf(-5)))
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 8), testFolder(id = -5, title = "New"))
        viewModel.jumpToFolder(testFolder(id = -5, title = "New"))
        assertEquals(listOf(1), viewModel.uiState.value.bookmarks.map { it.id })

        // In this order: the folder first and then what is in it.
        givenFolders(testFolder(id = 8), testFolder(id = 42, title = "New"))
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 1, folders = listOf(42)))
        advanceUntilIdle()

        assertEquals(42, viewModel.uiState.value.selectedFolder?.id)
        assertEquals(listOf(1), viewModel.uiState.value.bookmarks.map { it.id })
    }

    @Test
    fun `so does one inside another one that was not on the server either`() = runTest {
        val child = testFolder(id = -5, title = "Child", parentFolder = -4)
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = -4, title = "Parent", children = listOf(child)))
        viewModel.jumpToFolder(child)

        val uploaded = testFolder(id = 42, title = "Child", parentFolder = 40)
        givenFolders(testFolder(id = 40, title = "Parent", children = listOf(uploaded)))

        assertEquals(uploaded, viewModel.uiState.value.selectedFolder)
    }

    @Test
    fun `an open folder that is gone is not taken for another one with its name`() = runTest {
        // The server did not accept it, and there was already one called the same.
        val viewModel = createViewModel()
        advanceUntilIdle()
        givenFolders(testFolder(id = 7, title = "New"), testFolder(id = -5, title = "New"))
        viewModel.jumpToFolder(testFolder(id = -5, title = "New"))
        givenFolders(testFolder(id = 7, title = "New"))
        assertEquals(-5, viewModel.uiState.value.selectedFolder?.id)

        // One of the server that is no longer there has been deleted: a new one is another one.
        givenFolders(testFolder(id = 7, title = "New"))
        viewModel.jumpToFolder(testFolder(id = 7, title = "New"))
        givenFolders(testFolder(id = 9, title = "New"))
        assertEquals(7, viewModel.uiState.value.selectedFolder?.id)
    }

    // ── Back to where the user was ──

    @Test
    fun `after the system kills the app the open folder is opened again with the way up`() = runTest {
        bookmarksRepo.observeBookmarksResult =
            listOf(testBookmark(id = 1, folders = listOf(4)), testBookmark(id = 2, folders = listOf(-1)))
        val child = testFolder(id = 4, parentFolder = 3)
        val parent = testFolder(id = 3, children = listOf(child))
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(parent))
        val killed = createViewModel()
        killed.selectFilter(BookmarkFilter.SHARED_WITH_YOU)
        killed.navigateToFolder(parent)
        killed.navigateToFolder(child)
        val place = killed.uiState.value.place

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canOpen(place))
        viewModel.restorePlace(place)

        assertEquals(place, viewModel.uiState.value.place)
        assertEquals(listOf(1), viewModel.uiState.value.bookmarks.map { it.id })
        assertTrue(viewModel.navigateUp())
        assertEquals(3, viewModel.uiState.value.selectedFolder?.id)
        assertTrue(viewModel.navigateUp())
        assertEquals(BookmarkFilter.SHARED_WITH_YOU, viewModel.uiState.value.activeFilter)
    }

    @Test
    fun `a filter and a tag are also opened again`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.restorePlace(BookmarksPlace(filter = BookmarkFilter.TRASH))
        assertEquals(BookmarkFilter.TRASH, viewModel.uiState.value.activeFilter)
        assertNull(viewModel.uiState.value.folderEntryFilter, "there is no folder to leave")

        viewModel.navigateToRoot()
        viewModel.restorePlace(BookmarksPlace(tags = setOf("kotlin")))
        assertEquals(setOf("kotlin"), viewModel.uiState.value.selectedTags)
    }

    @Test
    fun `a folder that is no longer there leaves you in what is left of the way`() = runTest {
        bookmarksRepo.getFolderHierarchyResult = Result.success(listOf(testFolder(id = 3)))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.restorePlace(BookmarksPlace(folderIds = listOf(3, 4)))
        assertEquals(listOf(3), viewModel.uiState.value.place.folderIds)

        viewModel.navigateToRoot()
        viewModel.restorePlace(BookmarksPlace(filter = BookmarkFilter.SHARED_WITH_YOU, folderIds = listOf(4)))
        assertEquals(BookmarksPlace(filter = BookmarkFilter.SHARED_WITH_YOU), viewModel.uiState.value.place)
    }

    @Test
    fun `whoever is already somewhere stays there`() = runTest {
        // Turning the phone restores the screen too, with the ViewModel alive.
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.selectFilter(BookmarkFilter.RECENT)

        viewModel.restorePlace(BookmarksPlace(filter = BookmarkFilter.TRASH))

        assertEquals(BookmarkFilter.RECENT, viewModel.uiState.value.activeFilter)
    }

    @Test
    fun `a folder is not looked for until there are folders`() {
        val account = BookmarksUiState(currentUserId = "alice")
        val folder = BookmarksPlace(folderIds = listOf(3))

        assertFalse(BookmarksUiState().canOpen(BookmarksPlace()))
        assertTrue(account.canOpen(BookmarksPlace(filter = BookmarkFilter.TRASH)))
        assertFalse(account.canOpen(folder))
        assertTrue(account.copy(folders = listOf(testFolder(id = 8))).canOpen(folder))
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
        // Shared WITH YOU and read-only: the server rejects deleting or moving it, and the batch would half-fail.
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

    /** The shares of a folder closed while they were on their way were drawn, and could be removed, in the next one. */
    @Test
    fun `the shares of the previous folder do not show up in the one that is open`() = runTest {
        val shareOf8 = testShare(folderId = 8, participant = "marta", canWrite = false)
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "otrousuario", canWrite = true)),
            8 to listOf(shareOf8)
        )
        val slowAnswer = CompletableDeferred<Unit>()
        bookmarksRepo.folderSharesGate[7] = slowAnswer
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.showShareFolder(testFolder(id = 7))
        viewModel.dismissShareFolder()
        viewModel.showShareFolder(testFolder(id = 8))
        slowAnswer.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(shareOf8), viewModel.uiState.value.folderShares)
        assertFalse(viewModel.uiState.value.isLoadingShares)
    }

    // ── canWrite: being the owner is not the only way to be able to touch a folder ──

    /**
     * Nextcloud shares each folder with its own `canWrite`, and the web lets you rename, move and delete inside a
     * folder shared with write access. Comparing the owner's name is not enough.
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

    /** The server says `testuser`, whatever they sign in with. */
    private val signedInWithEmail = testAccount(username = "test@example.com")

    private fun givenOneFolderOfMineAndOneSharedWithMe() {
        bookmarksRepo.sharedWithMeFoldersResult = Result.success(listOf(testFolder(id = 7, userId = "otrousuario")))
        bookmarksRepo.folderSharesById = mapOf(
            7 to listOf(testShare(folderId = 7, participant = "testuser", canWrite = true))
        )
        bookmarksRepo.getFolderHierarchyResult =
            Result.success(listOf(testFolder(id = 1, userId = "testuser"), testFolder(id = 7, userId = "otrousuario")))
    }

    private fun BookmarksViewModel.canManage() =
        uiState.value.folders.filter { uiState.value.canManage(it) }.map { it.id }

    @Test
    fun `whoever signs in with their email can change their folders and the ones shared with them`() = runTest {
        givenOneFolderOfMineAndOneSharedWithMe()
        authRepo.currentSession = signedInWithEmail.copy(userId = "testuser")
        val viewModel = createViewModel(withAccount = false)
        advanceUntilIdle()

        assertEquals(listOf(1, 7), viewModel.canManage())
    }

    @Test
    fun `a session that learns who the user is unlocks their folders without downloading anything`() = runTest {
        givenOneFolderOfMineAndOneSharedWithMe()
        authRepo.currentSession = signedInWithEmail
        authRepo.saveSession(signedInWithEmail)
        val viewModel = createViewModel(withAccount = false)
        advanceUntilIdle()
        assertEquals(emptyList(), viewModel.canManage())
        val downloads = bookmarksRepo.getBookmarksCalls.size

        authRepo.saveSession(signedInWithEmail.copy(userId = "testuser"))
        advanceUntilIdle()

        assertEquals(listOf(1, 7), viewModel.canManage())
        assertEquals(downloads, bookmarksRepo.getBookmarksCalls.size)
    }

    @Test
    fun `another account that signs in is not taken for the one of this screen`() = runTest {
        authRepo.saveSession(testAccount())
        val viewModel = createViewModel()
        advanceUntilIdle()

        authRepo.saveSession(testAccount(id = "another", username = "bob"))
        advanceUntilIdle()

        assertEquals("testuser", viewModel.uiState.value.currentUserId)
    }

    /**
     * It is one request per shared folder, as soon as the module opens: with fifty of them at once, a small server
     * runs out of processes and stops answering everything else.
     */
    @Test
    fun `the permissions of many shared folders are not asked for all at once`() = runTest {
        val ids = 1..50
        val answers = ids.associateWith { CompletableDeferred<Unit>() }
        bookmarksRepo.sharedWithMeFoldersResult =
            Result.success(ids.map { testFolder(id = it, userId = "otrousuario") })
        bookmarksRepo.folderSharesById =
            ids.associateWith { listOf(testShare(folderId = it, participant = "testuser", canWrite = true)) }
        bookmarksRepo.folderSharesGate.putAll(answers)
        val viewModel = createViewModel()
        givenFolders(*ids.map { testFolder(id = it, userId = "otrousuario") }.toTypedArray())
        advanceUntilIdle()

        // What has already been answered can be used without waiting for the rest.
        answers.getValue(1).complete(Unit)
        advanceUntilIdle()
        assertEquals(setOf(1), viewModel.uiState.value.writableSharedFolders)

        answers.values.forEach { it.complete(Unit) }
        advanceUntilIdle()

        assertEquals(ids.toSet(), viewModel.uiState.value.writableSharedFolders)
        assertEquals(3, bookmarksRepo.maxFolderSharesInFlight)
    }

    /**
     * The negative counterpart. Without it, "can be managed" would pass even if the permission
     * were granted to everything shared.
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

        // How many were deleted and, above all, how many were NOT, with the reason of the last one.
        val message = assertIs<UiText.Of>(viewModel.uiState.value.snackbarMessage)
        assertEquals(UiMessage.WITH_REASON, message.message)
        assertEquals(UiMessage.SOME_NOT_DELETED.text(2, 1), message.args.first())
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

        assertEquals(UiMessage.FOLDERS_DELETED.count(2), viewModel.uiState.value.snackbarMessage)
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
        assertEquals(UiMessage.SHOWING_FIRST_BOOKMARKS.text(100), viewModel.uiState.value.snackbarMessage)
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
        // On a tablet: with two bookmarks selected in one folder and then opening another, the bar would keep saying "2
        // selected" over a list where they are not visible, and moving or deleting in bulk would act on them.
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
        // Counterpart: without it, clearing the selection on every emission would pass too and nothing could be
        // selected.
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleBookmarkSelection(1)
        viewModel.toggleBookmarkSelection(2)
        advanceUntilIdle()

        assertEquals(setOf(1, 2), viewModel.uiState.value.selectedBookmarks)
        assertTrue(viewModel.uiState.value.isBulkMode)
    }
}
