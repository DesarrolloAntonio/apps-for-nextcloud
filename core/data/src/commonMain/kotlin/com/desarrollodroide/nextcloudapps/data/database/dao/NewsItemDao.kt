package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * Projection for unread count per feed, used by reconciliation queries.
 */
data class FeedUnreadCount(
    val feedId: Long,
    val cnt: Int
)

@Dao
interface NewsItemDao {

    // === Observe (source of truth for UI) ===

    /**
     * Las listas de TODA la cuenta traen el cuerpo **recortado**.
     *
     * QA-A13-04: `SELECT *` sobre las tres consultas globales se traía el `body` entero de cada
     * artículo: con la cuenta real son ~9.500 artículos y unos 50 MB de cuerpos en memoria, para
     * pintar una vista previa de 100 caracteres. 500 bytes sobran para esa vista previa incluso
     * quitando etiquetas HTML. El detalle **no** usa esta fila: `selectItem` va a buscar el
     * artículo entero por id (ver `NewsViewModel.selectItem`).
     */
    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId ORDER BY pubDate DESC")
    fun observeAllItems(accountId: String): Flow<List<NewsItemEntity>>

    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND unread = 1 ORDER BY pubDate DESC")
    fun observeUnreadItems(accountId: String): Flow<List<NewsItemEntity>>

    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND starred = 1 ORDER BY pubDate DESC")
    fun observeStarredItems(accountId: String): Flow<List<NewsItemEntity>>

    /**
     * Feed y carpeta, recortados igual que las globales: un feed solo puede pesar lo mismo. Con la
     * cuenta real dos feeds tienen ~5.400 y ~11.900 artículos y 43 MB de cuerpos cada uno; el
     * `SELECT *` reventaba el heap de 256 MB del Pixel 6a al abrirlos (OOM en `nativeGetText`).
     */
    @Query("SELECT id, guid, guidHash, url, title, author, pubDate, substr(body, 1, 500) AS body, enclosureMime, enclosureLink, mediaThumbnail, mediaDescription, feedId, unread, starred, lastModified, fingerprint, rtl, accountId, cachedAt, readSyncStatus, starSyncStatus FROM news_items WHERE accountId = :accountId AND feedId = :feedId ORDER BY pubDate DESC")
    fun observeItemsByFeed(accountId: String, feedId: Long): Flow<List<NewsItemEntity>>

    @Query("""
        SELECT ni.id, ni.guid, ni.guidHash, ni.url, ni.title, ni.author, ni.pubDate,
            substr(ni.body, 1, 500) AS body, ni.enclosureMime, ni.enclosureLink, ni.mediaThumbnail,
            ni.mediaDescription, ni.feedId, ni.unread, ni.starred, ni.lastModified, ni.fingerprint, ni.rtl,
            ni.accountId, ni.cachedAt, ni.readSyncStatus, ni.starSyncStatus
        FROM news_items ni
        INNER JOIN news_feeds nf ON ni.feedId = nf.id AND ni.accountId = nf.accountId
        WHERE ni.accountId = :accountId AND nf.folderId = :folderId
        ORDER BY ni.pubDate DESC
    """)
    fun observeItemsByFolder(accountId: String, folderId: Long): Flow<List<NewsItemEntity>>

    // === Single item ===

    @Query("SELECT * FROM news_items WHERE id = :itemId AND accountId = :accountId")
    suspend fun getItemById(itemId: Long, accountId: String): NewsItemEntity?

    // === Upsert from server ===

    @Upsert
    suspend fun upsertItems(items: List<NewsItemEntity>)

    // === Local state operations (optimistic update) ===

    // DATA-31: cada operación toca SÓLO su columna. Marcar leído ya no puede borrar una estrella
    // pendiente de subir, ni al revés.

