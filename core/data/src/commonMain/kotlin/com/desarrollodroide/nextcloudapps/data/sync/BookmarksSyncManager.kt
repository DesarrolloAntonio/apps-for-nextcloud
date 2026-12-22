package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarkUploader
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.ROOT_FOLDER
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.ServerFolders
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.isTemporaryFolder
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.CreateFolderRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.RenameTagRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sync of Bookmarks offline changes with the server. Same contract as [NotesSyncManager].
 *
 * - **Push** is *blind* last-write-wins — bookmarks/folders carry no If-Match etag, so there is no deferred
 *   412/CONFLICT like Notes. Order is **folders → bookmarks**: a bookmark can live inside a folder created
 *   offline.
 *   - CREATE is always POSTed: the server does not duplicate by URL, so repeating one whose response got lost
 *     is safe.
 *   - When a folder's temporary id is reconciled to the real one, what pointed at it is rewritten.
 *   - What is in a folder that has not been uploaded yet waits for it.
 *   - What the server refuses is undone and told: see [BookmarkUploader].
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. One push at a time: two would create
 * every queued item twice, and whoever finds another one running waits, because what it asks for next has to be read
 * after it.
 *
 * Bookmarks, folders and tags are drained here. Tags have no CREATE (they exist by being assigned to a
 * bookmark), so only RENAME (PENDING_UPDATE, carrying the original name in `pendingOldName`) and DELETE
 * (PENDING_DELETE) replay — after bookmarks, so an offline-created bookmark carrying the tag reaches the server
 * before the rename/delete fires.
 */
