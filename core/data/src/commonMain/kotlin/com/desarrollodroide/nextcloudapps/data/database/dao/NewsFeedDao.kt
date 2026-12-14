package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsFeedDao {

    /**
     * Observe feeds with unreadCount computed from news_items table.
     * This ensures the count is always in sync with local item changes
     * (scroll-mark-as-read, toggle read, mark all read, etc.).
     * Columns are listed explicitly to avoid f.unreadCount shadowing the computed value.
     */
    @Query("""
        SELECT f.id, f.url, f.title, f.faviconLink, f.added, f.folderId,
               COALESCE(i.cnt, 0) AS unreadCount,
               f.ordering, f.link, f.pinned, f.updateErrorCount,
               f.lastUpdateError, f.accountId, f.cachedAt
        FROM news_feeds f
        LEFT JOIN (
            SELECT feedId, COUNT(*) AS cnt
            FROM news_items
            WHERE unread = 1 AND accountId = :accountId
            GROUP BY feedId
        ) i ON f.id = i.feedId
        WHERE f.accountId = :accountId
        ORDER BY f.title ASC
    """)
    fun observeFeeds(accountId: String): Flow<List<NewsFeedEntity>>

    @Query("""
        SELECT f.id, f.url, f.title, f.faviconLink, f.added, f.folderId,
               COALESCE(i.cnt, 0) AS unreadCount,
               f.ordering, f.link, f.pinned, f.updateErrorCount,
               f.lastUpdateError, f.accountId, f.cachedAt
        FROM news_feeds f
        LEFT JOIN (
            SELECT feedId, COUNT(*) AS cnt
            FROM news_items
            WHERE unread = 1 AND accountId = :accountId
            GROUP BY feedId
        ) i ON f.id = i.feedId
        WHERE f.accountId = :accountId AND f.folderId = :folderId
        ORDER BY f.title ASC
    """)
    fun observeFeedsByFolder(accountId: String, folderId: Long): Flow<List<NewsFeedEntity>>

    @Query("SELECT * FROM news_feeds WHERE accountId = :accountId")
    suspend fun getFeeds(accountId: String): List<NewsFeedEntity>

    @Upsert
    suspend fun upsertFeeds(feeds: List<NewsFeedEntity>)

    @Query("DELETE FROM news_feeds WHERE accountId = :accountId AND id NOT IN (:serverIds)")
    suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>)

    /**
     * Moves to the root the feeds of a folder that has just been deleted.
     *
     * The News server does not delete the feeds when their folder is deleted: it leaves them at the
     * root. Locally nothing was done, so they kept pointing at a folder that no longer existed and
     * **disappeared from the screen**: neither in their folder (gone) nor at the root. They came back
     * on the next full sync, but meanwhile the user believed they had deleted their feeds.
     *
     * It must not set `folderId = 0`: the column has a foreign key to `news_folders` and no folder 0
     * exists, so SQLite rejects the write ("FOREIGN KEY constraint failed") **after** the server has
     * already deleted the folder. And even if it went through, the root is drawn with
     * `folderId == null`, so the feeds would still not show. The root is NULL.
     */
    @Query("UPDATE news_feeds SET folderId = NULL WHERE accountId = :accountId AND folderId = :folderId")
    suspend fun moveFeedsToRoot(accountId: String, folderId: Long)

    @Query("DELETE FROM news_feeds WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM news_feeds")
    suspend fun deleteAll()
}
