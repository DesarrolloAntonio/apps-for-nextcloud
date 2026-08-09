package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFeedDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.NewsItemDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Interface for News sync operations, decoupled from concrete implementation.
 */
interface NewsSyncManagerContract {
    suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean = false): Result<Int>
    suspend fun pullUpdates(accountId: String): Result<Unit>
    suspend fun performFullSync(accountId: String): Result<Unit>
    fun observePendingSyncCount(accountId: String): Flow<Int>
}

/**
 * Manages synchronization of News offline changes with the server.
 *
 * Responsibilities:
 * 1. **Push**: Send pending read/starred state changes to the API.
 * 2. **Pull**: Fetch delta updates from the server (items modified since last sync).
 * 3. **Full sync**: Push then pull in one call.
 *
 * The SyncManager does NOT own any coroutine scope — the caller (ViewModel or UseCase)
 * decides when and how often to call these functions.
 */
class NewsSyncManager(
    private val newsApi: NewsApi,
    private val newsItemDao: NewsItemDao,
    private val newsFeedDao: NewsFeedDao,
    private val newsFolderDao: NewsFolderDao
) : NewsSyncManagerContract {
    private val logger = Logger.withTag("NewsSyncManager")

    internal companion object {
        /** `type` del API de News: 0 feed, 1 carpeta, 2 favoritos, 3 todo. */
        private const val STARRED_ITEMS_TYPE = 2

        /** Tope de vueltas de [drainPendingChanges]. Ver el porqué allí. */
        const val MAX_PUSH_ROUNDS = 5
    }
    /**
     * DATA-34: UN solo cerrojo para el push y para el sync completo.
     *
     * Había dos, `syncMutex` y `pushMutex`, y cada camino cogía el suyo: un pull-to-refresh y un
     * push de fondo podían drenar **la misma cola a la vez** y subir dos veces cada cambio
     * pendiente. Con uno solo, el que llegue segundo se salta el turno, que es lo que ya hacía cada
     * camino por su cuenta.
     */
    private val syncMutex = Mutex()

    // ==================== Push ====================

    /**
     * Push all pending local state changes (read/unread/star/unstar) to the server.
     * On success, marks the items as SYNCED in Room.
     * Uses a Mutex to prevent duplicate concurrent pushes.
     *
     * @param waitForInFlight espera al push que ya esté corriendo en vez de rendirse.
     *
     * AND-727: los pushes de fondo (cambiar de feed, volver a la pantalla) se rinden si se
     * encuentran el cerrojo cogido, y está bien: el de dentro recogerá lo suyo. Pero cuando el que
     * pide es **el usuario tocando el botón**, rendirse es mentir — el `success(0)` volvía en el
     * acto, la rueda paraba y la cola seguía llena, así que el botón se quedaba ahí y volver a
     * tocarlo tampoco hacía nada. Con `waitForInFlight` el toque espera su turno y luego vuelve a
     * mirar la cola, que es lo que el usuario cree que está pidiendo.
     *
     * @return the number of items successfully synced.
     */
    override suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean): Result<Int> {
        if (waitForInFlight) {
            return syncMutex.withLock { drainPendingChanges(accountId) }
        }
        if (!syncMutex.tryLock()) {
            logger.d { "Push already in progress, skipping duplicate" }
            return Result.success(0)
        }
        return try {
            drainPendingChanges(accountId)
        } finally {
            syncMutex.unlock()
        }
    }

    /**
     * DATA-65: sube, y **vuelve a mirar** si mientras tanto ha entrado más cola.
     *
     * `pushPendingChangesInternal` trabaja sobre la foto que sacó al empezar. Si mientras sube
     * llegan filas nuevas —marcar como leído un feed grande genera cientos y tarda—, esas filas se
     * quedaban fuera: el que intentaba subirlas se encontraba el cerrojo cogido y se iba con un
     * `success(0)` sin dejar rastro, y nadie volvía a por ellas. Resultado: el botón de sincronizar
     * se quedaba encendido para siempre con cambios sin subir detrás.
     *
     * Ahora quien tiene el cerrojo no lo suelta hasta vaciar. El que se lo encuentra cogido puede
     * seguir yéndose sin hacer nada, porque sabe que el de dentro va a recoger lo suyo.
     *
     * El tope de vueltas es una red, no una optimización: si una fila no llega a pasar a `SYNCED`
     * —el compare-and-set de `DATA-15` la deja pendiente cuando el usuario la toca mientras vuela
     * la petición— seguiría saliendo en cada foto y esto giraría sin parar.
     */
    private suspend fun drainPendingChanges(accountId: String): Result<Int> {
        var total = 0
        repeat(MAX_PUSH_ROUNDS) { round ->
            val result = pushPendingChangesInternal(accountId)
            val synced = result.getOrElse { return Result.failure(it) }
            if (synced == 0) return Result.success(total)
            total += synced
            if (round == MAX_PUSH_ROUNDS - 1) {
                logger.w {
                    "Push alcanzó el tope de $MAX_PUSH_ROUNDS vueltas con cola todavía pendiente"
                }
            }
        }
        return Result.success(total)
    }

    private suspend fun pushPendingChangesInternal(accountId: String): Result<Int> {
        val pending = newsItemDao.getPendingSyncItems(accountId)
        if (pending.isEmpty()) {
            logger.d { "No pending changes to push" }
            return Result.success(0)
        }

        // DATA-31: una misma fila puede estar en dos listas a la vez (leída Y con estrella nueva).
        // Antes era imposible por construcción, y por eso se perdía uno de los dos cambios.
        val pendingRead = pending
            .filter { it.readSyncStatus == NewsReadSyncStatus.PENDING_READ }
            .map { it.id }
        val pendingUnread = pending
            .filter { it.readSyncStatus == NewsReadSyncStatus.PENDING_UNREAD }
            .map { it.id }
        val pendingStar = pending
            .filter { it.starSyncStatus == NewsStarSyncStatus.PENDING_STAR }
            .map { it.id }
        val pendingUnstar = pending
            .filter { it.starSyncStatus == NewsStarSyncStatus.PENDING_UNSTAR }
            .map { it.id }

        var synced = 0

        return try {
            if (pendingRead.isNotEmpty()) {
                logger.d { "Pushing ${pendingRead.size} PENDING_READ items" }
                newsApi.markMultipleItemsRead(pendingRead)
                // DATA-15: compare-and-set, no pisar lo que el usuario tocó mientras subíamos.
                newsItemDao.markReadSyncedIfUnchanged(pendingRead, NewsReadSyncStatus.PENDING_READ)
                synced += pendingRead.size
            }
            if (pendingUnread.isNotEmpty()) {
                logger.d { "Pushing ${pendingUnread.size} PENDING_UNREAD items" }
                newsApi.markMultipleItemsUnread(pendingUnread)
                // DATA-15: compare-and-set, no pisar lo que el usuario tocó mientras subíamos.
                newsItemDao.markReadSyncedIfUnchanged(pendingUnread, NewsReadSyncStatus.PENDING_UNREAD)
                synced += pendingUnread.size
            }
            if (pendingStar.isNotEmpty()) {
                logger.d { "Pushing ${pendingStar.size} PENDING_STAR items" }
                newsApi.markMultipleItemsStarred(pendingStar)
                // DATA-15: compare-and-set, no pisar lo que el usuario tocó mientras subíamos.
                newsItemDao.markStarSyncedIfUnchanged(pendingStar, NewsStarSyncStatus.PENDING_STAR)
                synced += pendingStar.size
            }
            if (pendingUnstar.isNotEmpty()) {
                logger.d { "Pushing ${pendingUnstar.size} PENDING_UNSTAR items" }
                newsApi.markMultipleItemsUnstarred(pendingUnstar)
                // DATA-15: compare-and-set, no pisar lo que el usuario tocó mientras subíamos.
                newsItemDao.markStarSyncedIfUnchanged(pendingUnstar, NewsStarSyncStatus.PENDING_UNSTAR)
                synced += pendingUnstar.size
            }

            logger.d { "Push complete: $synced items synced" }
            Result.success(synced)
        } catch (e: Exception) {
            logger.e(e) { "Push failed after syncing $synced items" }
            Result.failure(e)
        }
    }

    // ==================== Pull ====================

    /**
     * Pull delta updates from the server: updated items, feeds, and folders.
     * Uses `getUpdatedItems(lastModified)` for items and full refresh for feeds/folders.
     */
    override suspend fun pullUpdates(accountId: String): Result<Unit> {
        return try {
            val lastModified = newsItemDao.getMaxLastModified(accountId) ?: 0L

            if (lastModified == 0L) {
                logger.d { "No lastModified found — skipping delta pull (initial sync needed)" }
                return Result.success(Unit)
            }

            // Order matters: folders → feeds → items (same as performInitialSync)
            // because news_items has FK CASCADE to news_feeds, and REPLACE strategy
            // triggers DELETE+INSERT which cascade-deletes child items.
            // By upserting feeds BEFORE items, the cascade only deletes stale items
            // that will be re-inserted in the delta pull.

            // 1. Refresh folders first (feeds have FK to folders)
            val foldersResponse = newsApi.getFolders()
            val folderEntities = foldersResponse.folders.map { it.toEntity(accountId) }
            newsFolderDao.upsertFolders(folderEntities)
            newsFolderDao.deleteRemovedFolders(accountId, folderEntities.map { it.id })

            // 2. Refresh feeds (upsert before items to avoid cascade-deleting delta items)
            val feedsResponse = newsApi.getFeeds()
            val feedEntities = feedsResponse.feeds.map { it.toEntity(accountId) }
            newsFeedDao.upsertFeeds(feedEntities)
            newsFeedDao.deleteRemovedFeeds(accountId, feedEntities.map { it.id })

            // 3. Pull delta items last (after feeds are settled)
            logger.d { "Pulling delta: items updated since $lastModified" }
            val response = newsApi.getUpdatedItems(lastModified = lastModified)
            if (response.items.isNotEmpty()) {
                // Exclude items that have pending local changes to avoid overwriting
                // their syncStatus (PENDING_READ/UNREAD/STAR/UNSTAR → SYNCED)
                val pendingIds = newsItemDao.getPendingSyncItems(accountId).map { it.id }.toSet()
                val safeItems = response.items
                    .map { it.toEntity(accountId) }
                    .filter { it.id !in pendingIds }
                if (safeItems.isNotEmpty()) {
                    newsItemDao.upsertItems(safeItems)
                }
                logger.d { "Delta pull: upserted ${safeItems.size} items (skipped ${response.items.size - safeItems.size} with pending changes)" }
            } else {
                logger.d { "Delta pull: no updated items" }
            }

            // 4. Reconcile counts: if local counts exceed server counts,
            // mark oldest excess items as read/unstarred. This fixes stale counts when
            // the delta pull doesn't cover all state changes.
            reconcileUnreadCounts(accountId, feedEntities)
            reconcileStarredCount(accountId, feedsResponse.starredCount)

            logger.d { "Pull complete: ${folderEntities.size} folders, ${feedEntities.size} feeds" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Pull failed" }
            Result.failure(e)
        }
    }

    // ==================== Reconciliation ====================

    /**
     * Reconcile local unread counts with server-reported values.
     * For each feed where local unread (SYNCED only) exceeds the server count,
     * mark the oldest excess items as read. Items with pending sync are excluded
     * so we don't overwrite the user's local actions.
     *
     * Uses a two-step approach (fetch IDs then batch update) to avoid
     * LIMIT-in-subquery which can behave inconsistently across SQLite versions.
     */
    private suspend fun reconcileUnreadCounts(
        accountId: String,
        feedEntities: List<com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity>
    ) {
        val localCounts = newsItemDao.getUnreadCountByFeed(accountId)
            .associate { it.feedId to it.cnt }
        val serverCounts = feedEntities.associate { it.id to it.unreadCount }


        var reconciled = 0
        for ((feedId, serverCount) in serverCounts) {
            val localCount = localCounts[feedId] ?: 0
            if (localCount > serverCount) {
                // Get all unread SYNCED item IDs sorted oldest first
                val allUnreadIds = newsItemDao.getUnreadSyncedItemIds(accountId, feedId)
                // Drop the newest serverCount items → mark the rest as read
                val excessCount = allUnreadIds.size - serverCount
                if (excessCount > 0) {
                    val idsToMarkRead = allUnreadIds.take(excessCount)
                    // Batch in chunks of 500 to avoid SQLite variable limit
                    idsToMarkRead.chunked(500).forEach { chunk ->
                        newsItemDao.markItemsAsRead(chunk)
                    }
                    reconciled += idsToMarkRead.size
                    logger.d { "Reconciled feed $feedId: local=$localCount → server=$serverCount (marked ${idsToMarkRead.size} as read)" }
                }
            }
        }
        if (reconciled > 0) {
            logger.d { "Reconciliation complete: marked $reconciled items as read across feeds" }
        }
    }

    /**
     * DATA-32: quitar favoritos **por identidad**, nunca por antigüedad.
     *
     * Antes esto comparaba dos números —cuántos favoritos tengo yo, cuántos dice el servidor— y si
     * el mío era mayor **des-favoriteaba los N más antiguos**. El contador dice *cuántos*, no
     * *cuáles*: la lista de favoritos de alguien es algo que ha ido curando a mano, y la app la
     * recortaba por fecha a la primera discrepancia. Y discrepancias hay muchas e inocentes: un
     * artículo purgado en el servidor, un pull parcial, un feed borrado.
     *
     * Ahora se pide la lista de verdad (`type = 2` es "starred" en el API de News) y sólo se quita
     * la estrella a lo que el servidor efectivamente ya no tiene. Con tres frenos: si la petición
     * falla no se toca nada, si lo que llega no cuadra con el contador del servidor tampoco (era
     * una respuesta parcial), y nunca se tocan las filas con cambios pendientes de subir.
     */
    private suspend fun reconcileStarredCount(accountId: String, serverStarredCount: Int) {
        val localStarredIds = newsItemDao.getStarredSyncedItemIds(accountId)
        if (localStarredIds.size <= serverStarredCount) return

        val serverStarredIds = try {
            newsApi.getItems(batchSize = -1, type = STARRED_ITEMS_TYPE, getRead = true)
                .items.map { it.id }.toSet()
        } catch (e: Exception) {
            logger.w(e) { "No se pudo leer la lista de favoritos; no se quita ninguna estrella" }
            return
        }

        // Una respuesta a medias haría que pareciera que el usuario ha des-favoriteado media lista.
        if (serverStarredIds.size != serverStarredCount) {
            logger.w {
                "La lista de favoritos (${serverStarredIds.size}) no cuadra con el contador del " +
                    "servidor ($serverStarredCount): respuesta parcial, no se toca nada"
            }
            return
        }

        val idsToUnstar = localStarredIds.filter { it !in serverStarredIds }
        if (idsToUnstar.isNotEmpty()) {
            idsToUnstar.chunked(500).forEach { chunk ->
                newsItemDao.unstarItems(chunk)
            }
            logger.d { "Reconciled starred: ${idsToUnstar.size} ya no están en el servidor" }
        }
    }

    // ==================== Full sync ====================

    /**
     * Perform a full sync cycle: push pending changes first, then pull updates.
     * This is the recommended method for regular sync triggers (pull-to-refresh, periodic).
     */
    override suspend fun performFullSync(accountId: String): Result<Unit> {
        if (!syncMutex.tryLock()) {
            logger.d { "Sync already in progress, skipping duplicate for account $accountId" }
            return Result.success(Unit)
        }
        return try {
            logger.d { "Starting full sync for account $accountId" }

            // 1. Push local changes first (so the server has our state before we pull)
            // Interna (sin cerrojo): performFullSync ya tiene el syncMutex cogido.
            val pushResult = pushPendingChangesInternal(accountId)
            if (pushResult.isFailure) {
                logger.w { "Push failed, continuing with pull anyway" }
                // We still pull even if push fails — user should see latest server state
            }

            // 2. Pull server updates
            val pullResult = pullUpdates(accountId)
            if (pullResult.isFailure) {
                return pullResult
            }

            logger.d { "Full sync complete" }
            Result.success(Unit)
        } finally {
            syncMutex.unlock()
        }
    }

    // ==================== Observable state ====================

    /**
     * Observe the count of items pending sync (not yet pushed to server).
     */
    override fun observePendingSyncCount(accountId: String): Flow<Int> {
        return newsItemDao.observePendingSyncCount(accountId)
    }
}
