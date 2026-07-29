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
     * DATA-33: mueve a la raíz los feeds de una carpeta que se acaba de borrar.
     *
     * El servidor de News no borra los feeds al borrar su carpeta: los deja en la raíz. En local no
     * se hacía nada, así que se quedaban apuntando a una carpeta inexistente y **desaparecían de la
     * pantalla** — ni en su carpeta (ya no está) ni en la raíz. Volvían al siguiente sync completo,
     * pero mientras tanto el usuario creía haber borrado sus feeds.
     */
    @Query("UPDATE news_feeds SET folderId = 0 WHERE accountId = :accountId AND folderId = :folderId")
    suspend fun moveFeedsToRoot(accountId: String, folderId: Long)

    @Query("DELETE FROM news_feeds WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM news_feeds")
    suspend fun deleteAll()
}
