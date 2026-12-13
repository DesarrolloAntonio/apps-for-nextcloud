package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.sync.InFlightCreates
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.buildHierarchy
import com.desarrollodroide.nextcloudapps.data.database.mappers.flattenToEntities
import com.desarrollodroide.nextcloudapps.data.database.mappers.toBookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.*
import com.russhwolf.settings.Settings
import com.russhwolf.settings.get
import com.russhwolf.settings.set
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Cuántas peticiones por carpeta se lanzan a la vez al traer las compartidas (QA-A13-10). */
private const val PETICIONES_EN_PARALELO = 6

class BookmarksRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao,
    private val settings: Settings
) : BookmarksRepository {

    private val logger = Logger.withTag("BookmarksRepository")

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    /**
     * Always-negative temporary ids for optimistic creates. Seeded from the clock and decremented
     * per create, kept inside Int range so the `id < 0` "not on the server" sentinel can never
     * overflow — and NEVER -1, which is the root-folder sentinel in the `folders` CSV (gotcha
     * Bookmarks). Shared across bookmarks and (later) folders so no temp id is ever ambiguous.
     */
    @OptIn(ExperimentalTime::class)
    private var nextTempId: Int =
        TempIds.next()

    private fun allocateTempId(): Int {
        val id = nextTempId
        nextTempId = if (nextTempId <= Int.MIN_VALUE + 1) -2 else nextTempId - 1
        return id
    }

    /**
     * Anti-clobber: never let a server fetch overwrite a row with unsynced local changes.
     * Returns the bookmark ids to exclude from a cache write.
     */
    private suspend fun protectedIds(accountId: String): Set<Int> =
        bookmarkDao.getAllBookmarks(accountId)
            .filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
            .map { it.id }
            .toSet()

    /** Folder ids with unsynced local changes — excluded from cache writes (anti-clobber). */
    private suspend fun protectedFolderIds(accountId: String): Set<Int> =
        bookmarkFolderDao.getFolders(accountId)
            .filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
            .map { it.id }
            .toSet()

    /**
     * Tag names the SERVER still reports but that a pending local tag op (F3.3) has already rewritten
     * in the bookmark `tags` CSVs. A tag rename/delete edits bookmark rows in place WITHOUT marking
     * them PENDING (the server fans the change out on its own), so [protectedIds] alone can't shield
     * them: a pull landing before the tag push drains would revert the optimistic CSV edit. Skip any
     * server bookmark carrying one of these names until the tag op confirms. For a pending rename the
     * server still knows the tag by its `pendingOldName`; for a pending delete it's the original name
     * too (a rename-then-delete keeps `pendingOldName`), falling back to the row name.
     */
    private suspend fun serverTagNamesWithPendingLocalEdit(accountId: String): Set<String> =
        bookmarkTagDao.getPendingTags(accountId).mapNotNull { row ->
            when (row.syncStatus) {
                BookmarksSyncStatus.PENDING_UPDATE -> row.pendingOldName
                BookmarksSyncStatus.PENDING_DELETE -> row.pendingOldName ?: row.name
                else -> null
            }
        }.toSet()

    /** Anti-clobber predicate for a server bookmark: keep it out of the cache while a pending edit shadows it. */
    private fun Bookmark.isShadowedByPending(protectedIds: Set<Int>, dirtyTagNames: Set<String>): Boolean =
        id in protectedIds || tags.any { it in dirtyTagNames }

    override suspend fun getBookmarks(
        account: NextcloudAccount,
        tags: List<String>,
        folder: Int,
        url: String?,
        page: Int,
        limit: Int,
        sortBy: String,
        search: List<String>,
        conjunction: String,
        unavailable: Boolean?,
        archived: Boolean?,
        untagged: Boolean?,
        duplicated: Boolean?,
        rootOnly: Boolean
    ): Result<List<Bookmark>> {
        return try {
            val response = bookmarksApi.getBookmarks(
                tags = tags,
                folder = folder,
                url = url,
                page = page,
                limit = limit,
                sortBy = sortBy,
                search = search,
                conjunction = conjunction,
                unavailable = unavailable,
                archived = archived,
                untagged = untagged,
                duplicated = duplicated,
                rootOnly = rootOnly
            )
            val bookmarks = response.data?.map { it.toDomain() } ?: emptyList()

            // Cache results when fetching without server-only filters
            if (duplicated == null && unavailable == null && untagged == null) {
                try {
                    val accId = accountId(account)
                    val protected = protectedIds(accId)
                    val dirtyTags = serverTagNamesWithPendingLocalEdit(accId)
                    bookmarkDao.upsertBookmarks(
                        bookmarks.filterNot { it.isShadowedByPending(protected, dirtyTags) }
                            .map { it.toEntity(accId) }
                    )
                } catch (e: Exception) {
                    logger.w(e) { "Failed to cache bookmarks" }
                }
            }

            Result.success(bookmarks)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun pruneBookmarksNotIn(
        account: NextcloudAccount,
        serverIds: List<Int>
    ): Result<Unit> {
        return try {
            val accId = accountId(account)
            val serverIdSet = serverIds.toHashSet()
            // Only SYNCED rows are candidates, so offline-pending edits are preserved. Compute the
            // small "gone from the server" set in memory and delete just those — avoids passing the
            // whole account into an IN() clause (SQLite variable-count limit) on large accounts.
            val stale = bookmarkDao.getSyncedBookmarkIds(accId).filterNot { it in serverIdSet }
            if (stale.isNotEmpty()) {
                bookmarkDao.deleteBookmarksByIds(accId, stale)
                logger.d { "Pruned ${stale.size} bookmark(s) removed on the server: $stale" }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to prune bookmarks" }
            Result.failure(e)
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun createBookmark(
        account: NextcloudAccount,
        url: String,
        title: String?,
        description: String?,
        tags: List<String>,
        folders: List<Int>
    ): Result<Bookmark> {
        val id = accountId(account)
        val now = Clock.System.now().epochSeconds
        val targetFolders = folders.ifEmpty { listOf(-1) }
        val tempId = allocateTempId()
        // Optimistic: insert a placeholder with a temporary negative id so it shows up at once.
        val optimistic = BookmarkEntity(
            id = tempId,
            url = url,
            title = title ?: url,
            description = description ?: "",
            added = now,
            lastmodified = now,
            tags = tags.joinToString("|"),
            folders = targetFolders.joinToString("|"),
            accountId = id,
            syncStatus = BookmarksSyncStatus.PENDING_CREATE
        )
        // La marca va desde ANTES de insertar la fila hasta que tiene su id real: en ese hueco el
        // drenaje de la cola la tomaría por pendiente y la subiría otra vez (ver InFlightCreates).
        return InFlightCreates.track(InFlightCreates.BOOKMARKS, tempId) {
            createBookmarkOnline(id, tempId, optimistic, url, title, description, tags, targetFolders)
        }
    }

    private suspend fun createBookmarkOnline(
        id: String,
        tempId: Int,
        optimistic: BookmarkEntity,
        url: String,
        title: String?,
        description: String?,
        tags: List<String>,
        targetFolders: List<Int>
    ): Result<Bookmark> {
        bookmarkDao.upsertBookmark(optimistic)
        logger.d { "🔖 Optimistic bookmark created locally: $tempId ($url)" }

        return try {
            val request = CreateBookmarkRequest(
                url = url,
                title = title,
                description = description,
                tags = tags,
                folders = targetFolders
            )
            val real = bookmarksApi.createBookmark(request.toDTO()).item?.toDomain()
                ?: return Result.success(optimistic.toDomain()) // keep pending if nothing returned
            // Reconcile temp → real id; keep the requested folders if the response omits them
            // (the next pull reconciles any server-side normalization).
            val reconciled = real.toEntity(id).copy(
                folders = (real.folders.ifEmpty { targetFolders }).joinToString("|")
            )
            bookmarkDao.replacePendingBookmark(tempId, id, reconciled)
            logger.d { "✅ Bookmark synced: $tempId → ${real.id}" }
            Result.success(real)
        } catch (e: Exception) {
            // QA17-08-03: lo que el servidor RECHAZA no se encola. Dentro de una carpeta que otro
            // comparte en sólo lectura el POST vuelve 400 «Could not add bookmark», y dejarlo
            // pendiente ponía en la lista un marcador que no existe y que se reintenta para siempre
            // (medido en el device). Es la misma regla que DATA-5 en Deck.
            if (e.rechazoDelServidor()) {
                logger.w(e) { "El servidor rechazó la creación del marcador; no se encola" }
                bookmarkDao.deleteBookmark(tempId, id)
                return Result.failure(e)
            }
            logger.w(e) { "Failed to create bookmark online, keeping local optimistic as pending" }
            Result.success(optimistic.toDomain())
        }
    }

    /**
     * Un 4xx es «el servidor dice que no», y reintentarlo no lo va a arreglar. 408 y 429 sí son
     * temporales, así que ésos se siguen encolando.
     */
    private fun Throwable.rechazoDelServidor(): Boolean {
        val http = this as? HttpException ?: return false
        // 401 tampoco: es la sesión, no el marcador (QA17-07b-10, ver `isAuthorizationFailure`).
        if (http.statusCode == 401 || http.statusCode == 408 || http.statusCode == 429) return false
        return http.statusCode in 400..499
    }

    override suspend fun getBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Bookmark> {
        return try {
            val response = bookmarksApi.getBookmark(bookmarkId)
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Bookmark not found"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun updateBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        request: UpdateBookmarkRequest
    ): Result<Bookmark> {
        val id = accountId(account)
        val existing = bookmarkDao.getBookmarkById(bookmarkId, id)
        // Not in the local cache (e.g. opened from an online-only detail fetch): fall back to a
        // direct online update so we don't regress that flow. Offline + uncached → genuine failure.
        if (existing == null) {
            return try {
                bookmarksApi.updateBookmark(bookmarkId, request.toDTO()).item?.toDomain()
                    ?.let { Result.success(it) }
                    ?: Result.failure(IllegalStateException("Failed to update bookmark"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (existing.syncStatus == BookmarksSyncStatus.PENDING_DELETE) {
            return Result.failure(IllegalStateException("This bookmark is pending deletion"))
        }

        val now = Clock.System.now().epochSeconds
        // Keep PENDING_CREATE if it never reached the server; otherwise PENDING_UPDATE.
        val newStatus = if (existing.syncStatus == BookmarksSyncStatus.PENDING_CREATE) {
            BookmarksSyncStatus.PENDING_CREATE
        } else {
            BookmarksSyncStatus.PENDING_UPDATE
        }
        // QA17-07-02: se apunta QUÉ cambió el usuario. El PUT de Bookmarks es parcial, así que al
        // drenar se manda sólo eso; mandar la fila entera borraba en el servidor lo que se hubiera
        // escrito desde la web mientras no había red (medido).
        // Una fila que ya estaba pendiente desde una versión anterior no sabe qué tocó: se sigue
        // mandando entera (`null`) hasta que suba.
        val camposTocados = if (
            existing.syncStatus == BookmarksSyncStatus.PENDING_UPDATE && existing.pendingFields == null
        ) {
            null
        } else {
            buildSet {
                if (request.url != null) add("url")
                if (request.title != null) add("title")
                if (request.description != null) add("description")
                if (request.tags != null) add("tags")
                if (request.folders != null) add("folders")
            } + existing.pendingFields?.split(",")?.filter { it.isNotBlank() }.orEmpty()
        }
        val updated = existing.copy(
            pendingFields = camposTocados?.joinToString(","),
            url = request.url ?: existing.url,
            title = request.title ?: existing.title,
            description = request.description ?: existing.description,
            tags = request.tags?.joinToString("|") ?: existing.tags,
            folders = request.folders?.joinToString("|") ?: existing.folders,
            lastmodified = now,
            syncStatus = newStatus
        )
        bookmarkDao.upsertBookmark(updated)

        // Not on the server yet → the create push will carry this content.
        if (newStatus == BookmarksSyncStatus.PENDING_CREATE || bookmarkId < 0) {
            return Result.success(updated.toDomain())
        }

        return try {
            // QA17-07b-03: todo lo pendiente, no sólo lo de ahora (ver `peticionConLoPendiente`).
            bookmarksApi.updateBookmark(bookmarkId, updated.peticionConLoPendiente().toDTO())
            bookmarkDao.markBookmarkAsSynced(bookmarkId, id)
            Result.success(bookmarkDao.getBookmarkById(bookmarkId, id)?.toDomain() ?: updated.toDomain())
        } catch (e: Exception) {
            logger.w(e) { "Failed to update bookmark $bookmarkId online, kept $newStatus" }
            Result.success(updated.toDomain())
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Unit> {
        val id = accountId(account)
        // Created offline and never synced → just drop it locally; nothing to tell the server.
        if (bookmarkId < 0) {
            bookmarkDao.deleteBookmark(bookmarkId, id)
            return Result.success(Unit)
        }

        val existing = bookmarkDao.getBookmarkById(bookmarkId, id)
        // DATA-17: sin la fila en caché no se puede borrar bien, y decir que sí es peor que fallar.
        //
        // El borrado real es un «quitarlo de todas sus carpetas» (el servidor lo interpreta como
        // papelera), y las carpetas se leen del CSV de la fila local. Si la fila no está en caché,
        // el código caía a `listOf(-1)` —la raíz— y quitaba el marcador de una carpeta en la que
        // probablemente no estaba: el servidor no hacía nada, la operación devolvía **éxito**, y el
        // marcador seguía existiendo. El usuario lo veía desaparecer de la lista y volver al
        // refrescar, sin ninguna explicación.
        if (existing == null) {
            logger.w { "No se puede borrar el bookmark $bookmarkId: no está en la caché local" }
            return Result.failure(
                IllegalStateException(
                    "Can't delete this bookmark right now — it isn't in the local cache. " +
                        "Refresh and try again."
                )
            )
        }
        // Soft-delete: hidden from the list immediately, the row (with its folders CSV) survives
        // until the server confirms the detaches.
        bookmarkDao.upsertBookmark(existing.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE))

        // IMPORTANT: `DELETE /bookmark/{id}` is a HARD delete server-side. To send the bookmark to
        // trash we detach it from every parent folder (the server treats that as a soft-delete).
        // Offline-first: read the folder ids from the LOCAL csv, not an online GET.
        val folderIds = existing?.folders
            ?.split("|")?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(-1)

        return try {
            for (folderId in folderIds) {
                try {
                    bookmarksApi.removeBookmarkFromFolder(folderId, bookmarkId)
                } catch (e: HttpException) {
                    if (e.statusCode != 404) throw e // 404 = already detached from this folder
                }
            }
            bookmarkDao.deleteBookmark(bookmarkId, id) // all detached → hard-delete the local row
            Result.success(Unit)
        } catch (e: Exception) {
            if (e.rechazoDelServidor()) {
                // Autopass 2026-10-07: un marcador de una carpeta ajena de sólo lectura da 400 «Not
                // found» al quitarlo de ella. Eso no es «sin red»: no se encola, vuelve a la lista y
                // se dice que no se ha podido (antes: «1 bookmark deleted» y PENDING_DELETE eterno).
                bookmarkDao.upsertBookmark(existing)
                logger.w(e) { "El servidor rechaza borrar el bookmark $bookmarkId" }
                return Result.failure(e)
            }
            // Stay soft-deleted (hidden); the SyncManager retries the detaches later.
            logger.w(e) { "Failed to delete bookmark $bookmarkId online, kept PENDING_DELETE" }
            Result.success(Unit)
        }
    }

    override suspend fun getBookmarkImage(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<ByteArray> {
        return try {
            val imageData = bookmarksApi.getBookmarkImage(bookmarkId)
            Result.success(imageData)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getBookmarkFavicon(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<ByteArray> {
        return try {
            val faviconData = bookmarksApi.getBookmarkFavicon(bookmarkId)
            Result.success(faviconData)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun exportBookmarks(
        account: NextcloudAccount
    ): Result<String> {
        return try {
            val htmlContent = bookmarksApi.exportBookmarks()
            Result.success(htmlContent)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun clickBookmark(
        account: NextcloudAccount,
        url: String
    ): Result<Unit> {
        return try {
            bookmarksApi.clickBookmark(url)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Folder operations
    override suspend fun getFolderHierarchy(
        account: NextcloudAccount,
        root: Int,
        layers: Int?
    ): Result<List<Folder>> {
        return try {
            val response = bookmarksApi.getFolderHierarchy(root, layers)
            val folders = response.data?.map { it.toDomain() } ?: emptyList()

            // Cache folders (flatten hierarchy for storage), never clobbering pending offline rows.
            if (root == -1) {
                try {
                    val accId = accountId(account)
                    val protected = protectedFolderIds(accId)
                    val flattened = folders.flattenToEntities(accId)
                    bookmarkFolderDao.upsertFolders(flattened.filter { it.id !in protected })

                    // DATA-8: las carpetas tampoco podaban (los bookmarks sí, desde F3). Una
                    // carpeta borrada desde la web se quedaba en el sidebar para siempre, con su
                    // contador, y al tocarla salía vacía.
                    //
                    // Solo se poda el árbol COMPLETO: con `layers` la respuesta viene truncada en
                    // profundidad, así que las carpetas hondas no aparecerían en `flattened` y
                    // podarlas las borraría estando vivas. Y solo filas SYNCED, para no tirar
                    // creaciones/renombrados/borrados hechos sin red.
                    if (layers == null) {
                        val serverIds = flattened.map { it.id }.toHashSet()
                        val stale = bookmarkFolderDao.getSyncedFolderIds(accId)
                            .filterNot { it in serverIds }
                        if (stale.isNotEmpty()) {
                            bookmarkFolderDao.deleteFoldersByIds(accId, stale)
                            logger.d { "Podadas ${stale.size} carpeta(s) que ya no están en el servidor: $stale" }
                        }
                    }
                } catch (e: Exception) {
                    logger.w(e) { "Failed to cache folders" }
                }
            }

            Result.success(folders)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Folder> {
        return try {
            val response = bookmarksApi.getFolder(folderId)
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Folder not found"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createFolder(
        account: NextcloudAccount,
        title: String,
        parentFolder: Int
    ): Result<Folder> {
        val id = accountId(account)
        val tempId = allocateTempId()
        // F1 (QA 2026-11-13): marcada ANTES de insertar y hasta reconciliar. Sin la marca, el drenaje
        // de la cola veía la fila PENDING_CREATE mientras este POST salía y la subía otra vez: cada
        // carpeta creada con red acababa duplicada en el servidor. Mismo arreglo que notas y marcadores.
        return InFlightCreates.track(InFlightCreates.BOOKMARK_FOLDERS, tempId) {
            // Optimistic: insert a placeholder with a temporary negative id so it shows up at once.
            val optimistic = BookmarkFolderEntity(
                id = tempId,
                title = title,
                parentFolder = parentFolder,
                accountId = id,
                syncStatus = BookmarksSyncStatus.PENDING_CREATE
            )
            bookmarkFolderDao.upsertFolder(optimistic)
            logger.d { "📁 Optimistic folder created locally: $tempId ($title)" }

            try {
                val request = CreateFolderRequest(title = title, parentFolder = parentFolder)
                val real = bookmarksApi.createFolder(request.toDTO()).item?.toDomain()
                if (real == null) {
                    Result.success(optimistic.toDomain())
                } else {
                    bookmarkFolderDao.replacePendingFolder(tempId, id, real.toEntity(id))
                    logger.d { "✅ Folder synced: $tempId → ${real.id}" }
                    Result.success(real)
                }
            } catch (e: Exception) {
                logger.w(e) { "Failed to create folder online, keeping local optimistic as pending" }
                Result.success(optimistic.toDomain())
            }
        }
    }

    override suspend fun updateFolder(
        account: NextcloudAccount,
        folderId: Int,
        request: UpdateFolderRequest
    ): Result<Folder> {
        val id = accountId(account)
        val existing = bookmarkFolderDao.getFolderById(folderId, id)
        // Not in the local cache: fall back to a direct online update. Offline + uncached → failure.
        if (existing == null) {
            return try {
                bookmarksApi.updateFolder(folderId, request.toDTO()).item?.toDomain()
                    ?.let { Result.success(it) }
                    ?: Result.failure(IllegalStateException("Failed to update folder"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (existing.syncStatus == BookmarksSyncStatus.PENDING_DELETE) {
            return Result.failure(IllegalStateException("This folder is pending deletion"))
        }

        val newStatus = if (existing.syncStatus == BookmarksSyncStatus.PENDING_CREATE) {
            BookmarksSyncStatus.PENDING_CREATE
        } else {
            BookmarksSyncStatus.PENDING_UPDATE
        }
        val updated = existing.copy(
            title = request.title ?: existing.title,
            parentFolder = request.parentFolder ?: existing.parentFolder,
            syncStatus = newStatus
        )
        bookmarkFolderDao.upsertFolder(updated)

        if (newStatus == BookmarksSyncStatus.PENDING_CREATE || folderId < 0) {
            return Result.success(updated.toDomain())
        }

        return try {
            bookmarksApi.updateFolder(folderId, request.toDTO())
            bookmarkFolderDao.markFolderAsSynced(folderId, id)
            Result.success(bookmarkFolderDao.getFolderById(folderId, id)?.toDomain() ?: updated.toDomain())
        } catch (e: Exception) {
            logger.w(e) { "Failed to update folder $folderId online, kept $newStatus" }
            Result.success(updated.toDomain())
        }
    }

    override suspend fun deleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        val id = accountId(account)
        // Created offline and never synced → just drop it locally.
        if (folderId < 0) {
            bookmarkFolderDao.deleteFolder(folderId, id)
            return Result.success(Unit)
        }
        // Soft-delete: hidden from the tree immediately; the row survives until the server confirms.
        val existing = bookmarkFolderDao.getFolderById(folderId, id)
        if (existing != null) {
            bookmarkFolderDao.upsertFolder(existing.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        }
        return try {
            bookmarksApi.deleteFolder(folderId)
            bookmarkFolderDao.deleteFolder(folderId, id) // confirmed → hard-delete the local row
            Result.success(Unit)
        } catch (e: Exception) {
            // Stay soft-deleted (hidden); the SyncManager retries the delete later.
            logger.w(e) { "Failed to delete folder $folderId online, kept PENDING_DELETE" }
            Result.success(Unit)
        }
    }

    override suspend fun getFolderContents(
        account: NextcloudAccount,
        folderId: Int,
        layers: Int
    ): Result<List<FolderWithContents>> {
        return try {
            val response = bookmarksApi.getFolderContents(folderId, layers)
            val contents = response.data.map { it.toDomain() }
            Result.success(contents)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFolderBookmarkCount(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Int> {
        return try {
            val response = bookmarksApi.getFolderCount(folderId)
            Result.success(response.item)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFolderChildOrder(
        account: NextcloudAccount,
        folderId: Int,
        layers: Int
    ): Result<List<FolderChildOrder>> {
        return try {
            val response = bookmarksApi.getFolderChildOrder(folderId, layers)
            val order = response.data?.map { it.toDomain() } ?: emptyList()
            Result.success(order)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setFolderChildOrder(
        account: NextcloudAccount,
        folderId: Int,
        order: List<FolderChildOrder>
    ): Result<Unit> {
        return try {
            val orderDTOs = order.map { it.toDTO() }
            bookmarksApi.setFolderChildOrder(folderId, orderDTOs)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun addBookmarkToFolder(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.addBookmarkToFolder(folderId, bookmarkId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun removeBookmarkFromFolder(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.removeBookmarkFromFolder(folderId, bookmarkId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> {
        return try {
            val response = bookmarksApi.getFolderPublicToken(folderId)
            Result.success(response.item)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> {
        return try {
            val response = bookmarksApi.createFolderPublicToken(folderId)
            Result.success(response.item)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.deleteFolderPublicToken(folderId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getFolderHash(
        account: NextcloudAccount,
        folderId: Int,
        fields: List<String>
    ): Result<String> {
        return try {
            val response = bookmarksApi.getFolderHash(folderId, fields)
            Result.success(response.data)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Root-hash persistence (Option A change-detection). Keyed per account so the change-detection
    // baseline survives ViewModel recreation — reopening an unchanged account can then skip the whole
    // /bookmark download. Mirrors Deck's KEY_BOARDS_SYNC_NOT_MODIFIED pattern (multiplatform-settings),
    // no Room migration involved.
    override suspend fun getPersistedRootHash(account: NextcloudAccount): String? {
        val stored = settings.get(rootHashKey(account), "")
        return stored.ifBlank { null }
    }

    override suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String) {
        settings[rootHashKey(account)] = hash
    }

    private fun rootHashKey(account: NextcloudAccount): String =
        "bookmarks_root_hash_${accountId(account)}"

    // Tag operations
    override suspend fun getTags(
        account: NextcloudAccount
    ): Result<List<String>> {
        val accId = accountId(account)
        return try {
            val serverTags = bookmarksApi.getTags()
            try {
                reconcileTagCache(accId, serverTags)
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache tags" }
            }
            // Return the reconciled local view so optimistic offline renames/deletes stay reflected.
            Result.success(cachedTagNames(accId))
        } catch (e: Exception) {
            // Offline: serve the Room cache so the sidebar (and optimistic edits) survive.
            val cached = cachedTagNames(accId)
            if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
        }
    }

    override suspend fun deleteTag(
        account: NextcloudAccount,
        tag: String
    ): Result<Unit> {
        val id = accountId(account)
        val existing = bookmarkTagDao.getTagByName(tag, id)
        // The server still knows this tag by its ORIGINAL name if a rename hasn't drained yet.
        val serverName = existing?.pendingOldName ?: tag
        // Optimistic (both representations): hide the catalog row and strip the tag from every
        // bookmark's `tags` CSV so counts recompute at once.
        if (existing != null) bookmarkTagDao.markTagPendingDelete(tag, id)
        removeTagFromBookmarks(id, tag)
        logger.d { "🏷️ Optimistic tag delete: $tag" }

        return try {
            bookmarksApi.deleteTag(serverName)
            bookmarkTagDao.deleteTag(tag, id) // confirmed → hard-delete the local row
            Result.success(Unit)
        } catch (e: Exception) {
            // Stay soft-deleted (hidden); the SyncManager retries the delete later.
            logger.w(e) { "Failed to delete tag online, kept PENDING_DELETE" }
            Result.success(Unit)
        }
    }

    override suspend fun renameTag(
        account: NextcloudAccount,
        oldTag: String,
        newTag: String
    ): Result<Unit> {
        val id = accountId(account)
        // Reusing a name that already holds a queued offline op would silently drop it: the catalog
        // is one row per name (single syncStatus = last-write-wins), so it can't carry both a
        // delete/rename on that name AND this rename into it. Refuse until it drains, rather than
        // lose the queued mutation. (A SYNCED destination is a normal server-side merge → allowed.)
        val destExisting = bookmarkTagDao.getTagByName(newTag, id)
        if (newTag != oldTag && destExisting != null && destExisting.syncStatus != BookmarksSyncStatus.SYNCED) {
            logger.w { "Rename into '$newTag' blocked: it has a pending offline change; sync first." }
            return Result.failure(
                IllegalStateException("Tag '$newTag' has a pending change; sync before reusing its name")
            )
        }
        val existing = bookmarkTagDao.getTagByName(oldTag, id)
        // Preserve the ORIGINAL server name across chained offline renames (X→Y→Z pushes X→Z).
        val originalName = existing?.pendingOldName ?: oldTag
        // Optimistic (both representations): swap the catalog row (name is the PK) and rewrite the
        // tag inside every bookmark's `tags` CSV. Bookmark rows keep their syncStatus — the server
        // rename fans out on its own, so we must NOT re-push each bookmark.
        val renamed = BookmarkTagEntity(
            name = newTag,
            accountId = id,
            syncStatus = BookmarksSyncStatus.PENDING_UPDATE,
            pendingOldName = originalName
        )
        bookmarkTagDao.renamePendingTag(oldTag, id, renamed)
        rewriteTagInBookmarks(id, oldTag, newTag)
        logger.d { "🏷️ Optimistic tag rename: $oldTag → $newTag" }

        return try {
            bookmarksApi.renameTag(originalName, RenameTagRequest(name = newTag).toDTO())

            // El servidor responde `{"status":"success"}` AUNQUE no haya renombrado nada.
            //
            // Caso real: los bookmarks que llevan el tag pertenecen a OTRO usuario y solo se ven a
            // través de una carpeta compartida. `PUT /tag/{old}` busca en los bookmarks de quien
            // llama, no encuentra ninguno, no hace nada… y contesta que fue bien. La escritura
            // optimista se quedaba en Room como SYNCED y `reconcileTagCache` la revertía más tarde
            // sin decir nada: el usuario renombraba, veía el cambio, y al rato volvía el nombre
            // viejo. Es el mismo patrón que el vaciado de papelera de COMMON-1, y la respuesta es
            // la misma: no fiarse del «success», releer y comprobar.
            val serverTags = runCatching { bookmarksApi.getTags() }.getOrNull()
            if (serverTags != null && newTag !in serverTags) {
                logger.w { "El servidor aceptó el rename '$originalName'→'$newTag' pero no lo aplicó" }
                // Deshacer la escritura optimista para no dejar la pantalla mintiendo.
                bookmarkTagDao.renamePendingTag(
                    newTag,
                    id,
                    BookmarkTagEntity(
                        name = originalName,
                        accountId = id,
                        syncStatus = BookmarksSyncStatus.SYNCED,
                        pendingOldName = null
                    )
                )
                rewriteTagInBookmarks(id, newTag, originalName)
                return Result.failure(
                    IllegalStateException(
                        "The server accepted the rename but the tag is still called " +
                            "\"$originalName\". Tags can only be renamed on bookmarks you own."
                    )
                )
            }

            bookmarkTagDao.markTagAsSynced(newTag, id)
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to rename tag online, kept PENDING_UPDATE" }
            Result.success(Unit)
        }
    }

    /** Reconciled local tag names for the sidebar (excludes tags soft-deleted offline). */
    private suspend fun cachedTagNames(accId: String): List<String> =
        bookmarkTagDao.getTags(accId)
            .filter { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE }
            .map { it.name }

    /**
     * Merge the server tag list into the Room catalog without clobbering pending local edits:
     * never re-add a tag shadowed by a pending rename/delete (anti-clobber), and drop SYNCED rows
     * the server no longer has (another client deleted them), while leaving pending rows to drain.
     */
    private suspend fun reconcileTagCache(accId: String, serverTags: List<String>) {
        val protected = bookmarkTagDao.getPendingTags(accId)
            .flatMap { listOfNotNull(it.pendingOldName, it.name) }
            .toSet()
        bookmarkTagDao.upsertTags(
            serverTags.filter { it !in protected }.map { it.toBookmarkTagEntity(accId) }
        )
        val serverSet = serverTags.toSet()
        bookmarkTagDao.getTags(accId).forEach { row ->
            if (row.syncStatus == BookmarksSyncStatus.SYNCED && row.name !in serverSet) {
                bookmarkTagDao.deleteTag(row.name, accId)
            }
        }
    }

    /** Rewrite a renamed tag across every bookmark's `tags` CSV (the second representation). */
    private suspend fun rewriteTagInBookmarks(accId: String, oldTag: String, newTag: String) {
        bookmarkDao.getAllBookmarks(accId).forEach { bm ->
            val tags = if (bm.tags.isBlank()) emptyList() else bm.tags.split("|")
            if (oldTag in tags) {
                // Dedup in case the new name already tagged this bookmark.
                val rewritten = tags.map { if (it == oldTag) newTag else it }.distinct().joinToString("|")
                bookmarkDao.upsertBookmark(bm.copy(tags = rewritten))
            }
        }
    }

    /** Strip a deleted tag from every bookmark's `tags` CSV (the second representation). */
    private suspend fun removeTagFromBookmarks(accId: String, tag: String) {
        bookmarkDao.getAllBookmarks(accId).forEach { bm ->
            val tags = if (bm.tags.isBlank()) emptyList() else bm.tags.split("|")
            if (tag in tags) {
                bookmarkDao.upsertBookmark(bm.copy(tags = tags.filter { it != tag }.joinToString("|")))
            }
        }
    }

    // Share operations
    override suspend fun getFolderShares(
        account: NextcloudAccount,
        folderId: Int
    ): Result<List<Share>> {
        return try {
            val response = bookmarksApi.getFolderShares(folderId)
            val shares = response.data?.map { it.toDomain() } ?: emptyList()
            Result.success(shares)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createShare(
        account: NextcloudAccount,
        folderId: Int,
        participant: String,
        type: Int,
        canWrite: Boolean,
        canShare: Boolean
    ): Result<Share> {
        return try {
            val request = CreateShareRequest(
                participant = participant,
                type = type,
                canWrite = canWrite,
                canShare = canShare
            )
            val response = bookmarksApi.createShare(folderId, request.toDTO())
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to create share"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getShare(
        account: NextcloudAccount,
        shareId: Int
    ): Result<Share> {
        return try {
            val response = bookmarksApi.getShare(shareId)
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Share not found"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateShare(
        account: NextcloudAccount,
        shareId: Int,
        canWrite: Boolean,
        canShare: Boolean
    ): Result<Share> {
        return try {
            val request = UpdateShareRequest(
                canWrite = canWrite,
                canShare = canShare
            )
            val response = bookmarksApi.updateShare(shareId, request.toDTO())
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to update share"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteShare(
        account: NextcloudAccount,
        shareId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.deleteShare(shareId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Flow operations — Room as source of truth
    override fun observeBookmarks(
        account: NextcloudAccount,
        folder: Int
    ): Flow<List<Bookmark>> {
        val accId = accountId(account)
        // Visible = everything except bookmarks soft-deleted offline (PENDING_DELETE).
        return bookmarkDao.observeVisibleBookmarks(accId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeFolders(
        account: NextcloudAccount
    ): Flow<List<Folder>> {
        val accId = accountId(account)
        // Visible = everything except folders soft-deleted offline (PENDING_DELETE).
        return bookmarkFolderDao.observeVisibleFolders(accId).map { entities ->
            entities.buildHierarchy()
        }
    }

    override fun observeTags(
        account: NextcloudAccount
    ): Flow<List<String>> {
        val accountId = "${account.username}@${account.serverUrl}"
        return bookmarkTagDao.observeTags(accountId).map { entities ->
            entities.map { it.name }
        }
    }

    // Search operations
    override suspend fun searchBookmarks(
        account: NextcloudAccount,
        query: String,
        tags: List<String>,
        folder: Int
    ): Result<List<Bookmark>> {
        return getBookmarks(
            account = account,
            search = query.split(" ").filter { it.isNotBlank() },
            tags = tags,
            folder = folder,
            limit = 50
        )
    }

    // Quick bookmark creation
    override suspend fun quickCreateBookmark(
        account: NextcloudAccount,
        url: String,
        title: String?
    ): Result<Bookmark> {
        return createBookmark(
            account = account,
            url = url,
            title = title,
            description = null,
            tags = emptyList(),
            folders = listOf(-1)
        )
    }

    // Offline cache operations
    override suspend fun performInitialSync(account: NextcloudAccount): Result<Unit> {
        val accountId = "${account.username}@${account.serverUrl}"
        return try {
            logger.d { "Starting initial sync for $accountId" }

            // Fetch all bookmarks (anti-clobber: don't clobber rows with unsynced local changes)
            val bookmarksResponse = bookmarksApi.getBookmarks(limit = 500)
            val bookmarks = bookmarksResponse.data?.map { it.toDomain() } ?: emptyList()
            val protectedBookmarkIds = protectedIds(accountId)
            val dirtyTags = serverTagNamesWithPendingLocalEdit(accountId)
            bookmarkDao.upsertBookmarks(
                bookmarks.filterNot { it.isShadowedByPending(protectedBookmarkIds, dirtyTags) }
                    .map { it.toEntity(accountId) }
            )

            // Fetch folder hierarchy
            val foldersResponse = bookmarksApi.getFolderHierarchy(-1, null)
            val folders = foldersResponse.data?.map { it.toDomain() } ?: emptyList()
            bookmarkFolderDao.upsertFolders(folders.flattenToEntities(accountId))

            // Fetch tags
            val tags = bookmarksApi.getTags()
            bookmarkTagDao.upsertTags(tags.map { it.toBookmarkTagEntity(accountId) })

            logger.d { "Initial sync complete: ${bookmarks.size} bookmarks, ${folders.size} folders, ${tags.size} tags" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Initial sync failed" }
            Result.failure(e)
        }
    }

    override suspend fun clearLocalCache() {
        bookmarkDao.deleteAll()
        bookmarkFolderDao.deleteAll()
        bookmarkTagDao.deleteAll()
        // COMMON-8: el hash raíz vive en Settings, no en Room, así que sin esto sobrevivía al
        // logout. Con la caché vacía y el hash de la sesión anterior intacto, el gate de
        // change-detection decide que "no ha cambiado nada" y no repuebla: bookmarks vacíos.
        // Se barre por prefijo porque hay una clave por cuenta.
        val stale = settings.keys.filter { it.startsWith("bookmarks_root_hash_") }
        stale.forEach { settings.remove(it) }
        logger.d { "Cleared ${stale.size} persisted root hash(es)" }
    }

    override suspend fun getSharedWithMeFolderIds(account: NextcloudAccount): Result<List<Int>> {
        return try {
            Result.success(bookmarksApi.getSharedFolders().data.map { it.id })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getSharedWithMeFolders(
        account: NextcloudAccount
    ): Result<List<Folder>> {
        return try {
            val sharedFoldersResponse = bookmarksApi.getSharedFolders()
            val folderIds = sharedFoldersResponse.data.map { it.id }
            if (folderIds.isEmpty()) {
                return Result.success(emptyList())
            }

            // QA-A13-10: en paralelo, no en serie. `/folder/shared` sólo da ids, así que hay una
            // petición por carpeta; medido contra el NAS con la cuenta B —21 carpetas— eran ~1,45 s
            // cada una, **30 segundos** mirando una pantalla que además decía «Nothing shared yet».
            // De 6 en 6 para no abrir 21 conexiones a la vez.
            val folders = coroutineScope {
                folderIds.chunked(PETICIONES_EN_PARALELO).flatMap { tanda ->
                    tanda.map { folderId ->
                        async {
                            try {
                                bookmarksApi.getFolder(folderId).item?.toDomain()
                            } catch (e: Exception) {
                                logger.w(e) { "Failed to fetch shared folder $folderId" }
                                null
                            }
                        }
                    }.awaitAll()
                }.filterNotNull()
            }
            Result.success(folders)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Trash ---------------------------------------------------------------

    override suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>> {
        return try {
            val response = bookmarksApi.getDeletedBookmarks()
            Result.success(response.data?.map { it.toDomain() } ?: emptyList())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>> {
        return try {
            val response = bookmarksApi.getDeletedFolders()
            Result.success(response.data?.map { it.toDomain() } ?: emptyList())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.undeleteBookmark(folderId, bookmarkId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun restoreFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.undeleteFolder(folderId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun emptyTrash(account: NextcloudAccount): Result<Unit> {
        return try {
            bookmarksApi.emptyTrash()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.hardDeleteBookmarkInFolder(folderId, bookmarkId)
            // Also remove from local cache in case it was still there.
            try {
                val accountId = "${account.username}@${account.serverUrl}"
                bookmarkDao.deleteBookmark(bookmarkId, accountId)
            } catch (_: Exception) { /* cache cleanup is best-effort */ }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.hardDeleteFolder(folderId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
