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

    @Query("SELECT * FROM news_feeds WHERE accountId = :accountId")
    suspend fun getFeeds(accountId: String): List<NewsFeedEntity>

    @Upsert
    suspend fun upsertFeeds(feeds: List<NewsFeedEntity>)

    @Query("DELETE FROM news_feeds WHERE accountId = :accountId AND id NOT IN (:serverIds)")
    suspend fun deleteRemovedFeeds(accountId: String, serverIds: List<Long>)

    /**
     * Moves to the root the feeds of a folder that has just been deleted.
     *
     * The News server does not delete the feeds when their folder is deleted: it leaves them at the root.
     * Pointing at a folder that does not exist, they would not be drawn anywhere.
     *
     * The root is NULL and not 0: the column has a foreign key to `news_folders`, and no folder 0 exists.
     */
    @Query("UPDATE news_feeds SET folderId = NULL WHERE accountId = :accountId AND folderId = :folderId")
    suspend fun moveFeedsToRoot(accountId: String, folderId: Long)

    @Query("DELETE FROM news_feeds")
    suspend fun deleteAll()
}
