package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.news.GetNewsItemsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFeedsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.ManageNewsItemsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.NewsPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.news.SyncNewsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class NewsViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var newsRepo: FakeNewsRepository
    private lateinit var prefsRepo: FakeNewsPreferencesRepository
    private lateinit var syncManager: FakeNewsSyncManager

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        newsRepo = FakeNewsRepository()
        prefsRepo = FakeNewsPreferencesRepository()
        syncManager = FakeNewsSyncManager()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /**
     * Creates a ViewModel with all use case dependencies wired to fakes.
     * By default, no session is set — call setupSession() before creating ViewModel
     * for tests that need an active account.
     */
    private fun createViewModel(): NewsViewModel {
        val sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList(), clearWebViewCookies = {})
        val getNewsItemsUseCase = GetNewsItemsUseCase(newsRepo)
        val manageNewsItemsUseCase = ManageNewsItemsUseCase(newsRepo)
        val manageNewsFeedsUseCase = ManageNewsFeedsUseCase(newsRepo)
        val manageNewsFoldersUseCase = ManageNewsFoldersUseCase(newsRepo)
        val syncNewsUseCase = SyncNewsUseCase(newsRepo)
        val newsPreferencesUseCase = NewsPreferencesUseCase(prefsRepo)

        return NewsViewModel(
            getNewsItemsUseCase = getNewsItemsUseCase,
            manageNewsItemsUseCase = manageNewsItemsUseCase,
            manageNewsFeedsUseCase = manageNewsFeedsUseCase,
            manageNewsFoldersUseCase = manageNewsFoldersUseCase,
            syncNewsUseCase = syncNewsUseCase,
            sessionUseCase = sessionUseCase,
            newsPreferencesUseCase = newsPreferencesUseCase,
            newsSyncManager = syncManager
        )
    }

    /**
     * Sets up a valid session and pre-populates feeds to avoid
     * triggering the initial sync path (which is a separate concern).
     */
    private fun setupSession() {
        val account = testAccount()
        authRepo.currentSession = account
        // Pre-populate feeds so init doesn't trigger performInitialSync
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, title = "Feed 1"))
    }

    // MARK: - Init

    @Test
    fun `init with no session sets error`() = runTest {
        authRepo.currentSession = null

        val viewModel = createViewModel()

        assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `init with valid session loads data and completes`() = runTest {
        setupSession()

        val viewModel = createViewModel()

        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.feeds.isNotEmpty())
    }

    @Test
    fun `init with valid session and sync failure still shows cached data`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, title = "Cached Feed"))
        syncManager.fullSyncResult = Result.failure(Exception("Network error"))

        val viewModel = createViewModel()

        // Even if sync fails, cached data should be visible
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(1, viewModel.uiState.value.feeds.size)
        // But saying so, or yesterday's articles would pass for today's.
        assertEquals(UiMessage.SHOWING_SAVED_ARTICLES.text(), viewModel.uiState.value.notice)
    }

    @Test
    fun `with nothing stored a sync that fails says why`() = runTest {
        authRepo.currentSession = testAccount()
        syncManager.fullSyncResult = Result.failure(Exception("Network error"))

        val viewModel = createViewModel()

        assertEquals(failed(UiMessage.NEWS_NOT_SYNCED, "Network error"), viewModel.uiState.value.error)
    }

    @Test
    fun `coming back without a connection says that the articles are the saved ones until a sync works`() = runTest {
        setupSession()
        prefsRepo.setRefreshOnOpen(true)
        val viewModel = createViewModel()
        assertNull(viewModel.uiState.value.notice)

        syncManager.fullSyncResult = Result.failure(Exception("Network error"))
        viewModel.onAction(NewsUiAction.OnScreenResumed)
        assertTrue(viewModel.uiState.value.showingSavedArticles)

        syncManager.fullSyncResult = Result.success(Unit)
        viewModel.onAction(NewsUiAction.OnScreenResumed)
        assertNull(viewModel.uiState.value.notice)
    }

    // MARK: - SelectFeed

    @Test
    fun `selectFeed updates selectedFeed and clears folder`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val feed = testNewsFeed(id = 1, title = "Feed 1")
        viewModel.onAction(NewsUiAction.SelectFeed(feed))

        assertEquals(feed, viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedFolder)
        assertNull(viewModel.uiState.value.selectedItem)
    }

    // MARK: - SelectFolder

    @Test
    fun `selectFolder updates selectedFolder and clears feed`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val folder = testNewsFolder(id = 1, name = "My Folder")
        viewModel.onAction(NewsUiAction.SelectFolder(folder))

        assertEquals(folder, viewModel.uiState.value.selectedFolder)
        assertNull(viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedItem)
    }

    // MARK: - SelectItem

    @Test
    fun `selectItem sets selectedItem`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, title = "Article", unread = true)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        assertEquals(item, viewModel.uiState.value.selectedItem)
    }

    @Test
    fun `the open article keeps its full body when a global list re-emits its cut row`() = runTest {
        // From Starred, Unread, All or a search the lists carry a truncated body. The open article is completed with
        // the full one, which the next emission of the list must not overwrite.
        setupSession()
        val full = testNewsItem(id = 10, unread = false, starred = true, body = "x".repeat(2_000))
        val truncated = full.copy(body = "x".repeat(500))
        newsRepo.fullItems[10] = full
        newsRepo.itemsFlow.value = listOf(truncated)
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))
        viewModel.onAction(NewsUiAction.SelectItem(truncated))
        advanceUntilIdle()

        newsRepo.itemsFlow.value = listOf(truncated.copy(starred = false)) // e.g. remove the star

        advanceUntilIdle()
        val opened = viewModel.uiState.value.selectedItem
        assertEquals(2_000, opened?.body?.length)
        // The pair: what does change in the list (read, star) must keep arriving.
        assertFalse(opened!!.starred)
    }

    @Test
    fun `selectItem marks unread item as read`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, unread = true)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        // markReadOnOpen defaults to true → should have called markItemRead
        // (through toggleItemRead with isCurrentlyRead=false)
        assertTrue(newsRepo.markItemReadCalls.contains(10L))
    }

    @Test
    fun `selectItem does not mark read when markReadOnOpen is disabled`() = runTest {
        setupSession()
        prefsRepo.setMarkReadOnOpen(false)
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, unread = true)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        // Selection still happens, but the read state must not change
        assertEquals(item, viewModel.uiState.value.selectedItem)
        assertFalse(newsRepo.markItemReadCalls.contains(10L))
    }

    @Test
    fun `selectItem does not mark already read item`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val item = testNewsItem(id = 10, unread = false)
        viewModel.onAction(NewsUiAction.SelectItem(item))

        // Should NOT have called markItemRead
        assertFalse(newsRepo.markItemReadCalls.contains(10L))
    }

    // MARK: - ToggleItemRead

    @Test
    fun `toggleItemRead with unread item calls markItemRead`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 5, isCurrentlyRead = false))

        assertTrue(newsRepo.markItemReadCalls.contains(5L))
    }

    @Test
    fun `toggleItemRead with read item calls markItemUnread`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 5, isCurrentlyRead = true))

        assertTrue(newsRepo.markItemUnreadCalls.contains(5L))
    }

    @Test
    fun `toggleItemRead failure sets error`() = runTest {
        setupSession()
        newsRepo.markItemReadResult = Result.failure(Exception("Network error"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 5, isCurrentlyRead = false))

        assertEquals(failed(UiMessage.ARTICLE_NOT_UPDATED, "Network error"), viewModel.uiState.value.error)
    }

    // MARK: - ToggleItemStarred

    @Test
    fun `toggleItemStarred with unstarred item calls markItemStarred`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 5, isCurrentlyStarred = false))

        assertTrue(newsRepo.markItemStarredCalls.contains(5L))
    }

    @Test
    fun `toggleItemStarred with starred item calls markItemUnstarred`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 5, isCurrentlyStarred = true))

        assertTrue(newsRepo.markItemUnstarredCalls.contains(5L))
    }

    @Test
    fun `starring the open article updates it even if Room does not re-emit it`() = runTest {
        // From Unread the open article leaves the query when marked read: the star can only reach
        // `selectedItem` from the toggle itself.
        setupSession()
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.SelectItem(testNewsItem(id = 7, unread = false, starred = false)))

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = false))
        assertTrue(viewModel.uiState.value.selectedItem!!.starred)

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = true))
        assertFalse(viewModel.uiState.value.selectedItem!!.starred)
        assertTrue(newsRepo.markItemUnstarredCalls.contains(7L))
    }

    @Test
    fun `a star or read change is pushed to the server shortly after - in one batch`() = runTest {
        // Otherwise the web and the other devices would not see the star until the next sync.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = syncManager.pushPendingCalls.size

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = false))
        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 8, isCurrentlyRead = false))
        viewModel.onAction(NewsUiAction.ToggleItemRead(itemId = 9, isCurrentlyRead = false))
        advanceUntilIdle()

        assertEquals(before + 1, syncManager.pushPendingCalls.size, "one upload for the whole burst")
    }

    @Test
    fun `nothing is pushed before the batching delay has passed`() = runTest {
        // The pair: without waiting, every article read while scrolling down would be a request.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        val before = syncManager.pushPendingCalls.size

        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 7, isCurrentlyStarred = false))
        advanceTimeBy(500)

        assertEquals(before, syncManager.pushPendingCalls.size)
    }

    @Test
    fun `toggleItemStarred adds sticky id when unstarring in starred filter`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        // Set filter to STARRED
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))

        // Unstar an item (isCurrentlyStarred = true → toggle to unstarred)
        viewModel.onAction(NewsUiAction.ToggleItemStarred(itemId = 42, isCurrentlyStarred = true))

        // Item should be in sticky set so it remains visible
        assertTrue(viewModel.uiState.value.stickyStarredIds.contains(42L))
    }

    // MARK: - MarkAllRead

    @Test
    fun `markAllRead calls use case`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkAllRead(newestItemId = 100))

        assertTrue(newsRepo.markAllItemsReadCalls.contains(100L))
    }

    @Test
    fun `markAllRead triggers push pending changes`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkAllRead(newestItemId = 100))

        // Should have pushed pending changes after marking all read
        assertTrue(syncManager.pushPendingCalls.size > 0)
    }

    // MARK: - MarkFeedRead

    @Test
    fun `markFeedRead calls use case with correct parameters`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkFeedRead(feedId = 5, newestItemId = 200))

        assertTrue(newsRepo.markFeedReadCalls.contains(5L to 200L))
    }

    // MARK: - MarkFolderRead

    @Test
    fun `markFolderRead marks only that folder and never the whole account`() = runTest {
        // markAllRead cuts by id over the WHOLE account.
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkFolderRead(folderId = 7, newestItemId = 200))

        assertTrue(newsRepo.markFolderReadCalls.contains(7L to 200L))
        assertTrue(newsRepo.markAllItemsReadCalls.isEmpty())
    }

    // MARK: - MarkItemsRead

    @Test
    fun `mark read in Starred touches ONLY those articles - never the whole account`() = runTest {
        // In *Starred* (and with a search set) there is no feed or folder. `MarkAllRead` would mark the WHOLE account,
        // with no undo, while the dialog promises "every article in "Starred"".
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkItemsRead(listOf(11L, 12L, 13L)))

        assertEquals(listOf(11L, 12L, 13L), newsRepo.markedByIds)
        assertTrue(newsRepo.markAllItemsReadCalls.isEmpty(), "the whole account is not touched")
    }

    @Test
    fun `with no articles to mark nobody is called`() = runTest {
        // The negative pair: an empty list must not turn into "mark everything".
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MarkItemsRead(emptyList()))

        assertTrue(newsRepo.markedByIds.isEmpty())
        assertTrue(newsRepo.markAllItemsReadCalls.isEmpty())
    }

    // MARK: - Global ALL filter

    @Test
    fun `with the list open - the All filter shows articles`() = runTest {
        // "All" without a feed or folder is the global view, not "nothing to observe": the list cannot be empty.
        setupSession()
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10, title = "Article", unread = true))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(true))
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))

        assertTrue(viewModel.uiState.value.items.isNotEmpty(), "with the list open there are articles")
    }

    @Test
    fun `on the feeds screen - All does not load the whole account`() = runTest {
        // The negative pair: the entry screen only shows feeds, and loading every article just
        // to not draw them wastes memory.
        setupSession()
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10, title = "Article", unread = true))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(false))
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))

        assertTrue(viewModel.uiState.value.items.isEmpty())
    }

    // MARK: - Warnings

    @Test
    fun `the warning does not repeat the prefix the exception already carries`() = runTest {
        // The network layer's message already starts with "Failed to create feed".
        setupSession()
        newsRepo.createFeedResult = Result.failure(IllegalStateException("Failed to create feed: 404 Not Found"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed("https://no-existe.example.com/rss", null))

        assertEquals(
            UiMessage.WITH_REASON.text(
                UiMessage.FEED_NOT_CREATED.text(),
                UiMessage.SERVER_ANSWERED.text("404 Not Found")
            ),
            viewModel.uiState.value.error
        )
    }

    @Test
    fun `if the exception has no prefix - one is added`() = runTest {
        // The negative pair: just stripping the prefix would leave warnings without context ("404").
        setupSession()
        newsRepo.createFeedResult = Result.failure(IllegalStateException("404 Not Found"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed("https://no-existe.example.com/rss", null))

        assertEquals(failed(UiMessage.FEED_NOT_CREATED, "404 Not Found"), viewModel.uiState.value.error)
    }

    // MARK: - UpdateSearchQuery

    @Test
    fun `updateSearchQuery updates search query in state`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.UpdateSearchQuery("kotlin"))

        assertEquals("kotlin", viewModel.uiState.value.searchQuery)
    }

    // MARK: - UpdateFilter

    @Test
    fun `updateFilter updates filter and clears selection`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        // First select a feed
        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 1)))

        // Then apply filter
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))

        assertEquals(NewsFilter.UNREAD, viewModel.uiState.value.currentFilter)
        assertNull(viewModel.uiState.value.selectedFeed)
        assertNull(viewModel.uiState.value.selectedFolder)
    }

    // MARK: - CreateFeed

    @Test
    fun `the articles of a new feed are downloaded at once`() = runTest {
        // The server answers with the feed and nothing else: it would look empty until the next sync.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        val syncsBefore = syncManager.fullSyncCalls.size
        newsRepo.fetchOlderItemsCalls = 0

        viewModel.onAction(NewsUiAction.CreateFeed(url = "https://example.com/feed", folderId = null))
        advanceUntilIdle()

        assertEquals(syncsBefore + 1, syncManager.fullSyncCalls.size)
        assertTrue(syncManager.fullSyncWaitFlags.last(), "one that was running may have asked before the feed was there")
        assertEquals(1, newsRepo.fetchOlderItemsCalls, "with the first feed of all there is nothing to update from")
    }

    @Test
    fun `createFeed success does not set error`() = runTest {
        setupSession()
        newsRepo.createFeedResult = Result.success(testNewsFeed(id = 10, title = "New Feed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed(url = "https://example.com/feed", folderId = null))

        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `createFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.createFeedResult = Result.failure(Exception("Invalid feed URL"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed(url = "invalid", folderId = null))

        assertEquals(failed(UiMessage.FEED_NOT_CREATED, "Invalid feed URL"), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    // MARK: - DeleteFeed

    @Test
    fun `deleteFeed success clears selection when deleting selected feed`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val feed = testNewsFeed(id = 5)
        viewModel.onAction(NewsUiAction.SelectFeed(feed))
        assertEquals(5L, viewModel.uiState.value.selectedFeed?.id)

        viewModel.onAction(NewsUiAction.DeleteFeed(feedId = 5))

        assertNull(viewModel.uiState.value.selectedFeed)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `deleteFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.deleteFeedResult = Result.failure(Exception("Cannot delete"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.DeleteFeed(feedId = 1))

        assertEquals(failed(UiMessage.FEED_NOT_DELETED, "Cannot delete"), viewModel.uiState.value.error)
    }

    // MARK: - RenameFeed

    @Test
    fun `renameFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.renameFeedResult = Result.failure(Exception("Rename failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.RenameFeed(feedId = 1, newTitle = "New Name"))

        assertEquals(failed(UiMessage.FEED_NOT_RENAMED, "Rename failed"), viewModel.uiState.value.error)
    }

    @Test
    fun `renaming the open feed changes its title too`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        val feed = newsRepo.feedsFlow.value.single()
        viewModel.onAction(NewsUiAction.SelectFeed(feed))

        newsRepo.feedsFlow.value = listOf(feed.copy(title = "New Name", folderId = 4))

        assertEquals("New Name", viewModel.uiState.value.selectedFeed?.title)
        // Moved to another folder, the sidebar has to look for it there.
        assertEquals(4L, viewModel.uiState.value.selectedFeed?.folderId)
    }

    @Test
    fun `the open feed stays open while the list comes without it`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        val feed = newsRepo.feedsFlow.value.single()
        viewModel.onAction(NewsUiAction.SelectFeed(feed))

        newsRepo.feedsFlow.value = emptyList()

        assertEquals(feed, viewModel.uiState.value.selectedFeed)
    }

    @Test
    fun `a change in the feeds does not open any`() = runTest {
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, unreadCount = 0))
        val viewModel = createViewModel()

        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, unreadCount = 3))

        assertNull(viewModel.uiState.value.selectedFeed)
    }

    // MARK: - MoveFeed

    @Test
    fun `moveFeed sends the feed to the requested folder`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MoveFeed(feedId = 7, folderId = 3))

        assertEquals(7L to 3L, newsRepo.lastMoveFeed)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `moveFeed with null folderId moves it to the root`() = runTest {
        // The pair of the previous one: without this, "it moves" would pass even with code that ignored
        // null and left the feed where it was.
        setupSession()
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MoveFeed(feedId = 7, folderId = null))

        assertEquals(7L to null, newsRepo.lastMoveFeed)
    }

    @Test
    fun `moveFeed failure sets error`() = runTest {
        setupSession()
        newsRepo.moveFeedResult = Result.failure(Exception("Move failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.MoveFeed(feedId = 1, folderId = 2))

        assertEquals(failed(UiMessage.FEED_NOT_MOVED, "Move failed"), viewModel.uiState.value.error)
    }

    // MARK: - CreateFolder

    @Test
    fun `createFolder success does not set error`() = runTest {
        setupSession()
        newsRepo.createFolderResult = Result.success(testNewsFolder(id = 10, name = "New Folder"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFolder(name = "New Folder"))

        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `createFolder failure sets error`() = runTest {
        setupSession()
        newsRepo.createFolderResult = Result.failure(Exception("Folder exists"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFolder(name = "Duplicate"))

        assertEquals(failed(UiMessage.FOLDER_NOT_CREATED, "Folder exists"), viewModel.uiState.value.error)
    }

    // MARK: - DeleteFolder

    @Test
    fun `deleteFolder success clears selection when deleting selected folder`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val folder = testNewsFolder(id = 3)
        viewModel.onAction(NewsUiAction.SelectFolder(folder))
        assertEquals(3L, viewModel.uiState.value.selectedFolder?.id)

        viewModel.onAction(NewsUiAction.DeleteFolder(folderId = 3))

        assertNull(viewModel.uiState.value.selectedFolder)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `deleteFolder failure sets error`() = runTest {
        setupSession()
        newsRepo.deleteFolderResult = Result.failure(Exception("Cannot delete"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.DeleteFolder(folderId = 1))

        assertEquals(failed(UiMessage.FOLDER_NOT_DELETED, "Cannot delete"), viewModel.uiState.value.error)
    }

    // MARK: - RenameFolder

    @Test
    fun `renameFolder failure sets error`() = runTest {
        setupSession()
        newsRepo.renameFolderResult = Result.failure(Exception("Rename failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.RenameFolder(folderId = 1, newName = "New Name"))

        assertEquals(failed(UiMessage.FOLDER_NOT_RENAMED, "Rename failed"), viewModel.uiState.value.error)
    }

    @Test
    fun `renaming the open folder changes its title too`() = runTest {
        setupSession()
        val folder = testNewsFolder(id = 3, name = "Old Name")
        newsRepo.foldersFlow.value = listOf(folder)
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.SelectFolder(folder))

        newsRepo.foldersFlow.value = listOf(testNewsFolder(id = 1), folder.copy(name = "New Name"))
        assertEquals("New Name", viewModel.uiState.value.selectedFolder?.name)

        newsRepo.foldersFlow.value = emptyList()
        assertEquals("New Name", viewModel.uiState.value.selectedFolder?.name)
    }

    // MARK: - ClearError

    @Test
    fun `clearError clears error state`() = runTest {
        setupSession()
        newsRepo.createFeedResult = Result.failure(Exception("Some error"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.CreateFeed(url = "bad", folderId = null))
        assertNotNull(viewModel.uiState.value.error)

        viewModel.onAction(NewsUiAction.ClearError)

        assertNull(viewModel.uiState.value.error)
    }

    // MARK: - SyncPendingChanges

    @Test
    fun `syncPendingChanges success clears syncing state`() = runTest {
        setupSession()
        syncManager.pushPendingResult = Result.success(5)
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SyncPendingChanges)
        // The indicator stays visible for a minimum, so the virtual clock has to run; otherwise
        // `isSyncing` is still true when we get here.
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSyncing)
    }

    @Test
    fun `syncPendingChanges failure sets error`() = runTest {
        setupSession()
        syncManager.pushPendingResult = Result.failure(Exception("Sync failed"))
        val viewModel = createViewModel()

        viewModel.onAction(NewsUiAction.SyncPendingChanges)
        advanceUntilIdle()

        assertEquals(failed(UiMessage.NEWS_SYNC_FAILED, "Sync failed"), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isSyncing)
    }

    // MARK: - Refresh

    @Test
    fun `refresh performs full sync`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        // Clear calls from init
        syncManager.fullSyncCalls.clear()

        viewModel.onAction(NewsUiAction.Refresh)

        assertTrue(syncManager.fullSyncCalls.isNotEmpty())
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `coming back to News completes a first sync that was cut off`() = runTest {
        setupSession()
        prefsRepo.setRefreshOnOpen(true)
        val viewModel = createViewModel()
        newsRepo.fetchOlderItemsCalls = 0

        viewModel.onAction(NewsUiAction.OnScreenResumed)

        assertEquals(1, newsRepo.fetchOlderItemsCalls)
    }

    @Test
    fun `refresh with articles already stored completes a first sync that was cut`() = runTest {
        // With stored feeds the first sync does not run again: if it was cut, the older articles would never arrive.
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1))
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10))
        val viewModel = createViewModel()
        advanceUntilIdle()
        newsRepo.fetchOlderItemsCalls = 0

        viewModel.onAction(NewsUiAction.Refresh)
        advanceUntilIdle()

        assertEquals(1, newsRepo.fetchOlderItemsCalls)
    }

    @Test
    fun `refresh does not wait for the older articles`() = runTest {
        // After updating the app they are all downloaded again: with a large library, for minutes.
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1))
        newsRepo.itemsFlow.value = listOf(testNewsItem(id = 10))
        val viewModel = createViewModel()
        advanceUntilIdle()
        newsRepo.fetchOlderItemsGate = CompletableDeferred()

        viewModel.onAction(NewsUiAction.Refresh)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun `refresh failure sets error`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        // Now make sync fail
        syncManager.fullSyncResult = Result.failure(Exception("No network"))

        viewModel.onAction(NewsUiAction.Refresh)

        assertEquals(failed(UiMessage.NEWS_NOT_SYNCED, "No network"), viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    // MARK: - AutoSelectFirstUnreadFeed

    @Test
    fun `autoSelectFirstUnreadFeed selects feed with unread articles`() = runTest {
        val account = testAccount()
        authRepo.currentSession = account
        val feedWithUnread = testNewsFeed(id = 1, title = "Has Unread", unreadCount = 3)
        val feedNoUnread = testNewsFeed(id = 2, title = "All Read", unreadCount = 0)
        newsRepo.feedsFlow.value = listOf(feedNoUnread, feedWithUnread)

        val viewModel = createViewModel()
        // Init-time auto-select isn't guaranteed: the sync fold can run before
        // the Room observers deliver the first feeds emission (on devices the
        // adaptive screen retries the auto-select once loading ends). Flush the
        // observers and assert the explicit-call contract instead.
        advanceUntilIdle()

        val result = viewModel.autoSelectFirstUnreadFeed()

        assertEquals(feedWithUnread, result)
        assertEquals(feedWithUnread, viewModel.uiState.value.selectedFeed)
    }

    @Test
    fun `autoSelectFirstUnreadFeed takes the first one of the sidebar`() = runTest {
        authRepo.currentSession = testAccount()
        newsRepo.foldersFlow.value = listOf(testNewsFolder(id = 2), testNewsFolder(id = 1))
        val loose = testNewsFeed(id = 10)
        val inLastFolder = testNewsFeed(id = 11, folderId = 1)
        val read = testNewsFeed(id = 12, folderId = 2, unreadCount = 0)
        val first = testNewsFeed(id = 13, folderId = 2)
        newsRepo.feedsFlow.value = listOf(loose, inLastFolder, read, first)

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(first, viewModel.autoSelectFirstUnreadFeed())
    }

    @Test
    fun `autoSelectFirstUnreadFeed does not override existing selection`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        // Manually select a feed
        val selectedFeed = testNewsFeed(id = 99, title = "Manual Selection", unreadCount = 0)
        viewModel.onAction(NewsUiAction.SelectFeed(selectedFeed))

        // Auto-select should not override
        val result = viewModel.autoSelectFirstUnreadFeed()

        assertEquals(selectedFeed, viewModel.uiState.value.selectedFeed)
        assertEquals(selectedFeed, result)
    }

    /** The first load, with the user looking at the list of the whole account or only at the feeds. */
    private fun TestScope.firstLoad(isListOpen: Boolean): NewsViewModel {
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, unreadCount = 3))
        val answer = CompletableDeferred<Unit>()
        syncManager.fullSyncGate = answer
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(NewsUiAction.SetArticlesPaneVisible(isListOpen))

        answer.complete(Unit)
        advanceUntilIdle()
        return viewModel
    }

    @Test
    fun `the end of the first load does not take the user out of the list of the whole account`() = runTest {
        val viewModel = firstLoad(isListOpen = true)

        assertNull(viewModel.uiState.value.selectedFeed)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `with only the feeds in sight the first load opens one with something to read`() = runTest {
        assertEquals(1L, firstLoad(isListOpen = false).uiState.value.selectedFeed?.id)
    }

    // MARK: - UpdateSettings

    @Test
    fun `updateSettings updates ui state`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        val newSettings = viewModel.uiState.value.settings.copy(
            showThumbnails = false,
            dimReadArticles = false
        )
        viewModel.onAction(NewsUiAction.UpdateSettings(newSettings))

        assertFalse(viewModel.uiState.value.settings.showThumbnails)
        assertFalse(viewModel.uiState.value.settings.dimReadArticles)
    }

    // MARK: - PendingSyncCount

    @Test
    fun `pending sync count is observed from sync manager`() = runTest {
        setupSession()
        val viewModel = createViewModel()

        syncManager.pendingSyncCountFlow.value = 7

        assertEquals(7, viewModel.uiState.value.pendingSyncCount)
    }

    // MARK: - No session guard

    @Test
    fun `actions with no session do not crash`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        // These should all be no-ops without crashing
        viewModel.onAction(NewsUiAction.Refresh)
        viewModel.onAction(NewsUiAction.ToggleItemRead(1, false))
        viewModel.onAction(NewsUiAction.ToggleItemStarred(1, false))
        viewModel.onAction(NewsUiAction.MarkAllRead(1))
        viewModel.onAction(NewsUiAction.CreateFeed("url", null))
        viewModel.onAction(NewsUiAction.DeleteFeed(1))
        viewModel.onAction(NewsUiAction.CreateFolder("name"))
        viewModel.onAction(NewsUiAction.SyncPendingChanges)

        // Should not crash — just verify we get here
        assertNotNull(viewModel.uiState.value)
    }

    // ── "hide empty folders" has to survive a restart ──

    @Test
    fun `enabling hide empty folders persists it`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val settings = viewModel.uiState.value.settings
        viewModel.onAction(NewsUiAction.UpdateSettings(settings.copy(hideEmptyFolders = true)))
        advanceUntilIdle()

        assertEquals(listOf(true), prefsRepo.setHideEmptyFoldersCalls)
        assertTrue(viewModel.uiState.value.settings.hideEmptyFolders)
    }

    @Test
    fun `on start the saved value is read back`() = runTest {
        // The other half: without this, saving would be useless because on opening the app the setting would be
        // rebuilt with the default value.
        setupSession()
        prefsRepo.setHideEmptyFolders(true)

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertTrue(
            viewModel.uiState.value.settings.hideEmptyFolders,
            "the saved setting must already be on at start"
        )
    }

    // MARK: - Sync indicator

    @Test
    fun `the indicator keeps spinning while a push is in flight`() = runTest {
        // Switching feed launches a silent push; switching AGAIN launches a second one that finds the lock
        // taken and returns at once without uploading anything. It must not switch the indicator off while
        // the first one is still uploading.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        syncManager.pushGate = gate

        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 2, title = "Feed 2")))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isSyncing, "the silent push should be in flight")

        // Second feed switch midway: this one gives up and finishes quickly.
        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 3, title = "Feed 3")))
        advanceUntilIdle()
        assertTrue(
            viewModel.uiState.value.isSyncing,
            "the one that gives up must not switch the indicator off: the first is still uploading"
        )

        // The gate opens: now the remaining push finishes and the indicator switches off.
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(
            viewModel.uiState.value.isSyncing,
            "when all pushes finish the indicator must switch off"
        )
    }

    @Test
    fun `the user tap waits for the background push instead of giving up`() = runTest {
        // The counterpart of the previous one: without `waitForInFlight`, the tap would get an immediate `success(0)`
        // that uploads nothing. With the flag, it queues up.
        setupSession()
        val viewModel = createViewModel()
        advanceUntilIdle()
        syncManager.pushPendingCalls.clear()
        syncManager.pushPendingWaitFlags.clear()

        viewModel.onAction(NewsUiAction.SelectFeed(testNewsFeed(id = 2, title = "Feed 2")))
        advanceUntilIdle()
        viewModel.onAction(NewsUiAction.SyncPendingChanges)
        advanceUntilIdle()

        assertEquals(
            listOf(false, true),
            syncManager.pushPendingWaitFlags,
            "the background push may give up; the user one has to wait"
        )
    }

    // MARK: - "Unread only" filter

    /**
     * Opening an article marks it as read, and the Room query (which only returns unread items) re-emits without it. If
     * **the list shrank under the finger**, coming back from the detail would send it to the top, so the article is
     * restored in memory, marked as read.
     */
    @Test
    fun `with the unread filter - an article that gets read stays in the list`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        newsRepo.unreadItemsFlow.value = listOf(
            testNewsItem(id = 1, unread = true),
            testNewsItem(id = 2, unread = true)
        )

        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.items.size, "at the start both unread ones are visible")

        // Opening article 1 marks it as read: the unread query stops returning it.
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 2, unread = true))
        advanceUntilIdle()

        val items = viewModel.uiState.value.items
        assertEquals(
            listOf(2L, 1L),
            items.map { it.id },
            "the one just read stays in place, in date order"
        )
        assertEquals(false, items.first { it.id == 1L }.unread, "and it shows as read, not as new")
    }

    /**
     * The negative pair: without this, "it must not drop out of the list" would also be met by a list
     * that never lets go of anything. What was restored lasts for the reading session, no longer.
     */
    @Test
    fun `on refresh - already read articles are dropped`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        newsRepo.unreadItemsFlow.value = listOf(
            testNewsItem(id = 1, unread = true),
            testNewsItem(id = 2, unread = true)
        )
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
        advanceUntilIdle()
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 2, unread = true))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.items.size, "still restored before refreshing")

        viewModel.onAction(NewsUiAction.Refresh)
        advanceUntilIdle()

        assertEquals(
            listOf(2L),
            viewModel.uiState.value.items.map { it.id },
            "after refreshing only what is really unread remains"
        )
    }

    @Test
    fun `with the unread filter - the articles of a deleted feed go away`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 1, unread = true), testNewsItem(id = 2, unread = true))
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))
        advanceUntilIdle()

        newsRepo.storedIds = setOf(2L)
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 2, unread = true))
        advanceUntilIdle()

        assertEquals(listOf(2L), viewModel.uiState.value.items.map { it.id }, "it is not read: it no longer exists")
    }

    @Test
    fun `searching inside a feed or a folder only shows what it has`() = runTest {
        setupSession()
        val feed = testNewsFeed(id = 1)
        newsRepo.feedsFlow.value = listOf(feed, testNewsFeed(id = 2).copy(folderId = 9), testNewsFeed(id = 3))
        newsRepo.itemsFlow.value = listOf(
            testNewsItem(id = 10, title = "Kotlin one").copy(feedId = 1),
            testNewsItem(id = 20, title = "Kotlin two").copy(feedId = 2),
            testNewsItem(id = 30, title = "Kotlin three").copy(feedId = 3)
        )
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.UpdateSearchQuery("kotlin"))

        viewModel.onAction(NewsUiAction.SelectFeed(feed))
        advanceUntilIdle()
        assertEquals(listOf(10L), viewModel.uiState.value.items.map { it.id })
        assertEquals(
            setOf(1L, 2L, 3L), viewModel.uiState.value.searchResultCountByFeed.keys,
            "the sidebar still says where there are more"
        )

        viewModel.onAction(NewsUiAction.SelectFolder(testNewsFolder(id = 9)))
        advanceUntilIdle()
        assertEquals(listOf(20L), viewModel.uiState.value.items.map { it.id })

        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.ALL))
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.items.size)
    }

    @Test
    fun `searching in Unread does not bring the read ones`() = runTest {
        setupSession()
        newsRepo.itemsFlow.value = listOf(
            testNewsItem(id = 1, title = "Kotlin one", unread = true),
            testNewsItem(id = 2, title = "Kotlin two", unread = false)
        )
        newsRepo.unreadItemsFlow.value = listOf(testNewsItem(id = 1, title = "Kotlin one", unread = true))
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.UNREAD))

        viewModel.onAction(NewsUiAction.UpdateSearchQuery("kotlin"))
        advanceUntilIdle()

        assertEquals(listOf(1L), viewModel.uiState.value.items.map { it.id })
    }

    // MARK: - The user is already somewhere

    @Test
    fun `the end of the sync does not take the user away from what they are reading`() = runTest {
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, unreadCount = 3))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onAction(NewsUiAction.UpdateFilter(NewsFilter.STARRED))
        viewModel.onAction(NewsUiAction.SelectItem(testNewsItem(id = 10)))

        viewModel.autoSelectFirstUnreadFeed()

        assertEquals(10L, viewModel.uiState.value.selectedItem?.id)
        assertEquals(NewsFilter.STARRED, viewModel.uiState.value.currentFilter)
        assertNull(viewModel.uiState.value.selectedFeed)
    }

    @Test
    fun `the place is restored only when the user is nowhere`() = runTest {
        setupSession()
        newsRepo.feedsFlow.value = listOf(testNewsFeed(id = 1, unreadCount = 0), testNewsFeed(id = 2, unreadCount = 0))
        newsRepo.fullItems[10] = testNewsItem(id = 10, feedId = 2)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onAction(NewsUiAction.RestorePlace(feedId = 2, folderId = null, filter = NewsFilter.ALL, itemId = 10))
        advanceUntilIdle()
        assertEquals(2L, viewModel.uiState.value.selectedFeed?.id)
        assertEquals(10L, viewModel.uiState.value.selectedItem?.id)

        viewModel.onAction(NewsUiAction.RestorePlace(feedId = 1, folderId = null, filter = NewsFilter.ALL, itemId = null))
        assertEquals(2L, viewModel.uiState.value.selectedFeed?.id)
    }

    // MARK: - Another account

    @Test
    fun `the feeds of the previous account are not drawn in the new one`() = runTest {
        setupSession()
        val previous = MutableStateFlow(listOf(testNewsFeed(id = 1)))
        newsRepo.feedsByAccount["a"] = previous
        newsRepo.feedsByAccount["b"] = MutableStateFlow(listOf(testNewsFeed(id = 2)))
        authRepo.currentSession = testAccount(id = "a")
        val viewModel = createViewModel()
        advanceUntilIdle()

        authRepo.currentSession = testAccount(id = "b")
        viewModel.onAction(NewsUiAction.OnScreenResumed)
        advanceUntilIdle()
        previous.value = listOf(testNewsFeed(id = 1), testNewsFeed(id = 3))
        advanceUntilIdle()

        assertEquals(listOf(2L), viewModel.uiState.value.feeds.map { it.id })
    }

    @Test
    fun `an account that was still loading does not block the new one`() = runTest {
        setupSession()
        newsRepo.feedsByAccount["b"] = MutableStateFlow(listOf(testNewsFeed(id = 2)))
        authRepo.currentSession = testAccount(id = "a")
        syncManager.fullSyncGate = CompletableDeferred()
        val viewModel = createViewModel()

        syncManager.fullSyncGate = null
        authRepo.currentSession = testAccount(id = "b")
        viewModel.onAction(NewsUiAction.OnScreenResumed)
        advanceUntilIdle()

        assertEquals(listOf(2L), viewModel.uiState.value.feeds.map { it.id })
    }

    @Test
    fun `refreshing right after scrolling does not lose what was read`() = runTest {
        setupSession()
        val viewModel = createViewModel()
        viewModel.onAction(NewsUiAction.MarkItemsAsReadOnScroll(listOf(1L, 2L)))

        viewModel.onAction(NewsUiAction.Refresh)

        assertEquals(listOf(1L, 2L), newsRepo.markedReadInBatch)
    }

    private fun failed(what: UiMessage, reason: String) =
        UiMessage.WITH_REASON.text(what.text(), UiText.Raw(reason))
}
