package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsRoom
import com.desarrollodroide.nextcloudapps.data.repository.news.FakeNewsServer
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.russhwolf.settings.MapSettings
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest

/**
 * The device and the web read, star, move and delete the same news at random while the network fails. In the end both
 * have to say the same, with everything marked here still marked unless somebody changed it afterwards, and with no
 * feed gone that nobody deleted.
 */
class NewsChaosTest {

    @BeforeTest
    fun quiet() = Logger.setMinSeverity(Severity.Assert)

    @AfterTest
    fun talkAgain() = Logger.setMinSeverity(Severity.Verbose)

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")

    private inner class World(seed: Int) {
        val random = Random(seed)
        val server = FakeNewsServer()
        val room = FakeNewsRoom()
        private val memory = NewsSyncMemory(MapSettings())
        var sync = newSync()
        val repository =
            NewsRepositoryImpl(server, room.itemDao, room.feedDao, room.folderDao, memory, pageSize = 4)
        val log = mutableListOf<String>()

        /** What was last marked here in each article, while nobody else has had to do with it. */
        val read = mutableMapOf<Long, Boolean>()
        val starred = mutableMapOf<Long, Boolean>()

        /**
         * The feeds nobody has deleted. When the web and the device use the same folder in the very same moment, one
         * to delete it and the other to put a feed in it, the feed goes with the folder: nobody can avoid that.
         */
        val kept = mutableSetOf<Long>()
        private var folderBeingDeleted: Long? = null
        var words = 0

        fun feed(folder: Long?, articles: Int) {
            val id = server.addFeed("https://feed${++words}", folder)
            repeat(articles) {
                server.now++
                server.addArticle(id)
            }
            if (folder == null || folder != folderBeingDeleted) kept += id
        }

        fun newSync() = NewsSyncManager(server, room.itemDao, room.feedDao, room.folderDao, memory)

        /** As the screen does when News is opened. */
        suspend fun open(): Boolean {
            if (sync.performFullSync(account.id).isFailure) return false
            return if (room.items.value.isEmpty() && room.feeds.value.isEmpty()) {
                repository.performInitialSync(account).isSuccess
            } else {
                repository.fetchOlderItems(account).isSuccess
            }
        }

        private fun unreadHere() = room.items.value.filterValues { it.unread }.keys

        suspend fun markHere() {
            val item = room.items.value.values.randomOrNull(random) ?: return
            when (random.nextInt(10)) {
                in 0..2 -> {
                    log += "here: ${item.id} read"
                    repository.markItemRead(account, item.id)
                    read[item.id] = true
                }
                in 3..4 -> {
                    log += "here: ${item.id} unread"
                    repository.markItemUnread(account, item.id)
                    read[item.id] = false
                }
                in 5..6 -> {
                    log += "here: ${item.id} starred"
                    repository.markItemStarred(account, item.id)
                    starred[item.id] = true
                }
                7 -> {
                    log += "here: ${item.id} not starred"
                    repository.markItemUnstarred(account, item.id)
                    starred[item.id] = false
                }
                8 -> {
                    val before = unreadHere()
                    log += "here: feed ${item.feedId} read up to ${item.id}"
                    repository.markFeedRead(account, item.feedId, item.id)
                    (before - unreadHere()).forEach { read[it] = true }
                }
                else -> {
                    val before = unreadHere()
                    log += "here: all read up to ${item.id}"
                    repository.markAllItemsRead(account, item.id)
                    (before - unreadHere()).forEach { read[it] = true }
                }
            }
        }

        private fun forgetIfFolderIsHidden(feeds: Set<Long>) {
            kept -= feeds.filter { server.folders[server.feeds[it]?.folderId]?.hidden == true }.toSet()
        }

        /** One at a time, as the repository does: the others wait. */
        private var isArranging = false

        suspend fun arrangeHere() {
            if (isArranging) return
            isArranging = true
            arrange()
            isArranging = false
        }

        private suspend fun arrange() {
            val feed = room.feeds.value.keys.randomOrNull(random)
            val folder = room.folders.value.keys.randomOrNull(random)
            when (random.nextInt(8)) {
                0 -> {
                    log += "here: new folder"
                    repository.createFolder(account, "folder${++words}")
                }
                1 -> if (folder != null) {
                    log += "here: folder $folder deleted"
                    folderBeingDeleted = folder
                    repository.deleteFolder(account, folder)
                    folderBeingDeleted = null
                }
                2 -> if (folder != null) {
                    log += "here: folder $folder renamed"
                    repository.renameFolder(account, folder, "folder${++words}")
                }
                3 -> {
                    val to = folder?.takeIf { random.nextBoolean() }
                    log += "here: new feed in $to"
                    val before = server.feeds.keys.toSet()
                    repository.createFeed(account, "https://feed${++words}", to)
                    kept += server.visibleFeeds().keys - before
                    forgetIfFolderIsHidden(kept - before)
                }
                4 -> if (feed != null) {
                    log += "here: feed $feed deleted"
                    repository.deleteFeed(account, feed)
                    if (feed !in server.feeds) kept -= feed
                }
                in 5..6 -> if (feed != null) {
                    val to = folder?.takeIf { random.nextInt(3) > 0 }
                    log += "here: feed $feed to $to"
                    repository.moveFeed(account, feed, to)
                    forgetIfFolderIsHidden(setOf(feed))
                }
                else -> if (feed != null) {
                    log += "here: feed $feed renamed"
                    repository.renameFeed(account, feed, "title${++words}")
                }
            }
        }

        /** On the web, by the same person: whatever they change there is the last word. */
        fun elsewhere() {
            val item = server.visibleArticles().keys.randomOrNull(random)
            val feed = server.visibleFeeds().keys.randomOrNull(random)
            val folder = server.visibleFolders().keys.randomOrNull(random)
            when (random.nextInt(20)) {
                in 0..5 -> if (item != null) {
                    log += "there: $item read or unread"
                    server.change(item, unread = !server.articles.getValue(item).unread)
                    read -= item
                }
                in 6..9 -> if (item != null) {
                    log += "there: $item star"
                    server.change(item, starred = !server.articles.getValue(item).starred)
                    starred -= item
                }
                in 10..13 -> if (feed != null) log += "there: article ${server.addArticle(feed)} in $feed"
                14 -> {
                    log += "there: new feed"
                    feed(folder?.takeIf { random.nextBoolean() }, random.nextInt(4))
                }
                15 -> log += "there: folder ${server.addFolder("folder${++words}")}"
                16 -> if (feed != null) {
                    log += "there: feed $feed to $folder"
                    server.feeds[feed] = server.feeds.getValue(feed).copy(folderId = folder)
                    if (folder != null && folder == folderBeingDeleted) kept -= feed
                }
                17 -> if (feed != null) {
                    log += "there: feed $feed deleted"
                    server.feeds[feed] = server.feeds.getValue(feed).copy(hidden = true)
                    kept -= feed
                }
                18 -> if (folder != null) {
                    log += "there: folder $folder deleted"
                    server.folders[folder] = server.folders.getValue(folder).copy(hidden = true)
                    kept -= server.feeds.filterValues { it.folderId == folder }.keys
                }
                else -> {
                    log += "there: what was deleted is purged, and the oldest article read"
                    server.purgeHidden()
                    server.articles.entries.sortedBy { it.key }.firstOrNull { !it.value.unread && !it.value.starred }
                        ?.let { server.articles.remove(it.key) }
                }
            }
        }

        /** Something happens at the worst moment of the next requests. */
        fun trouble() {
            var left = random.nextInt(6)
            when (random.nextInt(8)) {
                0 -> {
                    log += "network: the answer after $left is lost"
                    server.afterwards = {
                        if (left-- == 0) { server.afterwards = {}; throw RuntimeException("offline") }
                    }
                }
                1 -> {
                    log += "network: fails after $left"
                    server.before = {
                        if (left-- == 0) {
                            server.before = {}
                            throw if (random.nextBoolean()) RuntimeException("offline") else HttpException(500, "busy")
                        }
                    }
                }
                2 -> {
                    log += "marking here while the answer after $left comes"
                    server.afterwards = { if (left-- == 0) { server.afterwards = {}; markHere() } }
                }
                3 -> {
                    left = random.nextInt(3)
                    log += "marking here between two statements after $left"
                    room.afterReadingPending = { if (left-- == 0) { room.afterReadingPending = {}; markHere() } }
                }
                4 -> {
                    log += "arranging here while the answer after $left comes"
                    server.afterwards = { if (left-- == 0) { server.afterwards = {}; arrangeHere() } }
                }
                5 -> {
                    log += "marking here and pushing while the answer after $left comes"
                    server.afterwards = {
                        if (left-- == 0) {
                            server.afterwards = {}
                            repeat(3) { markHere() }
                            sync.pushPendingChanges(account.id)
                        }
                    }
                }
                6 -> {
                    log += "something there while the answer after $left comes"
                    server.afterwards = { if (left-- == 0) { server.afterwards = {}; elsewhere() } }
                }
                else -> {
                    log += "something there and another sync while the answer after $left comes"
                    server.afterwards = {
                        if (left-- == 0) {
                            server.afterwards = {}
                            server.now += random.nextInt(3)
                            repeat(3) { elsewhere() }
                            sync.performFullSync(account.id)
                        }
                    }
                }
            }
        }

        suspend fun step() {
            server.now += random.nextInt(3)
            when (random.nextInt(100)) {
                in 0..34 -> markHere()
                in 35..44 -> arrangeHere()
                in 45..69 -> elsewhere()
                in 70..79 -> trouble()
                in 80..87 -> {
                    log += "push"
                    sync.pushPendingChanges(account.id)
                }
                in 88..89 -> {
                    log += "the app is closed and opened, after updating it"
                    sync = newSync()
                    memory.forgetDownload()
                }
                else -> {
                    log += "open -> ${open()}"
                }
            }
        }

        suspend fun settle() {
            server.before = {}
            server.afterwards = {}
            room.afterReadingPending = {}
            repeat(4) {
                server.now += 5
                assertTrue(open(), "With the network back it still fails")
            }
        }
    }