    @Query("UPDATE news_items SET unread = :unread, readSyncStatus = :syncStatus WHERE id = :itemId")
    suspend fun updateReadStatus(itemId: Long, unread: Boolean, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET starred = :starred, starSyncStatus = :syncStatus WHERE id = :itemId")
    suspend fun updateStarredStatus(itemId: Long, starred: Boolean, syncStatus: NewsStarSyncStatus)

    @Query("UPDATE news_items SET unread = :unread, readSyncStatus = :syncStatus WHERE id IN (:itemIds)")
    suspend fun updateMultipleReadStatus(itemIds: List<Long>, unread: Boolean, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET starred = :starred, starSyncStatus = :syncStatus WHERE id IN (:itemIds)")
    suspend fun updateMultipleStarredStatus(itemIds: List<Long>, starred: Boolean, syncStatus: NewsStarSyncStatus)

    /**
     * DATA-15: marca SYNCED **sólo si la fila sigue en el estado que se subió**.
     *
     * El push tarda: se leen los pendientes, se llama al servidor y después se marcan como
     * sincronizados. Si en esa ventana el usuario vuelve a tocar el artículo —lo marca como no
     * leído, o le da a la estrella—, su fila pasa a `PENDING_UNREAD`/`PENDING_STAR`… y el marcado a
     * ciegas de después la ponía **SYNCED igualmente**, borrando el cambio nuevo: nunca se subía y
     * al siguiente pull el servidor lo revertía en pantalla. La condición `AND syncStatus = :expected`
     * es un compare-and-set: si alguien cambió la fila mientras volábamos, no se toca y se queda
     * pendiente para el siguiente push.
     */
    @Query("UPDATE news_items SET readSyncStatus = :newStatus WHERE id IN (:itemIds) AND readSyncStatus = :expected")
    suspend fun markReadSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsReadSyncStatus,
        newStatus: NewsReadSyncStatus = NewsReadSyncStatus.SYNCED
    )

    /** La pareja de [markReadSyncedIfUnchanged] para el eje de favoritos (DATA-15 + DATA-31). */
    @Query("UPDATE news_items SET starSyncStatus = :newStatus WHERE id IN (:itemIds) AND starSyncStatus = :expected")
    suspend fun markStarSyncedIfUnchanged(
        itemIds: List<Long>,
        expected: NewsStarSyncStatus,
        newStatus: NewsStarSyncStatus = NewsStarSyncStatus.SYNCED
    )

    @Query("UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus WHERE accountId = :accountId AND unread = 1 AND id <= :newestItemId")
    suspend fun markAllAsRead(accountId: String, newestItemId: Long, syncStatus: NewsReadSyncStatus)

    /**
     * Marca leídos **exactamente** estos artículos.
     *
     * QA-A4-01: en *Starred* y en una búsqueda no hay feed ni carpeta, así que «marcar todo leído»
     * caía en [markAllAsRead], que corta por id sobre TODA la cuenta — y el diálogo prometía
     * «every article in "Starred"». Sin vuelta atrás. Aquí la lista de ids ES el alcance.
     */
    @Query("UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus WHERE accountId = :accountId AND unread = 1 AND id IN (:itemIds)")
    suspend fun marcarLeidosPendientes(accountId: String, itemIds: List<Long>, syncStatus: NewsReadSyncStatus)

    @Query("UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus WHERE accountId = :accountId AND feedId = :feedId AND unread = 1 AND id <= :newestItemId")
    suspend fun markFeedAsRead(accountId: String, feedId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus)

    @Query("""
        UPDATE news_items SET unread = 0, readSyncStatus = :syncStatus
        WHERE accountId = :accountId AND unread = 1 AND id <= :newestItemId
        AND feedId IN (SELECT id FROM news_feeds WHERE accountId = :accountId AND folderId = :folderId)
    """)
    suspend fun markFolderAsRead(accountId: String, folderId: Long, newestItemId: Long, syncStatus: NewsReadSyncStatus)

    // === Sync queries ===

    @Query("SELECT MAX(lastModified) FROM news_items WHERE accountId = :accountId")
    suspend fun getMaxLastModified(accountId: String): Long?

    /** El artículo más antiguo guardado: desde ahí sigue [NewsRepository.fetchOlderItems] (QA17-02-06). */
    @Query("SELECT MIN(id) FROM news_items WHERE accountId = :accountId")
    suspend fun getMinItemId(accountId: String): Long?

    /** DATA-31: pendiente es tener algo por subir en **cualquiera** de los dos ejes. */
    @Query("""
        SELECT * FROM news_items
        WHERE accountId = :accountId AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    suspend fun getPendingSyncItems(accountId: String): List<NewsItemEntity>

    @Query("""
        SELECT COUNT(*) FROM news_items
        WHERE accountId = :accountId AND (readSyncStatus != 'SYNCED' OR starSyncStatus != 'SYNCED')
    """)
    fun observePendingSyncCount(accountId: String): Flow<Int>

    // === Counts ===

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND unread = 1")
    fun observeUnreadCount(accountId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND starred = 1")
    fun observeStarredCount(accountId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND feedId = :feedId AND unread = 1")
    fun observeUnreadCountByFeed(accountId: String, feedId: Long): Flow<Int>

    // === Reconciliation ===

    /**
     * Get the count of locally unread items per feed (excluding items with pending sync).
     * Used to reconcile local counts with server-reported unreadCount.
     */
    @Query("""
        SELECT feedId, COUNT(*) AS cnt
        FROM news_items
        WHERE accountId = :accountId AND unread = 1 AND readSyncStatus = 'SYNCED'
        GROUP BY feedId
    """)
    suspend fun getUnreadCountByFeed(accountId: String): List<FeedUnreadCount>

    /**
     * Get IDs of unread SYNCED items for a feed, ordered oldest first.
     * Used by SyncManager to compute which items to mark as read during reconciliation.
     */
    @Query("""
        SELECT id FROM news_items
        WHERE accountId = :accountId AND feedId = :feedId AND unread = 1 AND readSyncStatus = 'SYNCED'
        ORDER BY pubDate ASC
    """)
    suspend fun getUnreadSyncedItemIds(accountId: String, feedId: Long): List<Long>

    /**
     * Mark specific items as read (used by reconciliation).
     */
    @Query("UPDATE news_items SET unread = 0 WHERE id IN (:itemIds)")
    suspend fun markItemsAsRead(itemIds: List<Long>)

    /**
     * Get total count of locally starred SYNCED items.
     */
    @Query("SELECT COUNT(*) FROM news_items WHERE accountId = :accountId AND starred = 1 AND starSyncStatus = 'SYNCED'")
    suspend fun getSyncedStarredCount(accountId: String): Int

    /**
     * Get IDs of starred SYNCED items, ordered oldest first.
     * Used by SyncManager to compute which items to unstar during reconciliation.
     */
    @Query("""
        SELECT id FROM news_items
        WHERE accountId = :accountId AND starred = 1 AND starSyncStatus = 'SYNCED'
        ORDER BY pubDate ASC
    """)
    suspend fun getStarredSyncedItemIds(accountId: String): List<Long>

    /**
     * Unstar specific items (used by reconciliation).
     */
    @Query("UPDATE news_items SET starred = 0 WHERE id IN (:itemIds)")
    suspend fun unstarItems(itemIds: List<Long>)

    // === Cleanup ===

    @Query("DELETE FROM news_items WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM news_items")
    suspend fun deleteAll()
}
