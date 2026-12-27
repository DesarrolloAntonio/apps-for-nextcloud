package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsRoom
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsServer
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Each way of losing something between the device and the server, on its own. [NewsChaosTest] mixes them all. */
class NewsLossTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val server = FakeNewsServer()
    private val room = FakeNewsRoom()
    private val memory = NewsSyncMemory(MapSettings())
    private var sync = newSync()
    private val repository =
        NewsRepositoryImpl(server, room.itemDao, room.feedDao, room.folderDao, memory, pageSize = 2)

    private val folder = server.addFolder("Science")
    private val feed = server.addFeed("https://feed", folder)
    private val articles = List(6) {
        server.now += 10
        server.addArticle(feed)
    }

    private fun newSync() = NewsSyncManager(server, room.itemDao, room.feedDao, room.folderDao, memory)
    private suspend fun firstSync() = repository.performInitialSync(account).getOrThrow()
    private suspend fun syncAgain() {
        server.now += 10
        sync.performFullSync(account.id).getOrThrow()
    }

    private fun item(id: Long) = room.items.value.getValue(id)

    @Test
    fun `deleting a folder keeps its feeds and their articles`() = runTest {
        firstSync()
        server.change(articles[0], starred = true)
        // Put in the folder on the web and not here yet.
        val newer = server.addFeed("https://newer", folder)

        repository.deleteFolder(account, folder).getOrThrow()

        assertTrue(folder !in server.folders)
        assertEquals(mapOf(feed to null, newer to null), server.feeds.mapValues { it.value.folderId })
        assertTrue(server.articles.getValue(articles[0]).starred)
        syncAgain()
        assertEquals(setOf(feed, newer), room.feeds.value.keys)
        assertEquals(articles.toSet(), room.items.value.keys)
    }

    @Test
    fun `if a feed cannot leave the folder the folder is not deleted`() = runTest {
        firstSync()
        var left = 1
        server.before = { if (left-- == 0) throw RuntimeException("offline") }

        assertTrue(repository.deleteFolder(account, folder).isFailure)

        server.before = {}
        assertEquals(folder, server.feeds.getValue(feed).folderId)
        assertTrue(folder in room.folders.value)
    }

    @Test
    fun `a folder that still has feeds after taking them out is not deleted`() = runTest {
        firstSync()
        // Somebody puts one in on the web while the others leave.
        var left = 1
        server.afterwards = { if (left-- == 0) server.addFeed("https://newer", folder) }

        val failure = repository.deleteFolder(account, folder).exceptionOrNull()

        assertEquals(UiMessage.REASON_REFRESH.text(), failure?.uiText())

        assertTrue(folder in server.folders)
        assertEquals(2, server.feeds.size)
    }

    @Test
    fun `what was already deleted elsewhere is deleted here without an error`() = runTest {
        firstSync()
        server.folders.remove(folder)
        server.feeds.remove(feed)

        assertTrue(repository.deleteFeed(account, feed).isSuccess)
        assertTrue(repository.deleteFolder(account, folder).isSuccess)

        assertTrue(room.feeds.value.isEmpty() && room.folders.value.isEmpty())
    }

    @Test
    fun `a folder deleted on the web does not stop the sync`() = runTest {
        firstSync()
        // Until the server purges it, its feeds still come and point at a folder that is not listed.
        server.folders[folder] = server.folders.getValue(folder).copy(hidden = true)
        server.now += 10
        server.change(articles[0], unread = false)

        syncAgain()

        assertFalse(item(articles[0]).unread)
        assertEquals(null, room.feeds.value.getValue(feed).folderId)
    }

    @Test
    fun `a feed in a folder that is not known here can be renamed and moved`() = runTest {
        firstSync()
        val other = server.addFeed("https://other", server.addFolder("New"))

        repository.renameFeed(account, feed, "Name").getOrThrow()
        repository.moveFeed(account, feed, null).getOrThrow()

        assertEquals("Name" to null, room.feeds.value.getValue(feed).let { it.title to it.folderId })
        syncAgain()
        assertEquals(server.feeds.getValue(other).folderId, room.feeds.value.getValue(other).folderId)
    }

    @Test
    fun `with something waiting to go up the rest of the article is still updated`() = runTest {
        firstSync()
        repository.markItemStarred(account, articles[5])
        server.now += 10
        server.change(articles[5], unread = false, starred = true)
        server.change(articles[4], unread = false)
        var left = 0
        server.before = { if (left-- == 0) throw RuntimeException("offline") }

        syncAgain()

        assertFalse(item(articles[5]).unread, "it was read elsewhere")
        assertTrue(item(articles[5]).starred)
        assertEquals(NewsStarSyncStatus.PENDING_STAR, item(articles[5]).starSyncStatus, "the star is still to go up")
        assertEquals(NewsReadSyncStatus.SYNCED, item(articles[5]).readSyncStatus)
    }

    @Test
    fun `an article marked while the sync is saving stays marked`() = runTest {
        firstSync()
        server.now += 10
        server.change(articles[0], starred = true)
        // The first time is the push, the second is right before saving what has come.
        var left = 1
        room.afterReadingPending = {
            if (left-- == 0) repository.markItemRead(account, articles[0])
        }

        syncAgain()
        room.afterReadingPending = {}
        syncAgain()

        assertFalse(item(articles[0]).unread)
        assertFalse(server.articles.getValue(articles[0]).unread)
    }

    @Test
    fun `an old article that changes elsewhere does not hide the ones still to download`() = runTest {
        // The first download was cut after one page and the starred ones.
        var left = 4
        server.before = { if (left-- == 0) throw RuntimeException("offline") }
        repository.performInitialSync(account)
        server.before = {}
        assertEquals(articles.takeLast(2).toSet(), room.items.value.keys)
        server.now += 10
        server.change(articles.first(), unread = false)

        syncAgain()
        repository.fetchOlderItems(account).getOrThrow()

        assertEquals(articles.toSet(), room.items.value.keys)
        assertFalse(item(articles.first()).unread)
    }

    @Test
    fun `a change made while the first download is running arrives later`() = runTest {
        // After the first page somebody reads an article of it, and then one that has not been downloaded yet.
        var left = 2
        server.afterwards = {
            if (left-- == 0) {
                server.now += 10
                server.change(articles.last(), unread = false)
                server.now += 10
                server.change(articles.first(), starred = true)
            }
        }
        firstSync()

        syncAgain()

        assertFalse(item(articles.last()).unread)
        assertTrue(item(articles.first()).starred)
    }

    @Test
    fun `a page of older articles does not undo what a sync has brought meanwhile`() = runTest {
        var left = 4
        server.before = { if (left-- == 0) throw RuntimeException("offline") }
        repository.performInitialSync(account)
        server.before = {}
        // While the page comes, one of its articles is read elsewhere, then one of here. A sync brings only the second.
        server.afterwards = {
            server.afterwards = {}
            server.now += 10
            server.change(articles[3], unread = false)
            server.now += 10
            server.change(articles[5], unread = false)
            sync.performFullSync(account.id).getOrThrow()
        }

        repository.fetchOlderItems(account).getOrThrow()
        syncAgain()

        assertEquals(articles.toSet(), room.items.value.keys)
        assertFalse(item(articles[3]).unread)
    }

    @Test
    fun `what is read here and still to go up does not look unread again`() = runTest {
        firstSync()
        repository.markItemRead(account, articles[5])
        server.now += 10
        server.change(articles[5], starred = true)
        var left = 0
        server.before = { if (left-- == 0) throw RuntimeException("offline") }

        syncAgain()

        assertFalse(item(articles[5]).unread)
        assertTrue(item(articles[5]).starred, "the star was put elsewhere")
    }

    @Test
    fun `a feed deleted elsewhere in the middle of a sync does not stop it`() = runTest {
        val other = server.addFeed("https://other", null)
        val article = server.addArticle(other)
        firstSync()
        server.now += 10
        server.change(article, starred = true)
        // Its article has already been sent as changed.
        server.afterwards = {
            server.afterwards = {}
            server.feeds.remove(other)
            server.articles.remove(article)
        }

        syncAgain()

        assertEquals(setOf(feed), room.feeds.value.keys)
    }

    @Test
    fun `with feeds but no articles the subscriptions are still updated`() = runTest {
        articles.forEach { server.articles.remove(it) }
        firstSync()
        val other = server.addFeed("https://other", null)
        val article = server.addArticle(other)

        syncAgain()
        repository.fetchOlderItems(account).getOrThrow()

        assertEquals(setOf(feed, other), room.feeds.value.keys)
        assertEquals(setOf(article), room.items.value.keys)
    }

    @Test
    fun `a long queue goes up in pieces and what is up does not go again`() = runTest {
        repeat(700) { server.addArticle(feed) }
        repository.performInitialSync(account).getOrThrow()
        repository.markAllItemsRead(account, Long.MAX_VALUE)
        var left = 2
        server.before = { if (left-- == 0) throw RuntimeException("offline") }

        assertTrue(sync.pushPendingChanges(account.id).isFailure)

        val waiting = room.itemDao.getPendingSyncItems(account.id).size
        assertTrue(waiting in 1..400, "Of 706, $waiting are waiting")
        assertEquals(waiting, server.articles.values.count { it.unread }, "what is up is no longer in the queue")
    }

    @Test
    fun `a star on an article that the server has purged stays here`() = runTest {
        server.change(articles[0], unread = false)
        server.change(articles[1], starred = true)
        firstSync()
        server.articles.remove(articles[0])

        repository.markItemStarred(account, articles[0])
        // And one that has been taken off elsewhere without its news arriving.
        server.articles[articles[1]] = server.articles.getValue(articles[1]).copy(starred = false)
        syncAgain()
        syncAgain()

        assertTrue(item(articles[0]).starred)
        assertFalse(item(articles[1]).starred)
    }

    @Test
    fun `no feed goes into a folder that has been deleted on the web`() = runTest {
        firstSync()
        repository.moveFeed(account, feed, null).getOrThrow()
        server.folders[folder] = server.folders.getValue(folder).copy(hidden = true)

        val gone = UiMessage.REASON_PARENT_GONE.text()
        assertEquals(gone, repository.moveFeed(account, feed, folder).exceptionOrNull()?.uiText())
        assertEquals(gone, repository.createFeed(account, "https://other", folder).exceptionOrNull()?.uiText())

        server.purgeHidden()
        assertEquals(setOf(feed), server.feeds.keys)
        assertTrue(room.folders.value.isEmpty(), "the folder is no longer offered")
    }

    @Test
    fun `a star taken off elsewhere is taken off here even if the server has purged the article`() = runTest {
        server.change(articles[0], unread = false, starred = true)
        firstSync()
        server.change(articles[0], starred = false)
        server.articles.remove(articles[0])

        syncAgain()

        assertFalse(item(articles[0]).starred)
    }

    @Test
    fun `a star that is only here outlives the app and is not looked for again`() = runTest {
        server.change(articles[0], unread = false)
        firstSync()
        server.articles.remove(articles[0])
        repository.markItemStarred(account, articles[0])
        syncAgain()
        sync = newSync()
        var requests = 0
        server.before = { requests++ }

        syncAgain()

        assertTrue(item(articles[0]).starred)
        assertEquals(3, requests, "what has changed, the folders and the feeds")
    }

    @Test
    fun `a normal star does not need the list of the starred ones`() = runTest {
        firstSync()
        repository.markItemStarred(account, articles[5])
        var requests = 0
        server.before = { requests++ }

        syncAgain()

        assertEquals(4, requests, "the star, what has changed, the folders and the feeds")
        assertEquals(emptySet(), memory.starsToCheck)
    }

    @Test
    fun `the articles missing since an earlier version arrive`() = runTest {
        // What an interrupted download left when an old article changed: the ones in between were never asked for.
        firstSync()
        room.items.value -= articles.subList(1, 4)
        memory.clear()

        repository.fetchOlderItems(account).getOrThrow()

        assertEquals(articles.toSet(), room.items.value.keys)
    }

    /** They are usually old, and with thousands of articles their page takes an hour to come. */
    @Test
    fun `the starred articles do not wait for their page`() = runTest {
        server.change(articles[0], starred = true)
        var asked = 0
        // Folders, feeds, the first page and the starred ones. Then the network goes.
        server.before = { if (++asked > 4) throw RuntimeException("offline") }

        repository.performInitialSync(account)

        assertEquals(setOf(articles[0], articles[4], articles[5]), room.items.value.keys)
        assertTrue(item(articles[0]).starred)

        server.before = {}
        repository.fetchOlderItems(account).getOrThrow()
        assertEquals(articles.toSet(), room.items.value.keys)
        assertTrue(item(articles[0]).starred)
    }

    @Test
    fun `without the list of the starred ones the rest is still downloaded`() = runTest {
        server.change(articles[0], starred = true)
        var asked = 0
        server.before = { if (++asked == 4) throw RuntimeException("offline") }

        firstSync()

        assertEquals(articles.toSet(), room.items.value.keys)
        assertTrue(item(articles[0]).starred)
    }

    @Test
    fun `an interrupted download goes on where it was and once finished asks for nothing`() = runTest {
        var left = 5
        server.before = { if (left-- == 0) throw RuntimeException("offline") }
        assertTrue(repository.performInitialSync(account).isFailure)
        assertEquals(4, room.items.value.size)
        var requests = 0
        server.before = { requests++ }

        repository.fetchOlderItems(account).getOrThrow()
        assertEquals(articles.toSet(), room.items.value.keys)
        assertEquals(2, requests, "the last page and the empty one after it")

        repository.fetchOlderItems(account).getOrThrow()
        assertEquals(2, requests)
    }

    @Test
    fun `what goes up while a page is on its way is not undone by the page`() = runTest {
        firstSync()
        memory.forgetDownload()
        server.afterwards = {
            server.afterwards = {}
            repository.markItemRead(account, articles[5])
            repository.markItemStarred(account, articles[4])
            sync.pushPendingChanges(account.id).getOrThrow()
        }

        repository.fetchOlderItems(account).getOrThrow()

        assertFalse(item(articles[5]).unread)
        assertTrue(item(articles[4]).starred)
    }

    @Test
    fun `a download that was running when signing out does not go on with the next account`() = runTest {
        firstSync()
        memory.forgetDownload()
        val next = account.copy(id = "2")
        server.afterwards = {
            server.afterwards = {}
            repository.clearLocalCache()
            // Somebody else has just signed in, and their articles are still to come.
            server.articles.clear()
            server.feeds.clear()
            server.folders.clear()
            server.addArticle(server.addFeed("https://theirs", null))
            server.refreshSubscriptions(next.id, room.folderDao, room.feedDao)
        }

        repository.fetchOlderItems(account)

        assertTrue(room.items.value.isEmpty())
        repository.fetchOlderItems(next).getOrThrow()
        assertEquals(listOf(next.id), room.items.value.values.map { it.accountId })
    }

    @Test
    fun `if deleting a folder fails halfway the feeds that have left are shown outside`() = runTest {
        val second = server.addFeed("https://second", folder)
        firstSync()
        var left = 2
        server.before = {
            if (left-- == 0) {
                server.before = {}
                throw RuntimeException("offline")
            }
        }

        assertTrue(repository.deleteFolder(account, folder).isFailure)

        assertEquals(server.feeds.mapValues { it.value.folderId }, room.feeds.value.mapValues { it.value.folderId })
        assertEquals(setOf(null, folder), setOf(feed, second).map { room.feeds.value.getValue(it).folderId }.toSet())
    }

    @Test
    fun `a feed moved into a folder that is being deleted does not go with it`() = runTest {
        val outside = server.addFeed("https://outside", null)
        firstSync()
        // The folder has just been seen empty.
        var left = 2
        server.afterwards = {
            if (left-- == 0) {
                server.afterwards = {}
                launch { repository.moveFeed(account, outside, folder) }
                repeat(5) { yield() }
            }
        }

        repository.deleteFolder(account, folder)
        testScheduler.advanceUntilIdle()

        assertEquals(setOf(feed, outside), server.feeds.keys)
    }
}
