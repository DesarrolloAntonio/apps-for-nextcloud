package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.serverNames
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.ALL_TAGS
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BOOKMARK_TAGS
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarkUploader
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.ServerFolders
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.isAnyWaiting
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.isStillTaken
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.isTemporaryFolder
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.secondsNow
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.touchedFields
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.RenameTagRequest
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDTO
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
 *   412/CONFLICT like Notes. Order is **folders → tags → bookmarks**: a bookmark can live inside a folder created
 *   offline, and carries the tags as they are after renaming and deleting them.
 *   - A bookmark is always POSTed: the server does not duplicate by URL, so repeating one whose response got lost
 *     is safe. It does duplicate folders: the one that is already there is looked for first.
 *   - When a folder's temporary id is reconciled to the real one, what pointed at it is rewritten.
 *   - What is in a folder that has not been uploaded yet waits for it.
 *   - What the server refuses is undone and told: see [BookmarkUploader].
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. One push at a time: two would create
 * every queued item twice, and whoever finds another one running waits, because what it asks for next has to be read
 * after it.
 *
 * Bookmarks, folders and tags are drained here. Tags have no CREATE (they exist by being assigned to a
 * bookmark), so only RENAME (PENDING_UPDATE, carrying the original names in `pendingOldName`) and DELETE
 * (PENDING_DELETE) replay.
 */
