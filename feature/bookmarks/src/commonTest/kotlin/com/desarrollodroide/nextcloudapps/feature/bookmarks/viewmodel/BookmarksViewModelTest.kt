package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageTagsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModelTest {

    private lateinit var bookmarksRepo: FakeBookmarksRepository
    private lateinit var authRepo: FakeAuthRepository
    private lateinit var boardRepo: MinimalFakeBoardRepository
    private lateinit var newsRepo: MinimalFakeNewsRepository

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        bookmarksRepo = FakeBookmarksRepository()
        authRepo = FakeAuthRepository()
        boardRepo = MinimalFakeBoardRepository()
        newsRepo = MinimalFakeNewsRepository()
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
            sessionUseCase = SessionUseCase(authRepo, boardRepo, newsRepo)
        )
    }

    // MARK: - Init behavior

    @Test
    fun `init with valid session loads bookmarks`() = runTest {
        bookmarksRepo.getBookmarksResult = Result.success(
            listOf(testBookmark(id = 1), testBookmark(id = 2))
        )

        val viewModel = createViewModel()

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
        bookmarksRepo.getBookmarksResult = Result.success(listOf(testBookmark(id = 5)))

        viewModel.refreshBookmarks()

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
    fun `createBookmark with failure sets error`() = runTest {
        bookmarksRepo.createBookmarkResult = Result.failure(RuntimeException("Failed"))
        val viewModel = createViewModel()

        viewModel.createBookmark("https://fail.com", "Fail")

        assertTrue(viewModel.uiState.value.error?.contains("Failed") == true)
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
    fun `deleteBookmark with failure sets error`() = runTest {
        bookmarksRepo.deleteBookmarkResult = Result.failure(RuntimeException("Delete failed"))
        val viewModel = createViewModel()

        viewModel.deleteBookmark(1)

        assertTrue(viewModel.uiState.value.error?.contains("Delete failed") == true)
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

    // MARK: - selectFolder

    @Test
    fun `selectFolder sets selected folder`() = runTest {
        val viewModel = createViewModel()
        val folder = testFolder(id = 5, title = "Selected")

        viewModel.selectFolder(folder)

        assertEquals(5, viewModel.uiState.value.selectedFolder?.id)
    }

    @Test
    fun `selectFolder with null clears selection`() = runTest {
        val viewModel = createViewModel()
        viewModel.selectFolder(testFolder())

        viewModel.selectFolder(null)

        assertNull(viewModel.uiState.value.selectedFolder)
    }

    // MARK: - toggleShowArchived / toggleShowUnavailable

    @Test
    fun `toggleShowArchived toggles flag`() = runTest {
        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.showArchived)
        viewModel.toggleShowArchived()
        assertTrue(viewModel.uiState.value.showArchived)
        viewModel.toggleShowArchived()
        assertFalse(viewModel.uiState.value.showArchived)
    }

    @Test
    fun `toggleShowUnavailable toggles flag`() = runTest {
        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.showUnavailable)
        viewModel.toggleShowUnavailable()
        assertTrue(viewModel.uiState.value.showUnavailable)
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
    fun `clickBookmark increments local click count`() = runTest {
        val bookmark = testBookmark(id = 1, clickcount = 5)
        bookmarksRepo.getBookmarksResult = Result.success(listOf(bookmark))
        val viewModel = createViewModel()

        viewModel.clickBookmark(bookmark)

        val updated = viewModel.uiState.value.bookmarks.find { it.id == 1 }
        assertEquals(6, updated?.clickcount)
        assertTrue(bookmarksRepo.clickBookmarkCalls.contains(bookmark.url))
    }
}