    @Test
    fun `whatever happens both sides end up the same and nothing marked is lost`() = runTest(timeout = 10.minutes) {
        repeat(ROUNDS) { seed ->
            val world = World(seed)
            with(world) {
                val folder = server.addFolder("folder")
                feed(folder, 9)
                feed(folder, 2)
                feed(null, 6)
                try {
                    repeat(STEPS) { step() }
                    settle()
                    check()
                    server.purgeHidden()
                    settle()
                    check()
                } catch (e: Throwable) {
                    throw AssertionError("Seed $seed: ${e.message}\n${log.joinToString("\n")}", e)
                }
            }
        }
    }

    private fun World.check() {
        val items = room.items.value
        val pending = items.values.filter {
            it.readSyncStatus != NewsReadSyncStatus.SYNCED || it.starSyncStatus != NewsStarSyncStatus.SYNCED
        }
        assertTrue(pending.isEmpty(), "Not settled: ${pending.map { it.id }}")
        val folders = server.visibleFolders()
        assertEquals(folders.mapValues { it.value.name }, room.folders.value.mapValues { it.value.name }, "Folders")
        assertEquals(
            server.visibleFeeds().mapValues { (_, it) -> it.title to it.folderId?.takeIf { id -> id in folders } },
            room.feeds.value.mapValues { (_, it) -> it.title to it.folderId }, "Feeds"
        )
        assertEquals(emptySet(), kept - server.visibleFeeds().keys, "Feeds nobody deleted")
        val articles = server.visibleArticles()
        assertEquals(emptySet(), articles.keys - items.keys, "Articles that never arrived")
        for ((id, article) in articles) {
            val item = items.getValue(id)
            assertEquals(article.unread to article.starred, item.unread to item.starred, "Unread and starred of $id")
        }
        val ghosts = items.values.filter { it.starred && it.id !in articles && starred[it.id] != true }.map { it.id }
        assertTrue(ghosts.isEmpty(), "Stars that are neither there nor put here: $ghosts")
        for ((id, isRead) in read) articles[id]?.let { assertEquals(isRead, !it.unread, "Lost: read of $id") }
        for ((id, isStarred) in starred) items[id]?.let { assertEquals(isStarred, it.starred, "Lost: star of $id") }
    }

    private companion object {
        const val ROUNDS = 400
        const val STEPS = 40
    }
}