class BookmarksSyncManager(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao
) : BookmarksSyncManagerContract {
    private val logger = Logger.withTag("BookmarksSyncManager")
    private val pushMutex = Mutex()
    private val uploader = BookmarkUploader(bookmarksApi, bookmarkDao, bookmarkFolderDao)

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    // ==================== Push ====================

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> =
        pushMutex.withLock {
            try {
                pushPendingInternal(account)
            } finally {
                // What cannot be created is tried, and refused, every time.
                _notices.update { (it + noticesNow).distinct() }
                noticesNow.clear()
            }
        }

    private val _notices = MutableStateFlow<List<UiText>>(emptyList())
    override val notices: StateFlow<List<UiText>> = _notices.asStateFlow()

    override fun noticesShown(shown: List<UiText>) = _notices.update { it - shown.toSet() }

    /** The ones of the push that is running. They are told all together at the end, or one would hide another. */
    private val noticesNow = mutableListOf<UiText>()

    private fun tell(notice: UiText) {
        noticesNow += notice
    }

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        var synced = 0
        val folders = ServerFolders(bookmarksApi)
        // Folders first so a bookmark inside an offline-created folder finds a real parent id.
        synced += pushPendingFolders(id, folders)
        // Bookmarks next — their `folders` CSV now references real ids (rewritten above).
        synced += pushPendingBookmarks(id, account.username, folders)
        // Tags last — a rename/delete replays only after any offline-created bookmark carrying the
        // tag has itself reached the server (bookmark CREATE above already sends its tag CSV).
        synced += pushPendingTags(id)
        logger.d { "Push complete: $synced items synced" }
        return Result.success(synced)
    }

    // -------------------- Folders --------------------

    private suspend fun pushPendingFolders(id: String, folders: ServerFolders): Int {
        var synced = 0

        // Each one is read again: uploading its parent has just given it another one.
        val created = bookmarkFolderDao.getPendingFolders(id)
            .filter { it.syncStatus == BookmarksSyncStatus.PENDING_CREATE }
            .sortedByDescending { it.id }
        created.forEach { pending ->
            val folder = bookmarkFolderDao.getFolderById(pending.id, id) ?: return@forEach
            // The one the repository is creating right now is not ours (see InFlightUploads).
            if (InFlightUploads.isInFlight(InFlightUploads.BOOKMARK_FOLDERS, folder.id)) return@forEach
            // Its parent has not been uploaded yet.
            if (folder.parentFolder.isTemporaryFolder()) return@forEach
            try {
                val parent = folder.parentFolder.takeIf { folders.has(it) } ?: ROOT_FOLDER
                val real = bookmarksApi.createFolder(
                    CreateFolderRequest(title = folder.title, parentFolder = parent).toDTO()
                ).item?.toDomain()
                if (real != null) {
                    uploader.adoptFolder(folder, real.toEntity(id))
                    folders.add(real.toEntity(id))
                    synced++
                    if (parent != folder.parentFolder) {
                        tell(UiMessage.FOLDER_NOW_IN_ROOT.text(folder.title))
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push created folder ${folder.id}" }
                // It will be refused every time (inside a read-only folder of somebody else, for example), so the user
                // is told that the folder only exists on this device.
                if (e.isServerRejection()) {
                    tell(UiMessage.FOLDER_CREATE_REFUSED.text(folder.title))
                }
            }
        }

        bookmarkFolderDao.getPendingFolders(id).filter {
            it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE && !it.parentFolder.isTemporaryFolder() &&
                !InFlightUploads.isInFlight(InFlightUploads.BOOKMARK_FOLDERS, it.id)
        }.forEach { folder ->
            try {
                val refusal = uploader.uploadEdit(
                    folder, UpdateFolderRequest(title = folder.title, parentFolder = folder.parentFolder), folders
                )
                if (refusal == null) {
                    synced++
                } else {
                    tell(UiMessage.FOLDER_CHANGE_REFUSED.text(folder.title, refusal.text()))
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated folder ${folder.id}" }
            }
        }

        val deleted = bookmarkFolderDao.getPendingFolders(id).filter {
            it.syncStatus == BookmarksSyncStatus.PENDING_DELETE &&
                !InFlightUploads.isInFlight(InFlightUploads.BOOKMARK_FOLDERS, it.id)
        }
        if (deleted.isNotEmpty()) {
            try {
                val refused = uploader.delete(deleted)
                refused.forEach { tell(UiMessage.FOLDER_DELETE_REFUSED.text(it.title)) }
                synced += deleted.size - refused.size
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted folders" }
            }
        }
        return synced
    }

    // -------------------- Bookmarks --------------------

    private suspend fun pushPendingBookmarks(id: String, me: String, folders: ServerFolders): Int {
        // What is in a folder that has not been uploaded yet waits for it.
        val pending = bookmarkDao.getPendingBookmarks(id).filterNot { bookmark ->
            bookmark.syncStatus != BookmarksSyncStatus.PENDING_DELETE &&
                bookmark.folderIds.any { it.isTemporaryFolder() }
        }.filterNot {
            // The one the repository is uploading right now is not ours.
            InFlightUploads.isInFlight(InFlightUploads.BOOKMARKS, it.id)
        }
        var synced = 0

        // CREATE: temp-id rows. They are always POSTed: the Bookmarks server does not duplicate by URL —a POST
        // with a URL it already has UPDATES that bookmark (title and description from the POST, folders
        // added)—, so retrying a POST whose response got lost is safe.
        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_CREATE }.forEach { bookmark ->
            try {
                if (pushCreatedBookmark(id, bookmark, folders)) synced++
            } catch (e: Exception) {
                logger.e(e) { "Failed to push created bookmark ${bookmark.id}" }
                if (e.isServerRejection()) tell(UiMessage.BOOKMARK_CREATE_REFUSED.text(bookmark.title))
            }
        }

        // UPDATE: only the fields the user touched offline.
        //
        // The Bookmarks PUT is partial, so sending the whole row would erase on the server whatever had been
        // written from the web in the meantime.
        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE }.forEach { bookmark ->
            try {
                val refusal = uploader.uploadEdit(bookmark, me, folders)
                if (refusal == null) {
                    synced++
                } else {
                    tell(UiMessage.BOOKMARK_CHANGE_REFUSED.text(bookmark.title, refusal.text()))
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated bookmark ${bookmark.id}" }
            }
        }

        pending.filter { it.syncStatus == BookmarksSyncStatus.PENDING_DELETE }.forEach { bookmark ->
            try {
                uploader.moveToTrash(bookmark)
                bookmarkDao.deleteBookmark(bookmark.id, id)
                synced++
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted bookmark ${bookmark.id}" }
                if (e.isServerRejection()) {
                    // A rejection (someone else's read-only folder, for example) is not fixed by retrying: it
                    // leaves the queue and the bookmark comes back.
                    bookmarkDao.upsertBookmark(bookmark.copy(syncStatus = BookmarksSyncStatus.SYNCED))
                    tell(UiMessage.BOOKMARK_DELETE_REFUSED.text(bookmark.title))
                }
            }
        }
        return synced
    }

    /** If it cannot be in its folder (it is gone, or it is read-only), it is created without one. */
    private suspend fun pushCreatedBookmark(id: String, bookmark: BookmarkEntity, folders: ServerFolders): Boolean {
        val wanted = bookmark.folderIds.ifEmpty { listOf(ROOT_FOLDER) }
        val there = wanted.filter { folders.has(it) }.ifEmpty { listOf(ROOT_FOLDER) }
        val (real, target) = try {
            create(bookmark, there) to there
        } catch (e: HttpException) {
            if (!e.isServerRejection() || there == listOf(ROOT_FOLDER)) throw e
            create(bookmark, listOf(ROOT_FOLDER)) to listOf(ROOT_FOLDER)
        }
        if (real == null) return false
        UploadedIds.record(UploadedIds.BOOKMARKS, bookmark.id, real.id)
        bookmarkDao.replacePendingBookmark(bookmark, real.toEntity(id).copy(folders = encodeFolderIds(target)))
        if (target != wanted) tell(UiMessage.BOOKMARK_LEFT_WITHOUT_FOLDER.text(bookmark.title))
        return true
    }

    private suspend fun create(bookmark: BookmarkEntity, folders: List<Int>): Bookmark? =
        bookmarksApi.createBookmark(
            CreateBookmarkRequest(
                url = bookmark.url,
                title = bookmark.title,
                description = bookmark.description,
                tags = bookmark.tagList,
                folders = folders
            ).toDTO()
        ).item?.toDomain()

    // -------------------- Tags --------------------

    /**
     * Drain offline tag mutations. No CREATE (a tag exists by being on a bookmark). RENAME sends
     * `renameTag(pendingOldName, name)`; DELETE sends `deleteTag(pendingOldName ?: name)` — the
     * `pendingOldName` matters when a tag is renamed offline and then deleted before the rename drains (the
     * server still knows it by its original name). 404 = the server does not have the tag (it lives only on
     * offline-created bookmarks) → treat as done.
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
