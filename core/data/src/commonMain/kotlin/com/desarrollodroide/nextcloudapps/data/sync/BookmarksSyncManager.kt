package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateFolderRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.RenameTagRequest
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.peticionConLoPendiente
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex

/**
 * Sync of Bookmarks offline changes with the server. Mirrors [NotesSyncManager]'s contract;
 * F3 of docs/OFFLINE_FIRST_WRITES_PLAN.md.
 *
 * - **Push** is *blind* last-write-wins (plan §5) — bookmarks/folders carry no If-Match etag, so
 *   there is no deferred 412/CONFLICT like Notes. Order is **folders → bookmarks** (a bookmark can
 *   live inside a folder created offline), mirroring Deck's board→stack→card dependency order.
 *   - CREATE dedups bookmarks by url (no server idempotency key) so a create that reached the
 *     server before a crash is ADOPTED, not duplicated.
 *   - When a folder's temporary id is reconciled to the real one, the **logical FKs** that pointed
 *     at it are rewritten: the `folders` CSV of bookmarks and the `parentFolder` of subfolders
 *     (gotcha Bookmarks, plan §4 point 4).
 *   - A bookmark CREATE whose `folders` CSV still references an unsynced temp folder id is
 *     deferred to a later round (plan §4 point 2).
 *   - DELETE of a bookmark detaches it from every parent folder (server-side trash), reading the
 *     folder ids from the LOCAL `folders` CSV (no online GET).
 * - **Pull**: refresh from the server, never overwriting rows with unsynced local changes
 *   (anti-clobber, plan §5).
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. `tryLock`
 * deduplicates concurrent runs — critical for CREATE, where a double push = a duplicate.
 *
 * Scope note (F3.3): bookmarks + folders + tags are drained here. Tags have no CREATE (they exist
 * by being assigned to a bookmark), so only RENAME (PENDING_UPDATE, carrying the original name in
 * `pendingOldName`) and DELETE (PENDING_DELETE) replay — after bookmarks, so an offline-created
 * bookmark carrying the tag reaches the server before the rename/delete fires.
 */
interface BookmarksSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /**
     * Motivos de los envíos que el servidor RECHAZÓ en el último push, para que la UI pueda
     * contarlo. `pushPending` devuelve cuántos elementos subieron, y hasta ahora los que fallaban
     * solo dejaban un `logger.e`: el usuario veía «todo bien» mientras su carpeta se quedaba en la
     * cola reintentándose para siempre. Vacía = el push fue limpio.
     */
    val lastPushErrors: List<String>
    suspend fun pullUpdates(account: NextcloudAccount): Result<Unit>
    suspend fun performFullSync(account: NextcloudAccount): Result<Unit>
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>
    /** F22 (QA 2026-11-13): qué marcadores esperan a subir, para marcarlos en la lista como Notes. */
    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> =
        kotlinx.coroutines.flow.flowOf(emptySet())
}

