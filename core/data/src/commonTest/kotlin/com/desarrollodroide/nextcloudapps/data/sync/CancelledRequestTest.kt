package com.desarrollodroide.nextcloudapps.data.sync

import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/**
 * Whoever leaves the screen, or signs in with another account, cancels what was being downloaded. If it came back as a
 * failure, they would be told of an error in something they no longer want.
 */
class CancelledRequestTest {

    private val modules = RealModules()
    private val account = createTestAccount()

    @Test
    fun `the notes`() = runTest {
        var isAsked = false
        modules.notesServer.before = { isAsked = true; awaitCancellation() }

        assertNothingIsTold({ isAsked }) { modules.notes.getNotes(account, category = null) }
    }

    @Test
    fun `one note`() = runTest {
        var isAsked = false
        modules.notesServer.before = { isAsked = true; awaitCancellation() }

        assertNothingIsTold({ isAsked }) { modules.notes.getNote(account, noteId = 7) }
    }

    @Test
    fun `the first download of the news`() = runTest {
        var isAsked = false
        modules.newsServer.before = { isAsked = true; awaitCancellation() }

        assertNothingIsTold({ isAsked }) { modules.news.performInitialSync(account, onProgress = null) }
    }

    @Test
    fun `the news of every day`() = runTest {
        val feed = modules.newsServer.addFeed("https://example.org/feed", folderId = null)
        modules.newsServer.addArticle(feed)
        modules.news.performInitialSync(account, onProgress = null)
        var isAsked = false
        modules.newsServer.before = { isAsked = true; awaitCancellation() }
        val sync = NewsSyncManager(
            modules.newsServer, modules.newsRoom.itemDao, modules.newsRoom.feedDao, modules.newsRoom.folderDao,
            modules.newsMemory
        )

        assertNothingIsTold({ isAsked }) { sync.performFullSync(account.id, waitForInFlight = false) }
    }

    @Test
    fun `the bookmarks`() = runTest {
        var isAsked = false
        modules.bookmarksServer.beforeNext("list") { isAsked = true; awaitCancellation() }

        assertNothingIsTold({ isAsked }) { modules.bookmarks.getBookmarks(account) }
    }

    @Test
    fun `the tasks`() = runTest {
        var isAsked = false
        modules.tasksServer.before = { isAsked = true; awaitCancellation() }

        assertNothingIsTold({ isAsked }) { modules.tasksQueue.sync(account) }
    }

    /** [ask] is cancelled when [isAsked], and nobody hears of it again. */
    private suspend fun TestScope.assertNothingIsTold(isAsked: () -> Boolean, ask: suspend CoroutineScope.() -> Any?) {
        var told: Any? = null
        val job = launch { told = ask() }
        runCurrent()
        assertTrue(isAsked(), "The server has not been asked: this test would check nothing")

        job.cancelAndJoin()

        assertNull(told)
    }
}
