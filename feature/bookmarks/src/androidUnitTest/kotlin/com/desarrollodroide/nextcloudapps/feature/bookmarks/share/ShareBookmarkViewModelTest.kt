package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.FakeAuthRepository
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.FakeBookmarksRepository
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testAccount
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testBookmark
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testFolder
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The "Save to Bookmarks" sheet that opens when a link is shared from another app.
 *
 * It lives in `androidUnitTest` and not in `commonTest` because [ShareBookmarkViewModel] is in
 * `androidMain`: iOS shares through its own extension, and commonMain only holds what iOS uses. The
 * fakes are the module's `commonTest` ones, which this source set can see.
 *
 * Watch out for the fake: on open, the ViewModel asks the server for the tree and the fake dumps it
 * into `foldersFlow` (as Room does). That is why folders are seeded in both places — the cache and
 * the server response — or the default (empty) response would wipe them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareBookmarkViewModelTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var bookmarksRepo: FakeBookmarksRepository

    /** The folders that were asked to be remembered for next time. */
    private val remembered = mutableListOf<Int>()

    private val link = SharedLink(url = "https://example.com/article", title = "An article")

    private val tree = listOf(
        testFolder(
            id = 1,
            title = "Work",
            children = listOf(testFolder(id = 2, title = "Reading", parentFolder = 1))
        ),
        testFolder(id = 3, title = "Home")
    )

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository().apply { currentSession = testAccount(username = "testuser") }
        bookmarksRepo = FakeBookmarksRepository()
        remembered.clear()
        seedFolders(tree)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** The cache and what the server answers on refresh, both the same. */
    private fun seedFolders(folders: List<Folder>) {
        bookmarksRepo.foldersFlow.value = folders
        bookmarksRepo.getFolderHierarchyResult = Result.success(folders)
    }

    private fun createViewModel(
        sharedLink: SharedLink? = link,
        lastFolderId: Int? = null
    ) = ShareBookmarkViewModel(
        sharedLink = sharedLink,
        sessionUseCase = SessionUseCase(authRepo, offlineModules = emptyList()),
        manageBookmarks = ManageBookmarksUseCase(bookmarksRepo),
        manageFolders = ManageFoldersUseCase(bookmarksRepo),
        getBookmarks = GetBookmarksUseCase(bookmarksRepo),
        lastFolderId = lastFolderId,
        rememberFolder = { remembered += it }
    )

    private fun ShareBookmarkViewModel.ready() = assertIs<ShareBookmarkState.Ready>(state.value)

    // MARK: - Startup

    @Test
    fun `with no link there is nothing to save`() = runTest {
        assertIs<ShareBookmarkState.NoLink>(createViewModel(sharedLink = null).state.value)
    }

    @Test
    fun `with no session it asks to sign in and saving creates nothing`() = runTest {
        authRepo.currentSession = null
        val viewModel = createViewModel()

        viewModel.save()

        assertIs<ShareBookmarkState.NotSignedIn>(viewModel.state.value)
        assertTrue(bookmarksRepo.createBookmarkCalls.isEmpty())
    }

    @Test
    fun `the url and the title come from the shared link`() = runTest {
        val ready = createViewModel().ready()

        assertEquals("https://example.com/article", ready.url)
        assertEquals("An article", ready.title)
        assertEquals("", createViewModel(sharedLink = link.copy(title = null)).ready().title)
    }

    @Test
    fun `whoever signs in with their email is offered their folders`() = runTest {
        authRepo.currentSession = testAccount(username = "test@example.com").copy(userId = "testuser")
        seedFolders(listOf(testFolder(id = 1, userId = "testuser"), testFolder(id = 7, userId = "bob")))

        assertEquals(listOf(1), createViewModel().ready().folders.map { it.id })
    }

    @Test
    fun `only own folders are offered with their depth`() = runTest {
        // On folders shared with me the server may not allow writing: they are not offered, nor is
        // anything under them.
        seedFolders(
            tree + testFolder(
                id = 7,
                title = "Someone else's",
                userId = "other",
                children = listOf(testFolder(id = 8, title = "Inside someone else's", parentFolder = 7))
            ) + testFolder(id = 9, title = "Mine with uid", userId = "testuser")
        )

        val ready = createViewModel().ready()

        assertEquals(
            listOf(
                ShareFolderOption(1, "Work", 0),
                ShareFolderOption(2, "Reading", 1),
                ShareFolderOption(3, "Home", 0),
                ShareFolderOption(9, "Mine with uid", 0)
            ),
            ready.folders
        )
    }

    @Test
    fun `opens in the folder used last time`() = runTest {
        assertEquals(2, createViewModel(lastFolderId = 2).ready().selectedFolderId)
    }

    @Test
    fun `if the last used folder is gone it opens at the root`() = runTest {
        assertEquals(ROOT_FOLDER_ID, createViewModel(lastFolderId = 99).ready().selectedFolderId)
    }

    @Test
    fun `with an empty cache the last used folder is chosen when the folders arrive`() = runTest {
        // The first time on the device the cache is empty: the sheet opens at the root and the folders
        // arrive later, with the server response. The last used folder must be applied then too, not
        // only on the first emission.
        bookmarksRepo.foldersFlow.value = emptyList()
        bookmarksRepo.getFolderHierarchyResult = Result.success(tree)

        assertEquals(2, createViewModel(lastFolderId = 2).ready().selectedFolderId)
    }

    @Test
    fun `the folder the user picks is not overridden by the last used one when more folders arrive`() = runTest {
        // Counterpart of the previous one: once the user has picked, their choice wins.
        val home = listOf(testFolder(id = 3, title = "Home"))
        seedFolders(home)
        val viewModel = createViewModel(lastFolderId = 2)
        viewModel.onFolderSelected(3)

        bookmarksRepo.foldersFlow.value = tree

        assertEquals(3, viewModel.ready().selectedFolderId)
    }

    // MARK: - Already saved

    @Test
    fun `warns if the link is already saved and says in which folders`() = runTest {
        // The same address apart from a trailing slash counts as the same.
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 50, url = "https://example.com/article/", folders = listOf(ROOT_FOLDER_ID, 1, 42))
        )

        val ready = createViewModel().ready()

        assertEquals(
            listOf(UiMessage.NO_FOLDER.text(), UiText.Raw("Work"), UiMessage.A_FOLDER.text()),
            ready.alreadySavedIn
        )
    }

    @Test
    fun `a saved bookmark with no folders counts as saved at the root`() = runTest {
        bookmarksRepo.observeBookmarksResult = listOf(
            testBookmark(id = 50, url = "https://example.com/article", folders = emptyList())
        )

        assertEquals(listOf(UiMessage.NO_FOLDER.text()), createViewModel().ready().alreadySavedIn)
    }

    @Test
    fun `if the link is not saved there is no warning`() = runTest {
        // Counterpart of the previous two: a different URL does not trigger the warning.
        bookmarksRepo.observeBookmarksResult = listOf(testBookmark(id = 50, url = "https://example.com/other"))

        assertNull(createViewModel().ready().alreadySavedIn)
    }

    // MARK: - Save

    @Test
    fun `saving creates the bookmark in the chosen folder and remembers it`() = runTest {
        val viewModel = createViewModel()
        viewModel.onFolderSelected(2)
        viewModel.onTitleChange("  Leer luego  ")

        viewModel.save()

        assertEquals(listOf("https://example.com/article"), bookmarksRepo.createBookmarkCalls)
        assertEquals(listOf(listOf(2)), bookmarksRepo.createBookmarkFolders)
        assertEquals(listOf<String?>("Leer luego"), bookmarksRepo.createBookmarkTitles)
        assertEquals(listOf(2), remembered)
        assertEquals(
            ShareBookmarkState.Saved(folderId = 2, folderTitle = "Reading", pending = false),
            viewModel.state.value
        )
    }

    @Test
    fun `a blank title is sent as null so the server sets it`() = runTest {
        val viewModel = createViewModel()
        viewModel.onTitleChange("   ")

        viewModel.save()

        assertEquals(listOf<String?>(null), bookmarksRepo.createBookmarkTitles)
    }

    @Test
    fun `a root bookmark that comes back with a negative id stays pending`() = runTest {
        // The repository creates the bookmark with a temporary negative id and swaps it for the
        // server's when it uploads; if it is still negative, it stayed in the queue.
        bookmarksRepo.createBookmarkResult = Result.success(testBookmark(id = -4))
        val viewModel = createViewModel()

        viewModel.save()

        assertEquals(
            ShareBookmarkState.Saved(folderId = ROOT_FOLDER_ID, folderTitle = null, pending = true),
            viewModel.state.value
        )
        assertEquals(listOf(listOf(ROOT_FOLDER_ID)), bookmarksRepo.createBookmarkFolders)
    }

    @Test
    fun `if it fails the error shows the sheet stays open and the folder is not remembered`() = runTest {
        bookmarksRepo.createBookmarkResult = Result.failure(IllegalStateException("No permission on the folder"))
        val viewModel = createViewModel()
        viewModel.onFolderSelected(3)

        viewModel.save()

        val ready = viewModel.ready()
        assertEquals(UiText.Raw("No permission on the folder"), ready.error)
        assertFalse(ready.isSaving)
        assertTrue(remembered.isEmpty(), "only a folder that worked is remembered")
    }

    @Test
    fun `two quick taps on save create a single bookmark`() = runTest {
        val gate = CompletableDeferred<Unit>()
        bookmarksRepo.createBookmarkGate = gate
        val viewModel = createViewModel()

        viewModel.save()
        viewModel.save()

        assertTrue(viewModel.ready().isSaving)
        gate.complete(Unit)

        assertEquals(1, bookmarksRepo.createBookmarkCalls.size)
        assertIs<ShareBookmarkState.Saved>(viewModel.state.value)
    }

    // MARK: - Folder re-emissions

    @Test
    fun `if the chosen folder is still in the new tree it is kept`() = runTest {
        val viewModel = createViewModel()
        viewModel.onFolderSelected(2)
        viewModel.onTitleChange("Lo escrito")

        bookmarksRepo.foldersFlow.value = tree + testFolder(id = 4, title = "Nueva")

        val ready = viewModel.ready()
        assertEquals(listOf(1, 2, 3, 4), ready.folders.map { it.id })
        assertEquals(2, ready.selectedFolderId)
        assertEquals("Lo escrito", ready.title)
    }

    @Test
    fun `if the chosen folder disappears from the tree it goes back to the root`() = runTest {
        // Counterpart of the previous one: saving into a folder that no longer exists would end in a
        // server error (or a bookmark lost in the queue).
        val viewModel = createViewModel()
        viewModel.onFolderSelected(2)

        bookmarksRepo.foldersFlow.value = listOf(testFolder(id = 3, title = "Home"))

        assertEquals(ROOT_FOLDER_ID, viewModel.ready().selectedFolderId)
    }

    @Test
    fun `once saved the emission caused by the bookmark itself does not return it to Ready`() = runTest {
        // Going back to Ready would cancel the sheet closing, leaving it open. The counterpart is the test above:
        // before saving, it does update.
        val viewModel = createViewModel()
        viewModel.save()
        assertIs<ShareBookmarkState.Saved>(viewModel.state.value)

        bookmarksRepo.foldersFlow.value = tree + testFolder(id = 4, title = "Nueva")

        assertIs<ShareBookmarkState.Saved>(viewModel.state.value)
    }
}