class BookmarksSyncManager(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao
) : BookmarksSyncManagerContract {
    private val logger = Logger.withTag("BookmarksSyncManager")
    private val syncMutex = Mutex()
    private val pushMutex = Mutex()

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    private fun BookmarkEntity.tagList(): List<String> =
        if (tags.isBlank()) emptyList() else tags.split("|")

    private fun BookmarkEntity.folderList(): List<Int> =
        if (folders.isBlank()) emptyList() else folders.split("|").mapNotNull { it.toIntOrNull() }

    /** A temp id is a not-yet-synced offline create; -1 is the root sentinel, not a temp id. */
    private fun Int.isUnsyncedTempId(): Boolean = this < 0 && this != -1

    // ==================== Push ====================

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        if (!pushMutex.tryLock()) {
            logger.d { "Push already in progress, skipping duplicate" }
            return Result.success(0)
        }
        return try {
            pushPendingInternal(account)
        } finally {
            pushMutex.unlock()
        }
    }

    private val _lastPushErrors = mutableListOf<String>()
    override val lastPushErrors: List<String> get() = _lastPushErrors.toList()

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        var synced = 0
        _lastPushErrors.clear()
        // Folders first so a bookmark inside an offline-created folder finds a real parent id.
        synced += pushPendingFolders(id)
        // Bookmarks next — their `folders` CSV now references real ids (rewritten above).
        synced += pushPendingBookmarks(id)
        // Tags last — a rename/delete replays only after any offline-created bookmark carrying the
        // tag has itself reached the server (bookmark CREATE above already sends its tag CSV).
        synced += pushPendingTags(id)
        logger.d { "Push complete: $synced items synced" }
        return Result.success(synced)
    }

    // -------------------- Folders --------------------

    private suspend fun pushPendingFolders(id: String): Int {
        val pending = bookmarkFolderDao.getPendingFolders(id)
        if (pending.isEmpty()) return 0
        var synced = 0

        // La que el repositorio está creando ahora mismo no es nuestra (ver InFlightCreates): crear
        // una carpeta con red la duplicaba en el servidor, 2 de 2 veces (QA 2026-11-13, F1).
        pending.filter {
            it.syncStatus == BookmarksSyncStatus.PENDING_CREATE &&
                !InFlightCreates.isInFlight(InFlightCreates.BOOKMARK_FOLDERS, it.id)
        }.forEach { folder ->
            // Defer if the parent is itself an offline folder not yet on the server.
            if (folder.parentFolder.isUnsyncedTempId()) return@forEach
            try {
                val real = bookmarksApi.createFolder(
                    CreateFolderRequest(title = folder.title, parentFolder = folder.parentFolder).toDTO()
                ).item?.toDomain()
                if (real != null) {
                    val tempId = folder.id
                    bookmarkFolderDao.replacePendingFolder(tempId, id, real.toEntity(id))
                    rewriteFolderReferences(id, tempId, real.id)
                    synced++
                }
            } catch (e: Exception) {
                // Un rechazo del servidor aquí es DETERMINISTA: el caso real que lo destapó es
                // crear una subcarpeta dentro de una carpeta COMPARTIDA por otro usuario — la API
                // responde 400 «Could not find parent folder» porque busca el padre en el árbol de
                // quien llama. Reintentarlo en cada arranque no lo va a arreglar nunca, así que lo
                // mínimo es que deje de ser invisible: el usuario tiene una carpeta que solo existe
                // en su móvil y nadie se lo había dicho.
                logger.e(e) { "Failed to push created folder ${folder.id}" }
                _lastPushErrors += "Couldn't create the folder \"${folder.title}\" on the server: ${e.message}"
            }
        }

        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.forEach { folder ->
            try {
                bookmarksApi.updateFolder(
                    folder.id,
                    UpdateFolderRequest(title = folder.title, parentFolder = folder.parentFolder).toDTO()
                )
                bookmarkFolderDao.markFolderAsSynced(folder.id, id)
                synced++
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated folder ${folder.id}" }
            }
        }

        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_DELETE }.forEach { folder ->
            try {
                bookmarksApi.deleteFolder(folder.id)
                bookmarkFolderDao.deleteFolder(folder.id, id)
                synced++
            } catch (e: HttpException) {
                if (e.statusCode == 404) {
                    bookmarkFolderDao.deleteFolder(folder.id, id)
                    synced++
                } else {
                    logger.e(e) { "Failed to push deleted folder ${folder.id} (${e.statusCode})" }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted folder ${folder.id}" }
            }
        }
        return synced
    }

    /**
     * After a folder's temp id is reconciled to a real one, rewrite the logical FKs that pointed at
     * it: the `folders` CSV of bookmarks and the `parentFolder` of subfolders. Keeps each row's
     * syncStatus untouched, so an offline bookmark stays PENDING_CREATE (and is pushed afterwards
     * with the real folder id).
     */
    private suspend fun rewriteFolderReferences(id: String, tempId: Int, realId: Int) {
        bookmarkDao.getAllBookmarks(id).forEach { bm ->
            val folders = bm.folderList()
            if (tempId in folders) {
                val rewritten = folders.map { if (it == tempId) realId else it }.joinToString("|")
                bookmarkDao.upsertBookmark(bm.copy(folders = rewritten))
            }
        }
        bookmarkFolderDao.getFolders(id).forEach { sub ->
            if (sub.parentFolder == tempId) {
                bookmarkFolderDao.upsertFolder(sub.copy(parentFolder = realId))
            }
        }
    }

    // -------------------- Bookmarks --------------------

    private suspend fun pushPendingBookmarks(id: String): Int {
        val pending = bookmarkDao.getPendingBookmarks(id)
        if (pending.isEmpty()) return 0
        var synced = 0

        // CREATE: temp-id rows. Se POSTean siempre: el servidor de Bookmarks no duplica por URL —un
        // POST con una URL que ya tiene ACTUALIZA ese marcador (título y descripción del POST,
        // carpetas sumadas; medido contra el NAS el 2026-09-21)—, así que reintentar un POST cuya
        // respuesta se perdió es idempotente.
        //
        // QA17-07b-06: antes se «adoptaba» el marcador del servidor con la misma URL en vez de
        // POSTear. Si esa URL la había añadido otro desde la web mientras no había red, lo creado
        // aquí —título, descripción, etiquetas, carpeta— no se subía nunca y el siguiente refresco
        // lo borraba del móvil (medido).
        val creates = pending.filter {
            // La que el repositorio está subiendo ahora mismo no es nuestra (ver InFlightCreates).
            it.syncStatus == BookmarksSyncStatus.PENDING_CREATE &&
                !InFlightCreates.isInFlight(InFlightCreates.BOOKMARKS, it.id)
        }
        if (creates.isNotEmpty()) {
            creates.forEach { bm ->
                // Defer if this bookmark still lives in an offline folder not yet on the server.
                if (bm.folderList().any { it.isUnsyncedTempId() }) return@forEach
                try {
                    val real = bookmarksApi.createBookmark(
                        CreateBookmarkRequest(
                            url = bm.url,
                            title = bm.title,
                            description = bm.description,
                            tags = bm.tagList(),
                            folders = bm.folderList().ifEmpty { listOf(-1) }
                        ).toDTO()
                    ).item?.toDomain()
                    if (real != null) {
                        val reconciled = real.toEntity(id).copy(
                            folders = bm.folderList().ifEmpty { real.folders }.joinToString("|")
                        )
                        bookmarkDao.replacePendingBookmark(bm.id, id, reconciled)
                        synced++
                    }
                } catch (e: Exception) {
                    logger.e(e) { "Failed to push created bookmark ${bm.id}" }
                }
            }
        }

        // UPDATE: sólo los campos que el usuario tocó sin red.
        //
        // QA17-07-02: antes se mandaba la fila entera («blind push, last-write-wins local») y, como el
        // PUT de Bookmarks es parcial, eso **borraba** en el servidor lo que se hubiera escrito desde
        // la web mientras tanto: editar el título sin red dejaba la descripción vacía (medido). Lo que
        // se encoló con una versión anterior no trae `pendingFields` y se manda entero, como antes.
        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.forEach { bm ->
            try {
                bookmarksApi.updateBookmark(bm.id, bm.peticionConLoPendiente().toDTO())
                bookmarkDao.markBookmarkAsSynced(bm.id, id)
                synced++
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated bookmark ${bm.id}" }
            }
        }

        // DELETE: soft-deleted rows: detach from every parent folder (server-side trash), reading
        // the folder ids from the local CSV. 404 means it's already gone → continue.
        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_DELETE }.forEach { bm ->
            try {
                val folderIds = bm.folderList().ifEmpty { listOf(-1) }
                for (folderId in folderIds) {
                    try {
                        bookmarksApi.removeBookmarkFromFolder(folderId, bm.id)
                    } catch (e: HttpException) {
                        if (e.statusCode != 404) throw e
                    }
                }
                bookmarkDao.deleteBookmark(bm.id, id)
                synced++
            } catch (e: Exception) {
                val http = e as? HttpException
                if (http != null && http.statusCode in 400..499 && http.statusCode !in setOf(401, 408, 429)) {
                    // Rechazo determinista (p. ej. carpeta ajena de sólo lectura → 400): reintentarlo
                    // no lo arregla. Sale de la cola y el marcador vuelve (autopass 2026-10-07).
                    bookmarkDao.upsertBookmark(bm.copy(syncStatus = BookmarksSyncStatus.SYNCED))
                    _lastPushErrors += "Couldn't delete \"${bm.title}\": the server refused it (${http.statusCode})"
                }
                logger.e(e) { "Failed to push deleted bookmark ${bm.id}" }
            }
        }
        return synced
    }

    // -------------------- Tags (F3.3) --------------------

    /**
     * Drain offline tag mutations. No CREATE (a tag exists by being on a bookmark). RENAME sends
     * `renameTag(pendingOldName, name)`; DELETE sends `deleteTag(pendingOldName ?: name)` — the
     * `pendingOldName` matters when a tag was renamed offline and then deleted before the rename
     * drained (the server still knows it by its original name). 404 = the tag was never on the
     * server (it lived only on offline-created bookmarks) → treat as done.
     */
    private suspend fun pushPendingTags(id: String): Int {
        val pending = bookmarkTagDao.getPendingTags(id)
        if (pending.isEmpty()) return 0
        var synced = 0

        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.forEach { tag ->
            val oldName = tag.pendingOldName ?: return@forEach // no original name → nothing to rename
            try {
                bookmarksApi.renameTag(oldName, RenameTagRequest(name = tag.name).toDTO())
                bookmarkTagDao.markTagAsSynced(tag.name, id)
                synced++
            } catch (e: HttpException) {
                if (e.statusCode == 404) {
                    bookmarkTagDao.markTagAsSynced(tag.name, id)
                    synced++
                } else {
                    logger.e(e) { "Failed to push renamed tag ${tag.name} (${e.statusCode})" }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push renamed tag ${tag.name}" }
            }
        }

        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_DELETE }.forEach { tag ->
            val serverName = tag.pendingOldName ?: tag.name
            try {
                bookmarksApi.deleteTag(serverName)
                bookmarkTagDao.deleteTag(tag.name, id)
                synced++
            } catch (e: HttpException) {
                if (e.statusCode == 404) {
                    bookmarkTagDao.deleteTag(tag.name, id)
                    synced++
                } else {
                    logger.e(e) { "Failed to push deleted tag ${tag.name} (${e.statusCode})" }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted tag ${tag.name}" }
            }
        }
        return synced
    }

    /**
     * Todos los marcadores del servidor, **por páginas**.
     *
     * QA-A3-01: esto pedía `limit = 1000` de una vez y el servidor contesta **HTTP 500 con
     * cualquier `limit` por encima de 500** (comprobado contra el NAS el 2026-09-11/12: 500 → 200,
     * 501 → 500). O sea que el pull de Bookmarks fallaba SIEMPRE y la deduplicación al crear se
     * quedaba sin lista de gemelos —y se apagaba en silencio, porque su `catch` devuelve una lista
     * vacía—, así que un marcador creado sin red podía duplicarse.
     */
    private suspend fun todosLosMarcadoresDelServidor(): List<Bookmark> {
        val porPagina = 500
        val todos = mutableListOf<Bookmark>()
        var pagina = 0
        while (true) {
            val lote = bookmarksApi.getBookmarks(page = pagina, limit = porPagina)
                .data?.map { it.toDomain() } ?: emptyList()
            todos += lote
            // Página corta = última. Y un tope por si el servidor ignorase `page` y devolviera
            // siempre lo mismo: mejor una lista incompleta que un bucle infinito.
            if (lote.size < porPagina || pagina >= 40) break
            pagina++
        }
        return todos
    }

    // ==================== Pull ====================

    override suspend fun pullUpdates(account: NextcloudAccount): Result<Unit> {
        val id = accountId(account)
        return try {
            val server = todosLosMarcadoresDelServidor()
            // Anti-clobber: never overwrite a row with unsynced local changes (PENDING_*).
            val protected = bookmarkDao.getAllBookmarks(id)
                .filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
                .map { it.id }
                .toSet()
            // Also protect bookmarks carrying a tag whose rename/delete is still pending (F3.3): the
            // CSV was rewritten optimistically on a row that stays SYNCED, so a blind pull would
            // revert it. The server still reports the tag by its pre-rename name (pendingOldName).
            val dirtyTags = bookmarkTagDao.getPendingTags(id).mapNotNull { row ->
                when (row.syncStatus) {
                    BookmarksSyncStatus.PENDING_UPDATE -> row.pendingOldName
                    BookmarksSyncStatus.PENDING_DELETE -> row.pendingOldName ?: row.name
                    else -> null
                }
            }.toSet()
            val safe = server
                .filter { it.id !in protected && it.tags.none { t -> t in dirtyTags } }
                .map { it.toEntity(id) }
            if (safe.isNotEmpty()) {
                bookmarkDao.upsertBookmarks(safe)
            }
            logger.d {
                "Pull complete: ${safe.size} bookmarks upserted (skipped ${server.size - safe.size} with pending changes)"
            }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Pull failed" }
            Result.failure(e)
        }
    }

    // ==================== Full sync ====================

    override suspend fun performFullSync(account: NextcloudAccount): Result<Unit> {
        if (!syncMutex.tryLock()) {
            logger.d { "Sync already in progress, skipping duplicate" }
            return Result.success(Unit)
        }
        return try {
            val pushResult = pushPendingInternal(account)
            if (pushResult.isFailure) {
                logger.w { "Push failed, continuing with pull anyway" }
            }
            pullUpdates(account)
        } finally {
            syncMutex.unlock()
        }
    }

    // ==================== Observable state ====================

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> {
        val id = accountId(account)
        return combine(
            bookmarkDao.observePendingSyncCount(id),
            bookmarkFolderDao.observePendingSyncCount(id),
            bookmarkTagDao.observePendingSyncCount(id)
        ) { bookmarks, folders, tags -> bookmarks + folders + tags }
    }

    override fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> =
        bookmarkDao.observePendingBookmarkIds(accountId(account)).map { it.toSet() }
}
