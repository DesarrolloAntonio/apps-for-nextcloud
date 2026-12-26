package com.desarrollodroide.nextcloudapps.data.database.dao

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.NewsDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The body truncation in the account-wide lists.
 *
 * Real Room is needed: what is tested is the `substr` of the query, which the fake DAO does not
 * have.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NewsItemDaoInstrumentedTest {

    private lateinit var database: NewsDatabase
    private lateinit var itemDao: NewsItemDao

    private val account = "alice@https://cloud.test.com"
    private val longBody = "x".repeat(20_000)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder<NewsDatabase>(context = context)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        itemDao = database.newsItemDao()
        // The table has a foreign key to `news_feeds`: without the feed, the insert blows up.
        kotlinx.coroutines.runBlocking {
            database.newsFeedDao().upsertFeeds(
                listOf(
                    com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity(
                        id = 1,
                        url = "https://example.com/rss",
                        title = "Feed",
                        faviconLink = null,
                        added = 0,
                        folderId = null,
                        unreadCount = 0,
                        ordering = 0,
                        link = null,
                        pinned = false,
                        updateErrorCount = 0,
                        lastUpdateError = null,
                        accountId = account
                    )
                )
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun accountWideListsCarryTruncatedBody() = runTest {
        // The whole bodies of a large account (~9,500 articles) are more than 10 MB, just to draw previews of
        // 100 characters; truncated they are about 1 MB.
        itemDao.upsertItems(listOf(item(id = 1, unread = true, starred = true)))

        val allItems = itemDao.observeAllItems(account).first()
        val unreadItems = itemDao.observeUnreadItems(account).first()
        val starredItems = itemDao.observeStarredItems(account).first()

        listOf(allItems, unreadItems, starredItems).forEach { list ->
            assertEquals(1, list.size)
            assertEquals(500, list.first().body!!.length)
        }
    }

    @Test
    fun articleRequestedByIdKeepsTheWholeBody() = runTest {
        // The negative pair: the detail reads by id and nothing can be truncated there, or the article
        // would come out cut in mid-sentence.
        itemDao.upsertItems(listOf(item(id = 1, unread = true, starred = false)))

        val fullItem = itemDao.getItemById(1, account)

        assertTrue(fullItem != null)
        assertEquals(longBody.length, fullItem!!.body!!.length)
    }

    @Test
    fun onlyWhatIsOlderThanTheOldestUnreadOfTheServerIsRead() = runTest {
        itemDao.upsertItems(
            listOf(
                item(id = 1, unread = true, starred = false),
                item(id = 2, unread = true, starred = false).copy(readSyncStatus = NewsReadSyncStatus.PENDING_UNREAD),
                item(id = 3, unread = true, starred = false),
                item(id = 4, unread = true, starred = false)
            )
        )

        itemDao.markFeedReadBefore(account, feedId = 1, oldestId = 3)

        val unread = itemDao.observeUnreadItems(account).first().map { it.id }.toSet()
        assertEquals("2 was marked as unread here and has not been uploaded", setOf(2L, 3L, 4L), unread)
    }

    @Test
    fun aStarWaitingToBeUploadedIsNotRemoved() = runTest {
        itemDao.upsertItems(
            listOf(
                item(id = 1, unread = false, starred = true),
                item(id = 2, unread = false, starred = true).copy(starSyncStatus = NewsStarSyncStatus.PENDING_STAR)
            )
        )

        itemDao.unstarItems(listOf(1, 2))

        assertEquals(listOf(2L), itemDao.observeStarredItems(account).first().map { it.id })
    }

    @Test
    fun onlyTheStoredIdsComeBack() = runTest {
        itemDao.upsertItems(listOf(item(id = 1, unread = true, starred = false)))

        assertEquals(listOf(1L), itemDao.getStoredIds(account, listOf(1, 7)))
        assertEquals(emptyList<Long>(), itemDao.getStoredIds("bob@https://cloud.test.com", listOf(1)))
    }

    @Test
    fun whatComesFromTheServerKeepsWhatIsWaitingToGoUp() = runTest {
        itemDao.upsertItems(
            listOf(
                item(id = 1, unread = false, starred = false).copy(readSyncStatus = NewsReadSyncStatus.PENDING_READ),
                item(id = 2, unread = true, starred = false)
            )
        )

        itemDao.saveUpdates(listOf(1L, 2L, 3L).map { item(it, unread = true, starred = true).copy(title = "New") })

        val saved = itemDao.observeAllItems(account).first().associateBy { it.id }
        assertEquals(mapOf(1L to false, 2L to true, 3L to true), saved.mapValues { it.value.unread })
        assertTrue(saved.values.all { it.starred && it.title == "New" })
        assertEquals(listOf(1L), itemDao.getPendingSyncItems(account).map { it.id })
        assertEquals(listOf(1L), itemDao.getPendingAmong(listOf(1, 2)).map { it.id })
        assertEquals(emptyList<Long>(), itemDao.getPendingAmong(listOf(2, 3)).map { it.id })
    }

    @Test
    fun aPageOfOlderArticlesOnlyBringsTheMissingOnes() = runTest {
        assertEquals(null, itemDao.getMaxLastModified(account))
        assertEquals(false, itemDao.hasItems(account))
        itemDao.upsertItems(listOf(item(id = 5, unread = false, starred = true).copy(lastModified = 100)))

        itemDao.saveMissing(
            account, listOf(4L, 5L).map { item(it, unread = true, starred = false).copy(lastModified = 900) }
        )

        val saved = itemDao.observeAllItems(account).first().associateBy { it.id }
        assertEquals(mapOf(4L to true, 5L to false), saved.mapValues { it.value.unread })
        assertEquals("the page says nothing of the others", 100L, itemDao.getMaxLastModified(account))
        assertEquals(null, itemDao.getMaxLastModified("bob@https://cloud.test.com"))
        assertEquals(true, itemDao.hasItems(account))
    }

    private fun item(id: Long, unread: Boolean, starred: Boolean) = NewsItemEntity(
        id = id,
        guid = "guid-$id",
        guidHash = "hash-$id",
        url = "https://example.com/$id",
        title = "Article $id",
        author = "Alguien",
        pubDate = 1_000L,
        body = longBody,
        enclosureMime = null,
        enclosureLink = null,
        mediaThumbnail = null,
        mediaDescription = null,
        feedId = 1,
        unread = unread,
        starred = starred,
        lastModified = 1_000L,
        fingerprint = "fp-$id",
        rtl = false,
        accountId = account,
        readSyncStatus = NewsReadSyncStatus.SYNCED,
        starSyncStatus = NewsStarSyncStatus.SYNCED
    )
}
