package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex

/**
 * Sync of Bookmarks offline changes with the server. Mirrors [NotesSyncManager]'s contract;
 * F3 of docs/OFFLINE_FIRST_WRITES_PLAN.md.
 *
 * - **Push**: drain queued create/update/delete mutations. Push is *blind* last-write-wins
 *   (plan §5) — bookmarks carry no If-Match etag, so there is no deferred 412/CONFLICT like Notes.
 *   CREATE dedups by url (no server idempotency key) so a create that reached the server before a
 *   crash is ADOPTED, not duplicated. DELETE detaches the bookmark from every parent folder
 *   (server-side trash), reading the folder ids from the LOCAL `folders` CSV (no online GET).
 * - **Pull**: refresh from the server, never overwriting rows with unsynced local changes
 *   (anti-pisado, plan §5).
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. `tryLock`
 * deduplicates concurrent runs — critical for CREATE, where a double push = a duplicate bookmark.
 *
 * Scope note (F3.1): only bookmarks are drained here. Folder/tag offline mutations and the
 * folders→bookmarks dependency ordering arrive in F3.2/F3.3.
 */
interface BookmarksSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>
    suspend fun pullUpdates(account: NextcloudAccount): Result<Unit>
    suspend fun performFullSync(account: NextcloudAccount): Result<Unit>
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>
}

class BookmarksSyncManager(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao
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

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        val pending = bookmarkDao.getPendingBookmarks(id)
        if (pending.isEmpty()) return Result.success(0)
        var synced = 0

        // CREATE: temp-id rows that never reached the server. Idempotency (plan §4/§5): adopt a
        // server bookmark matching the natural key (url) that isn't already a local row, instead of
        // blindly re-POSTing (which would silently duplicate after a mid-push crash).
        val creates = pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_CREATE }
        if (creates.isNotEmpty()) {
            val serverBookmarks = try {
                bookmarksApi.getBookmarks(limit = 1000).data?.map { it.toDomain() } ?: emptyList()
            } catch (e: Exception) {
                logger.w(e) { "Couldn't fetch server bookmarks for create-dedup; posting without adoption" }
                emptyList()
            }
            val localIds = bookmarkDao.getAllBookmarks(id).map { it.id }.toSet()
            creates.forEach { bm ->
                try {
                    val twin = serverBookmarks.firstOrNull { it.id !in localIds && it.url == bm.url }
                    val real = twin ?: bookmarksApi.createBookmark(
                        CreateBookmarkRequest(
                            url = bm.url,
                            title = bm.title,
                            description = bm.description,
                            tags = bm.tagList(),
                            folders = bm.folderList().ifEmpty { listOf(-1) }
                        ).toDTO()
                    ).item?.toDomain()
                    if (real != null) {
                        // Keep the folders we requested if the create response omits them (the next
                        // pull reconciles any server-side normalization).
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

        // UPDATE: blind push (last-write-wins local).
        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.forEach { bm ->
            try {
                bookmarksApi.updateBookmark(
                    bm.id,
                    UpdateBookmarkRequest(
                        url = bm.url,
                        title = bm.title,
                        description = bm.description,
                        tags = bm.tagList(),
                        folders = bm.folderList()
                    ).toDTO()
                )
                bookmarkDao.markBookmarkAsSynced(bm.id, id)
                synced++
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated bookmark ${bm.id}" }
            }
        }

        // DELETE: soft-deleted rows. Detach from every parent folder (server-side trash), reading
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
                logger.e(e) { "Failed to push deleted bookmark ${bm.id}" }
            }
        }

        logger.d { "Push complete: $synced bookmarks synced" }
        return Result.success(synced)
    }

    // ==================== Pull ====================

    override suspend fun pullUpdates(account: NextcloudAccount): Result<Unit> {
        val id = accountId(account)
        return try {
            val server = bookmarksApi.getBookmarks(limit = 1000).data?.map { it.toDomain() } ?: emptyList()
            // Anti-pisado: never overwrite a row with unsynced local changes (PENDING_*).
            val protected = bookmarkDao.getAllBookmarks(id)
                .filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
                .map { it.id }
                .toSet()
            val safe = server.filter { it.id !in protected }.map { it.toEntity(id) }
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

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        bookmarkDao.observePendingSyncCount(accountId(account))
}
