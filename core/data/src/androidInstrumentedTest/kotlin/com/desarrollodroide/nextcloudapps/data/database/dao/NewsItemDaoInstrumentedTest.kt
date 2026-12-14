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
        // With a large account that is ~9,500 articles: 11.5 MB of bodies to draw previews of 100
        // characters. Measured on the emulator on the real database: 11,500,796 bytes whole against
        // 1,042,132 truncated.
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
