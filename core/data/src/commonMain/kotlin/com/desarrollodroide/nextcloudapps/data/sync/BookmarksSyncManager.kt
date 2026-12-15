package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateFolderRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.RenameTagRequest
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.pendingUpdateRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex

/**
 * Sync of Bookmarks offline changes with the server. Mirrors [NotesSyncManager]'s contract.
 *
 * - **Push** is *blind* last-write-wins — bookmarks/folders carry no If-Match etag, so
 *   there is no deferred 412/CONFLICT like Notes. Order is **folders → bookmarks** (a bookmark can
 *   live inside a folder created offline), mirroring Deck's board→stack→card dependency order.
 *   - CREATE is always POSTed: the server does not duplicate by URL, so repeating one whose response
 *     was lost is safe.
 *   - When a folder's temporary id is reconciled to the real one, the **logical FKs** that pointed
 *     at it are rewritten: the `folders` CSV of bookmarks and the `parentFolder` of subfolders.
 *   - A bookmark CREATE whose `folders` CSV still references an unsynced temp folder id is
 *     deferred to a later round.
 *   - DELETE of a bookmark detaches it from every parent folder (server-side trash), reading the
 *     folder ids from the LOCAL `folders` CSV (no online GET).
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. `tryLock`
 * deduplicates concurrent runs — critical for CREATE, where a double push = a duplicate.
 *
 * Scope note: bookmarks + folders + tags are drained here. Tags have no CREATE (they exist
 * by being assigned to a bookmark), so only RENAME (PENDING_UPDATE, carrying the original name in
 * `pendingOldName`) and DELETE (PENDING_DELETE) replay — after bookmarks, so an offline-created
 * bookmark carrying the tag reaches the server before the rename/delete fires.
 */
class BookmarksSyncManager(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao
) : BookmarksSyncManagerContract {
    private val logger = Logger.withTag("BookmarksSyncManager")
    private val pushMutex = Mutex()

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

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

        // The one the repository is creating right now is not ours (see InFlightCreates).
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
                // A server rejection here is DETERMINISTIC: creating a subfolder inside a folder SHARED by
                // another user answers 400 "Could not find parent folder", and retrying will never fix it. So
                // the user is told that the folder only exists on this device.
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
            val folders = bm.folderIds
            if (tempId in folders) {
                val rewritten = folders.map { if (it == tempId) realId else it }
                bookmarkDao.upsertBookmark(bm.copy(folders = encodeFolderIds(rewritten)))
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

        // CREATE: temp-id rows. They are always POSTed: the Bookmarks server does not duplicate by URL —a
        // POST with a URL it already has UPDATES that bookmark (title and description from the POST, folders
        // added)—, so retrying a POST whose response was lost is safe.
        val creates = pending.filter {
            // The one the repository is uploading right now is not ours (see InFlightCreates).
            it.syncStatus == BookmarksSyncStatus.PENDING_CREATE &&
                !InFlightCreates.isInFlight(InFlightCreates.BOOKMARKS, it.id)
        }
        if (creates.isNotEmpty()) {
            creates.forEach { bm ->
                // Defer if this bookmark still lives in an offline folder not yet on the server.
                if (bm.folderIds.any { it.isUnsyncedTempId() }) return@forEach
                try {
                    val real = bookmarksApi.createBookmark(
                        CreateBookmarkRequest(
                            url = bm.url,
                            title = bm.title,
                            description = bm.description,
                            tags = bm.tagList,
                            folders = bm.folderIds.ifEmpty { listOf(-1) }
                        ).toDTO()
                    ).item?.toDomain()
                    if (real != null) {
                        val reconciled = real.toEntity(id).copy(
                            folders = encodeFolderIds(bm.folderIds.ifEmpty { real.folders })
                        )
                        bookmarkDao.replacePendingBookmark(bm.id, id, reconciled)
                        synced++
                    }
                } catch (e: Exception) {
                    logger.e(e) { "Failed to push created bookmark ${bm.id}" }
                }
            }
        }

        // UPDATE: only the fields the user touched offline.
        //
        // The Bookmarks PUT is partial, so sending the whole row would erase on the server whatever had been
        // written from the web in the meantime.
        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.forEach { bm ->
            try {
                bookmarksApi.updateBookmark(bm.id, bm.pendingUpdateRequest().toDTO())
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
                val folderIds = bm.folderIds.ifEmpty { listOf(-1) }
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
                    // A rejection (someone else's read-only folder, for example) is not fixed by retrying: it
                    // leaves the queue and the bookmark comes back.
                    bookmarkDao.upsertBookmark(bm.copy(syncStatus = BookmarksSyncStatus.SYNCED))
                    _lastPushErrors += "Couldn't delete \"${bm.title}\": the server refused it (${http.statusCode})"
                }
                logger.e(e) { "Failed to push deleted bookmark ${bm.id}" }
            }
        }
        return synced
    }

    // -------------------- Tags --------------------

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
