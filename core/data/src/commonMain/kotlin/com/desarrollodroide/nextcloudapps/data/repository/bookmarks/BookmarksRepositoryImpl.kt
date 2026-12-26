package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeTags
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.serverNames
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkFoldersRepository
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkSharesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkTagsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkTrashRepository
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.*
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BookmarksRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao,
    private val settings: Settings,
    now: () -> Long = ::secondsNow
) : BookmarksRepository,
    BookmarkFoldersRepository by BookmarkFoldersRepositoryImpl(
        bookmarksApi, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, settings, now
    ),
    BookmarkTagsRepository by BookmarkTagsRepositoryImpl(bookmarksApi, bookmarkDao, bookmarkTagDao),
    BookmarkSharesRepository by BookmarkSharesRepositoryImpl(bookmarksApi),
    BookmarkTrashRepository by BookmarkTrashRepositoryImpl(bookmarksApi, bookmarkDao) {

    private val logger = Logger.withTag("BookmarksRepository")

    private val uploader = BookmarkUploader(bookmarksApi, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, now)

    /**
     * Anti-clobber: a list never overwrites a row with unsynced local changes, nor one that has changed since the list
     * was asked for: what it says of it is older, and it would bring back what has been deleted.
     *
     * @param before the rows there were when it was asked for.
     * @return the bookmark ids to exclude from a cache write.
     */
    private fun protectedIds(before: List<BookmarkEntity>, now: List<BookmarkEntity>): Set<Int> {
        val pending = now.filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
        val changed = (before.toSet() - now.toSet()) + (now.toSet() - before.toSet())
        return (pending + changed).map { it.id }.toSet()
    }

    /**
     * The ones of the [server] that are also waiting here to be created: the answer to the first try has been lost, or
     * is on its way. The queue joins them, and until then they would be seen twice.
     */
    private fun twinsOfPending(here: List<BookmarkEntity>, server: List<Bookmark>): Set<Int> {
        val waiting = here.filter { it.id < 0 }
        if (waiting.isEmpty()) return emptySet()
        val known = here.map { it.id }.toSet()
        return server.filter { it.id !in known }.filter { bookmark ->
            val address = bookmark.url.asServerAddress()
            waiting.any { row ->
                // There is only one with that address, so the new one will join it. The one that is going to be deleted
                // is only the one that was made for it.
                val isJoined = row.syncStatus == BookmarksSyncStatus.PENDING_CREATE ||
                    bookmark.toEntity(row.accountId).copy(lastmodified = null).isMadeFor(row)
                isJoined && row.url.asServerAddress() == address
            }
        }.map { it.id }.toSet()
    }

    /**
     * Tag names the SERVER still reports but that a pending local tag op has already rewritten
     * in the bookmark `tags` CSVs. A tag rename/delete edits bookmark rows in place WITHOUT marking
     * them PENDING (the server fans the change out on its own), so [protectedIds] alone can't shield
     * them: a pull landing before the tag push drains would revert the optimistic CSV edit. Skip any
     * server bookmark carrying one of these names until the tag op confirms.
     */
    private suspend fun serverTagNamesWithPendingLocalEdit(accountId: String): Set<String> =
        bookmarkTagDao.getPendingTags(accountId).flatMap { it.serverNames }.toSet()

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
            val before = bookmarkDao.getAllBookmarks(account.bookmarksId)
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
                    val accId = account.bookmarksId
                    val now = bookmarkDao.getAllBookmarks(accId)
                    val protected = protectedIds(before, now)
                    val dirtyTags = serverTagNamesWithPendingLocalEdit(accId)
                    val twins = twinsOfPending(now, bookmarks)
                    bookmarkDao.upsertBookmarks(
                        bookmarks.filterNot { it.isShadowedByPending(protected, dirtyTags) || it.id in twins }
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
            val accId = account.bookmarksId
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
        val id = account.bookmarksId
        val now = Clock.System.now().epochSeconds
        val targetFolders = folders.ifEmpty { listOf(ROOT_FOLDER) }.map(UploadedIds::folder)
        val tempId = TempIds.next()
        // Optimistic: insert a placeholder with a temporary negative id so it shows up at once.
        val optimistic = BookmarkEntity(
            id = tempId,
            url = url,
            title = title?.ifBlank { null } ?: url,
            description = description ?: "",
            added = now,
            lastmodified = now,
            tags = encodeTags(tags),
            folders = encodeFolderIds(targetFolders),
            accountId = id,
            syncStatus = BookmarksSyncStatus.PENDING_CREATE
        )
        // The mark is set BEFORE inserting the row and kept until it has its real id: in that gap the
        // queue drain would take it for pending and upload it again (see InFlightUploads).
        return InFlightUploads.track(InFlightUploads.BOOKMARKS, tempId) {
            createBookmarkOnline(optimistic)
        }
    }

    private suspend fun createBookmarkOnline(optimistic: BookmarkEntity): Result<Bookmark> {
        val id = optimistic.accountId
        val tempId = optimistic.id
        bookmarkDao.upsertBookmark(optimistic)
        logger.d { "🔖 Optimistic bookmark created locally: $tempId (${optimistic.url})" }
        // The server does not know that folder yet, and would refuse the bookmark: the queue uploads it behind it.
        val isBehind = optimistic.folderIds.any { it.isTemporaryFolder() } || bookmarkDao.isStillTaken(optimistic) ||
            bookmarkTagDao.isAnyWaiting(optimistic)
        if (isBehind) return Result.success(optimistic.toDomain())

        return try {
            val created = uploader.create(optimistic, ServerFolders(bookmarksApi), orInRoot = false)
                ?: return Result.success(optimistic.toDomain()) // keep pending if nothing returned
            logger.d { "✅ Bookmark synced: $tempId → ${created.row.id}" }
            // What has been done to it meanwhile waits for the queue, which can tell if the server does not accept it.
            Result.success(created.row.toDomain())
        } catch (e: Exception) {
            // What the server REJECTS is not queued. Inside a folder that someone else shares read-only, the
            // POST returns 400, and leaving it pending would show a bookmark that does not exist.
            if (e.isServerRejection()) {
                logger.w(e) { "The server rejected the bookmark creation; not queued" }
                bookmarkDao.deleteBookmark(tempId, id)
                return Result.failure(e)
            }
            logger.w(e) { "Failed to create bookmark online, keeping local optimistic as pending" }
            Result.success(optimistic.toDomain())
        }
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
        val id = account.bookmarksId
        val existing = bookmarkDao.getBookmarkById(UploadedIds.bookmark(bookmarkId), id)
        // Not in the local cache (e.g. opened from an online-only detail fetch): fall back to a direct online
        // update. Offline and uncached is a genuine failure.
        if (existing == null) {
            // Moving needs to know where it is and whose it is: done blindly, the server can delete it.
            if (request.folders != null) return Result.failure(NotPossibleException(UiMessage.REASON_REFRESH))
            return try {
                bookmarksApi.updateBookmark(bookmarkId, request.toDTO()).item?.toDomain()
                    ?.let { Result.success(it) }
                    ?: Result.failure(IllegalStateException("Failed to update bookmark"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (existing.syncStatus == BookmarksSyncStatus.PENDING_DELETE) {
            return Result.failure(NotPossibleException(UiMessage.REASON_BEING_DELETED))
        }

        val now = Clock.System.now().epochSeconds
        // Keep PENDING_CREATE if it never reached the server; otherwise PENDING_UPDATE.
        val newStatus = if (existing.syncStatus == BookmarksSyncStatus.PENDING_CREATE) {
            BookmarksSyncStatus.PENDING_CREATE
        } else {
            BookmarksSyncStatus.PENDING_UPDATE
        }
        // Record WHAT the user changed. The Bookmarks PUT is partial, so when draining only that is sent: the
        // whole row would erase on the server whatever had been written from the web.
        // A row already pending with no record of its fields (`null`) keeps being sent in full until it
        // uploads.
        // Until the server gives it one, what is shown is its address.
        val isWithoutTitle = newStatus == BookmarksSyncStatus.PENDING_CREATE && existing.title == existing.url
        val folders = request.folders?.map(UploadedIds::folder)?.ifEmpty { listOf(ROOT_FOLDER) }
        val changed = existing.copy(
            url = request.url ?: existing.url,
            title = request.title ?: request.url.takeIf { isWithoutTitle } ?: existing.title,
            description = request.description ?: existing.description,
            tags = request.tags?.let(::encodeTags) ?: existing.tags,
            folders = folders?.takeIf { it.toSet() != existing.folderIds.toSet() }?.let(::encodeFolderIds)
                ?: existing.folders,
            lastmodified = now,
            syncStatus = newStatus
        )
        val changedFields = changed.fieldsChangedSince(existing)
        // A form sends also what is as it was.
        if (changedFields.isEmpty() && existing.syncStatus == BookmarksSyncStatus.SYNCED) {
            return Result.success(existing.toDomain())
        }
        val touchedFields = if (
            existing.syncStatus == BookmarksSyncStatus.PENDING_UPDATE && existing.pendingFields == null
        ) {
            null
        } else {
            changedFields + existing.touchedFields().orEmpty()
        }
        val isAddressChanged = "url" in changedFields
        val updated = changed.copy(
            pendingFields = touchedFields?.joinToString(","),
            serverUrl = existing.serverUrl ?: existing.url.takeIf { isAddressChanged && existing.id > 0 },
            // With another address it is another one: if the server made the first one, that one stays as it is.
            sentAt = existing.sentAt.takeUnless { isAddressChanged }
        )
        bookmarkDao.upsertBookmark(updated)

        // Not on the server yet → the create push will carry this content. Nor its folder → the queue takes it there.
        if (newStatus == BookmarksSyncStatus.PENDING_CREATE || updated.folderIds.any { it.isTemporaryFolder() }) {
            return Result.success(updated.toDomain())
        }
        if (bookmarkTagDao.isAnyWaiting(updated)) return Result.success(updated.toDomain())
        // Another change of the same one is going up: whoever is taking it takes this one behind.
        if (InFlightUploads.isInFlight(InFlightUploads.BOOKMARKS, updated.id)) {
            return Result.success(updated.toDomain())
        }

        return try {
            // Everything pending, not only what is happening now (see `pendingUpdateRequest`).
            val refusal = InFlightUploads.track(InFlightUploads.BOOKMARKS, updated.id) {
                val there = ServerFolders(bookmarksApi)
                val first = uploader.uploadEdit(updated, account.username, there)
                first ?: uploader.uploadTheRest(updated.id, id, account.username, there)
            }
            if (refusal != null) return Result.failure(NotPossibleException(refusal))
            Result.success(bookmarkDao.getBookmarkById(updated.id, id)?.toDomain() ?: updated.toDomain())
        } catch (e: Exception) {
            logger.w(e) { "Failed to update bookmark ${updated.id} online, kept $newStatus" }
            Result.success(updated.toDomain())
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Unit> {
        val id = account.bookmarksId
        val currentId = UploadedIds.bookmark(bookmarkId)
        val existing = bookmarkDao.getBookmarkById(currentId, id)
        // Created offline and never sent → just drop it locally; nothing to tell the server.
        if (currentId < 0 && existing?.sentAt == null) {
            bookmarkDao.deleteBookmark(currentId, id)
            return Result.success(Unit)
        }
        // Without the row in the cache it cannot be deleted properly, and saying yes is worse than failing.
        //
        // The delete is a "remove it from all its folders", and they are read from the local row. Guessing the
        // root would remove the bookmark from a folder it is not in: the server would answer success and the
        // bookmark would come back on refresh.
        if (existing == null) {
            logger.w { "Cannot delete bookmark $bookmarkId: it is not in the local cache" }
            return Result.failure(
                NotPossibleException(UiMessage.BOOKMARK_NOT_ON_DEVICE)
            )
        }
        // Soft-delete: hidden from the list immediately, the row (with its folders CSV) survives
        // until the server confirms the detaches.
        val deleted = existing.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        bookmarkDao.upsertBookmark(deleted)
        // A change of the same one is going up: whoever is taking it deletes it behind.
        if (InFlightUploads.isInFlight(InFlightUploads.BOOKMARKS, currentId)) return Result.success(Unit)

        return try {
            // If the server does not let it, it goes back to the list and the user is told.
            val refusal = InFlightUploads.track(InFlightUploads.BOOKMARKS, currentId) {
                uploader.uploadDeletion(deleted, account.username)
            }
            if (refusal != null) Result.failure(NotPossibleException(refusal)) else Result.success(Unit)
        } catch (e: Exception) {
            // Stay soft-deleted (hidden); the SyncManager retries the detaches later.
            logger.w(e) { "Failed to delete bookmark $bookmarkId online, kept PENDING_DELETE" }
            Result.success(Unit)
        }
    }

    override suspend fun clickBookmark(
        account: NextcloudAccount,
        url: String
    ): Result<Unit> {
        return try {
            bookmarksApi.clickBookmark(url)
            bookmarkDao.countClick(url, account.bookmarksId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun observeBookmarks(
        account: NextcloudAccount,
        folder: Int
    ): Flow<List<Bookmark>> {
        val accId = account.bookmarksId
        // Visible = everything except bookmarks soft-deleted offline (PENDING_DELETE).
        return bookmarkDao.observeVisibleBookmarks(accId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun clearLocalCache() {
        bookmarkDao.deleteAll()
        bookmarkFolderDao.deleteAll()
        bookmarkTagDao.deleteAll()
        // The root hash lives in Settings, not Room. If it survived logout, the change detection would
        // decide that "nothing has changed" and leave the cache empty.
        // Swept by prefix because there is one key per account.
        val stale = settings.keys.filter { it.startsWith(ROOT_HASH_PREFIX) }
        stale.forEach { settings.remove(it) }
        logger.d { "Cleared ${stale.size} persisted root hash(es)" }
    }
}
