package com.desarrollodroide.nextcloudapps.data.database.dao

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.NewsDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `moveFeedsToRoot` against a REAL database.
 *
 * Real Room is needed: the foreign key of `news_feeds.folderId` only exists here, and it is exactly
 * what used to break. With the fake DAO in `commonTest` the failure does not show.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NewsFeedDaoInstrumentedTest {

    private lateinit var database: NewsDatabase
    private lateinit var feedDao: NewsFeedDao
    private lateinit var folderDao: NewsFolderDao

    private val account = "alice@https://cloud.test.com"

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder<NewsDatabase>(context = context)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        feedDao = database.newsFeedDao()
        folderDao = database.newsFolderDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun feedsOfDeletedFolderStayAtTheRoot() = runTest {
        // This used to set `folderId = 0`, and there is no folder 0: SQLite rejected the write
        // ("FOREIGN KEY constraint failed") AFTER the server had already deleted the folder, so the feeds
        // kept pointing at a nonexistent folder and disappeared from the screen. And even if it went
        // through, the root is drawn with `folderId == null`.
        folderDao.upsertFolders(listOf(NewsFolderEntity(id = 7, name = "Technology", accountId = account)))
        feedDao.upsertFeeds(listOf(feed(id = 1, folderId = 7), feed(id = 2, folderId = 7)))

        feedDao.moveFeedsToRoot(account, folderId = 7)

        val feeds = feedDao.getFeeds(account)
        assertEquals(2, feeds.size)
        feeds.forEach { assertNull("the root is NULL, not 0", it.folderId) }
    }

    @Test
    fun feedsOfOtherFoldersAreNotTouched() = runTest {
        // The negative pair: without this, "they stay at the root" would pass just the same with code that
        // emptied the folder of ALL the account's feeds.
        folderDao.upsertFolders(
            listOf(
                NewsFolderEntity(id = 7, name = "Technology", accountId = account),
                NewsFolderEntity(id = 8, name = "Android", accountId = account)
            )
        )
        feedDao.upsertFeeds(listOf(feed(id = 1, folderId = 7), feed(id = 2, folderId = 8)))

        feedDao.moveFeedsToRoot(account, folderId = 7)

        val feeds = feedDao.getFeeds(account).associateBy { it.id }
        assertNull(feeds.getValue(1L).folderId)
        assertEquals(8L, feeds.getValue(2L).folderId)
    }

    private fun feed(id: Long, folderId: Long?) = NewsFeedEntity(
        id = id,
        url = "https://example.com/$id/rss",
        title = "Feed $id",
        faviconLink = null,
        added = 0,
        folderId = folderId,
        unreadCount = 0,
        ordering = 0,
        link = null,
        pinned = false,
        updateErrorCount = 0,
        lastUpdateError = null,
        accountId = account
    )
}