class BookmarksSyncManager(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao,
    private val signOutGuard: SignOutGuard,
    now: () -> Long = ::secondsNow
) : BookmarksSyncManagerContract {
    private val logger = Logger.withTag("BookmarksSyncManager")
    private val pushMutex = Mutex()
    private val uploader =
        BookmarkUploader(bookmarksApi, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, signOutGuard, now)

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    // ==================== Push ====================

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> =
        pushMutex.withLock {
            val session = signOutGuard.begin()
            try {
                signOutGuard.during { pushPendingInternal(account) }
            } finally {
                // They have titles and names in them. And what cannot be created is tried, and refused, every time.
                if (!session.isOver) _notices.update { (it + noticesNow).distinct() }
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
        synced += pushPendingFolders(id, account.uid, folders)
        // Tags next. What waits in the bookmarks already has the new names: a tag that is there with its old name has
        // been put after renaming or deleting it, and must stay.
        synced += pushPendingTags(id)
        // Bookmarks last — their `folders` CSV now references real ids (rewritten above).
        synced += pushPendingBookmarks(id, account.uid, folders)
        logger.d { "Push complete: $synced items synced" }
        return Result.success(synced)
    }

    // -------------------- Folders --------------------

    private suspend fun pushPendingFolders(id: String, me: String, folders: ServerFolders): Int {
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
                val real = InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, folder.id) {
                    uploader.create(folder, folders, me)
                }
                if (real != null) {
                    synced++
                    if (!folders.has(folder.parentFolder)) tell(UiMessage.FOLDER_NOW_IN_ROOT.text(folder.title))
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
        }.forEach { pending ->
            // As it is now: it can have been renamed again while the ones before it were going up.
            val folder = bookmarkFolderDao.getFolderById(pending.id, id)
                ?.takeIf { it.syncStatus == BookmarksSyncStatus.PENDING_UPDATE } ?: return@forEach
            try {
                val refusal = uploader.uploadEdit(folder, folders)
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
                val refused = uploader.delete(deleted, me)
                refused.forEach { tell(UiMessage.FOLDER_DELETE_REFUSED.text(it.title)) }
                synced += deleted.size - refused.size
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted folders" }
            }
        }
        return synced
    }

    // -------------------- Bookmarks --------------------

    /**
     * The new ones go last: the server keeps one bookmark per address, so a new one sent before would change the one
     * that is leaving it, instead of making another. And the deleted ones go behind the changed ones: to give one the
     * address of another that is already in the trash, the server deletes that one for good.
     */
    private suspend fun pushPendingBookmarks(id: String, me: String, folders: ServerFolders): Int {
        var synced = 0

        // UPDATE: only the fields the user touched offline.
        //
        // The Bookmarks PUT is partial, so sending the whole row would erase on the server whatever had been
        // written from the web in the meantime.
        waiting(id, BookmarksSyncStatus.PENDING_UPDATE) { bookmark ->
            try {
                val refusal = uploader.uploadEdit(bookmark, me, folders)
                    ?: uploader.uploadTheRest(bookmark.id, id, me, folders)
                if (refusal == null) {
                    synced++
                } else {
                    tell(UiMessage.BOOKMARK_CHANGE_REFUSED.text(bookmark.title, refusal.text()))
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated bookmark ${bookmark.id}" }
            }
        }

        waiting(id, BookmarksSyncStatus.PENDING_DELETE) { bookmark ->
            try {
                if (uploader.uploadDeletion(bookmark, me) == null) {
                    synced++
                } else {
                    tell(UiMessage.BOOKMARK_DELETE_REFUSED.text(bookmark.title))
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted bookmark ${bookmark.id}" }
            }
        }

        // CREATE: temp-id rows. They are always POSTed: a POST with an address the server already has updates that
        // bookmark, so retrying one whose response got lost is safe.
        waiting(id, BookmarksSyncStatus.PENDING_CREATE) { bookmark ->
            if (bookmarkDao.isStillTaken(bookmark)) return@waiting
            try {
                if (pushCreatedBookmark(id, me, bookmark, folders)) synced++
            } catch (e: Exception) {
                logger.e(e) { "Failed to push created bookmark ${bookmark.id}" }
                if (e.isServerRejection()) tell(UiMessage.BOOKMARK_CREATE_REFUSED.text(bookmark.title))
            }
        }
        return synced
    }

    /** Each row as it is when its turn comes: it can have changed while the ones before it were going up. */
    private suspend fun waiting(id: String, status: BookmarksSyncStatus, push: suspend (BookmarkEntity) -> Unit) {
        bookmarkDao.getPendingBookmarks(id).filter { it.syncStatus == status }.forEach { pending ->
            val bookmark = bookmarkDao.getBookmarkById(pending.id, id)?.takeIf { it.syncStatus == status }
                ?: return@forEach
            // The one the repository is uploading right now is not ours.
            if (InFlightUploads.isInFlight(InFlightUploads.BOOKMARKS, bookmark.id)) return@forEach
            // What it needs has to go up first.
            val isDeleted = status == BookmarksSyncStatus.PENDING_DELETE
            if (!isDeleted && (isFolderWaiting(bookmark) || bookmarkTagDao.isAnyWaiting(bookmark))) return@forEach
            InFlightUploads.track(InFlightUploads.BOOKMARKS, bookmark.id) { push(bookmark) }
        }
    }

    /** One of its folders has not been uploaded yet, or is going to be deleted, and then it will not be there. */
    private suspend fun isFolderWaiting(bookmark: BookmarkEntity): Boolean {
        if (bookmark.folderIds.any { it.isTemporaryFolder() }) return true
        val goesThere = bookmark.syncStatus == BookmarksSyncStatus.PENDING_CREATE ||
            bookmark.touchedFields()?.contains("folders") ?: true
        return goesThere && bookmarkFolderDao.getPendingFolders(bookmark.accountId)
            .any { it.syncStatus == BookmarksSyncStatus.PENDING_DELETE && it.id in bookmark.folderIds }
    }

    /** If it cannot be in its folder (it is gone, or it is read-only), it is created without one. */
    private suspend fun pushCreatedBookmark(
        id: String,
        me: String,
        bookmark: BookmarkEntity,
        folders: ServerFolders
    ): Boolean {
        val created = uploader.create(bookmark, folders, orInRoot = true) ?: return false
        val refusal = InFlightUploads.track(InFlightUploads.BOOKMARKS, created.row.id) {
            uploader.uploadTheRest(created.row.id, id, me, folders)
        }
        if (refusal != null) tell(UiMessage.BOOKMARK_CHANGE_REFUSED.text(bookmark.title, refusal.text()))
        if (!created.isInItsFolder) tell(UiMessage.BOOKMARK_LEFT_WITHOUT_FOLDER.text(bookmark.title))
        return true
    }

    // -------------------- Tags --------------------

    /**
     * Drain offline tag mutations. No CREATE (a tag exists by being on a bookmark). The names are the ones the server
     * knows the tag by: see `serverNames`. 404 = the server does not have the tag, which is treated as done.
     *
     * One that takes the name another tag had goes behind that other one, or both would end up being the same.
     */
    private suspend fun pushPendingTags(id: String): Int {
        // The repository is taking one up. What depends on it waits too.
        if (InFlightUploads.isInFlight(BOOKMARK_TAGS, ALL_TAGS)) return 0
        val left = bookmarkTagDao.getPendingTags(id).toMutableList()
        val failed = mutableListOf<BookmarkTagEntity>()
        var synced = 0
        while (left.isNotEmpty()) {
            val tag = left.firstOrNull { tag -> left.none { it != tag && tag.takesTheNameOf(it) } } ?: left.first()
            left -= tag
            val isDone = failed.none { tag.takesTheNameOf(it) } &&
                InFlightUploads.track(BOOKMARK_TAGS, ALL_TAGS) { pushTag(id, tag) }
            if (isDone) synced++ else failed += tag
        }
        return synced
    }

    private fun BookmarkTagEntity.takesTheNameOf(other: BookmarkTagEntity): Boolean =
        syncStatus == BookmarksSyncStatus.PENDING_UPDATE && name in other.serverNames

    private suspend fun pushTag(id: String, tag: BookmarkTagEntity): Boolean = try {
        val isDeleted = tag.syncStatus == BookmarksSyncStatus.PENDING_DELETE
        (if (isDeleted) tag.serverNames else tag.serverNames - tag.name).forEach { serverName ->
            try {
                if (isDeleted) {
                    bookmarksApi.deleteTag(serverName)
                } else {
                    bookmarksApi.renameTag(serverName, RenameTagRequest(name = tag.name).toDTO())
                }
            } catch (e: HttpException) {
                if (e.statusCode != 404) throw e
            }
        }
        // Unless something else has been done to it meanwhile.
        if (bookmarkTagDao.getTagByName(tag.name, id) == tag) {
            if (isDeleted) bookmarkTagDao.deleteTag(tag.name, id) else bookmarkTagDao.markTagAsSynced(tag.name, id)
        }
        true
    } catch (e: Exception) {
        logger.e(e) { "Failed to push tag ${tag.name}" }
        false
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
