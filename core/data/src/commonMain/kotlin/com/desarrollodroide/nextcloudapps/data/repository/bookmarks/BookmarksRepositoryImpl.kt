package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeFolderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.encodeTags
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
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
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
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

private const val ROOT_HASH_PREFIX = "bookmarks_root_hash_"

/** How many requests per folder run at once when fetching the shared ones. */
private const val PARALLEL_REQUESTS = 6

class BookmarksRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao,
    private val settings: Settings
) : BookmarksRepository {

    private val logger = Logger.withTag("BookmarksRepository")
    private val uploader = BookmarkUploader(bookmarksApi, bookmarkDao, bookmarkFolderDao)

    /** The id a folder has now: the screen may still have the temporary one. */
    private fun currentFolderId(folderId: Int): Int =
        UploadedIds.of(UploadedIds.BOOKMARK_FOLDERS, folderId) ?: folderId

    private fun currentBookmarkId(bookmarkId: Int): Int =
        UploadedIds.of(UploadedIds.BOOKMARKS, bookmarkId) ?: bookmarkId

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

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
     * Tag names the SERVER still reports but that a pending local tag op has already rewritten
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
        val targetFolders = folders.ifEmpty { listOf(ROOT_FOLDER) }.map(::currentFolderId)
        val tempId = TempIds.next()
        // Optimistic: insert a placeholder with a temporary negative id so it shows up at once.
        val optimistic = BookmarkEntity(
            id = tempId,
            url = url,
            title = title ?: url,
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
        // The server does not know that folder yet, and would refuse the bookmark: the queue uploads it behind it.
        if (targetFolders.any { it.isTemporaryFolder() }) return Result.success(optimistic.toDomain())

        return try {
            // In one that is gone, or in its trash, nobody would see it.
            val existing = ServerFolders(bookmarksApi)
            val reachable = targetFolders.filter { existing.has(it) }.ifEmpty { listOf(ROOT_FOLDER) }
            val request = CreateBookmarkRequest(
                url = url,
                title = title,
                description = description,
                tags = tags,
                folders = reachable
            )
            val real = bookmarksApi.createBookmark(request.toDTO()).item?.toDomain()
                ?: return Result.success(optimistic.toDomain()) // keep pending if nothing returned
            // Reconcile temp → real id; keep the requested folders if the response omits them
            // (the next pull reconciles any server-side normalization).
            val reconciled = real.toEntity(id).copy(
                folders = encodeFolderIds(real.folders.ifEmpty { reachable })
            )
            UploadedIds.record(UploadedIds.BOOKMARKS, tempId, real.id)
            bookmarkDao.replacePendingBookmark(optimistic, reconciled)
            logger.d { "✅ Bookmark synced: $tempId → ${real.id}" }
            Result.success(reconciled.toDomain())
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
        val id = accountId(account)
        val existing = bookmarkDao.getBookmarkById(currentBookmarkId(bookmarkId), id)
        // Not in the local cache (e.g. opened from an online-only detail fetch): fall back to a direct online
        // update. Offline and uncached is a genuine failure.
        if (existing == null) {
            // Moving needs to know where it is and whose it is: done blindly, the server can delete it.
            if (request.folders != null) return Result.failure(IllegalStateException("refresh the list and try again"))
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
        // Record WHAT the user changed. The Bookmarks PUT is partial, so when draining only that is sent: the
        // whole row would erase on the server whatever had been written from the web.
        // A row already pending with no record of its fields (`null`) keeps being sent in full until it
        // uploads.
        val touchedFields = if (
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
            pendingFields = touchedFields?.joinToString(","),
            url = request.url ?: existing.url,
            title = request.title ?: existing.title,
            description = request.description ?: existing.description,
            tags = request.tags?.let(::encodeTags) ?: existing.tags,
            folders = request.folders?.let { encodeFolderIds(it.map(::currentFolderId)) } ?: existing.folders,
            lastmodified = now,
            syncStatus = newStatus
        )
        bookmarkDao.upsertBookmark(updated)

        // Not on the server yet → the create push will carry this content. Nor its folder → the queue takes it there.
        if (newStatus == BookmarksSyncStatus.PENDING_CREATE || updated.folderIds.any { it.isTemporaryFolder() }) {
            return Result.success(updated.toDomain())
        }

        return try {
            // Everything pending, not only what is happening now (see `pendingUpdateRequest`).
            val refusal = InFlightUploads.track(InFlightUploads.BOOKMARKS, updated.id) {
                uploader.uploadEdit(updated, account.username, ServerFolders(bookmarksApi))
            }
            if (refusal != null) return Result.failure(IllegalStateException(refusal))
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
        val id = accountId(account)
        val currentId = currentBookmarkId(bookmarkId)
        // Created offline and never synced → just drop it locally; nothing to tell the server.
        if (currentId < 0) {
            bookmarkDao.deleteBookmark(currentId, id)
            return Result.success(Unit)
        }

        val existing = bookmarkDao.getBookmarkById(currentId, id)
        // Without the row in the cache it cannot be deleted properly, and saying yes is worse than failing.
        //
        // The delete is a "remove it from all its folders", and they are read from the local row. Guessing the
        // root would remove the bookmark from a folder it is not in: the server would answer success and the
        // bookmark would come back on refresh.
        if (existing == null) {
            logger.w { "Cannot delete bookmark $bookmarkId: it is not in the local cache" }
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

        return try {
            InFlightUploads.track(InFlightUploads.BOOKMARKS, currentId) { uploader.moveToTrash(existing) }
            bookmarkDao.deleteBookmark(currentId, id) // all detached → hard-delete the local row
            Result.success(Unit)
        } catch (e: Exception) {
            if (e.isServerRejection()) {
                // A bookmark in someone else's read-only folder returns 400 "Not found" when removed from it.
                // That is not "offline": it is not queued, it goes back to the list and the user is told it
                // could not be done.
                bookmarkDao.upsertBookmark(existing)
                logger.w(e) { "The server refuses to delete bookmark $bookmarkId" }
                return Result.failure(e)
            }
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
            bookmarkDao.countClick(url, accountId(account))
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

                    // Prunes the folders deleted on the server. Only the FULL tree is pruned: with `layers` the
                    // response is truncated in depth, so deep folders would not appear in `flattened` and
                    // pruning would delete them while alive. And only SYNCED rows, so creations/renames/deletes
                    // made offline are not thrown away.
                    if (layers == null) {
                        val serverIds = flattened.map { it.id }.toHashSet()
                        val stale = bookmarkFolderDao.getSyncedFolderIds(accId)
                            .filterNot { it in serverIds }
                        if (stale.isNotEmpty()) {
                            bookmarkFolderDao.deleteFoldersByIds(accId, stale)
                            logger.d { "Pruned ${stale.size} folder(s) that are no longer on the server: $stale" }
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

    override suspend fun createFolder(
        account: NextcloudAccount,
        title: String,
        parentFolder: Int
    ): Result<Folder> {
        val id = accountId(account)
        val parent = currentFolderId(parentFolder)
        val tempId = TempIds.next()
        // Marked BEFORE inserting and until reconciled, so the queue drain does not upload it too.
        return InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, tempId) {
            // Optimistic: insert a placeholder with a temporary negative id so it shows up at once.
            val optimistic = BookmarkFolderEntity(
                id = tempId,
                title = title,
                parentFolder = parent,
                accountId = id,
                syncStatus = BookmarksSyncStatus.PENDING_CREATE
            )
            bookmarkFolderDao.upsertFolder(optimistic)
            logger.d { "📁 Optimistic folder created locally: $tempId ($title)" }
            // The queue uploads it behind the one it is in.
            if (parent.isTemporaryFolder()) return@track Result.success(optimistic.toDomain())

            try {
                val request = CreateFolderRequest(title = title, parentFolder = parent)
                val real = bookmarksApi.createFolder(request.toDTO()).item?.toDomain()
                if (real == null) {
                    Result.success(optimistic.toDomain())
                } else {
                    uploader.adoptFolder(optimistic, real.toEntity(id))
                    logger.d { "✅ Folder synced: $tempId → ${real.id}" }
                    Result.success(real)
                }
            } catch (e: Exception) {
                if (e.isServerRejection()) {
                    logger.w(e) { "The server rejected the folder creation; not queued" }
                    uploader.forgetFolder(id, tempId)
                    return@track Result.failure(e)
                }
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
        val existing = bookmarkFolderDao.getFolderById(currentFolderId(folderId), id)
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
            parentFolder = request.parentFolder?.let(::currentFolderId) ?: existing.parentFolder,
            syncStatus = newStatus
        )
        bookmarkFolderDao.upsertFolder(updated)

        // Not on the server yet, or its new parent isn't: the queue takes care.
        if (newStatus == BookmarksSyncStatus.PENDING_CREATE || updated.parentFolder.isTemporaryFolder()) {
            return Result.success(updated.toDomain())
        }

        // A change the queue has not uploaded yet goes along: sending only this one and counting the folder as
        // synced would lose it.
        val toSend = if (existing.syncStatus == BookmarksSyncStatus.PENDING_UPDATE) {
            UpdateFolderRequest(title = updated.title, parentFolder = updated.parentFolder)
        } else {
            request.copy(parentFolder = request.parentFolder?.let { updated.parentFolder })
        }

        return try {
            val refusal = InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, updated.id) {
                uploader.uploadEdit(updated, toSend, ServerFolders(bookmarksApi))
            }
            if (refusal != null) return Result.failure(IllegalStateException(refusal))
            Result.success(bookmarkFolderDao.getFolderById(updated.id, id)?.toDomain() ?: updated.toDomain())
        } catch (e: Exception) {
            logger.w(e) { "Failed to update folder ${updated.id} online, kept $newStatus" }
            Result.success(updated.toDomain())
        }
    }

    override suspend fun deleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        val id = accountId(account)
        val currentId = currentFolderId(folderId)
        // Created offline and never synced: nothing to tell the server.
        if (currentId.isTemporaryFolder()) {
            uploader.forgetFolder(id, currentId)
            return Result.success(Unit)
        }
        // Soft-delete: hidden from the tree immediately; the row survives until the server confirms.
        val deleted = (
            bookmarkFolderDao.getFolderById(currentId, id)
                ?: return Result.failure(IllegalStateException("refresh the folders and try again"))
            ).copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        bookmarkFolderDao.upsertFolder(deleted)
        return try {
            val refused = InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, currentId) {
                uploader.delete(listOf(deleted))
            }
            if (refused.isEmpty()) Result.success(Unit)
            else Result.failure(IllegalStateException("the server doesn't allow it"))
        } catch (e: Exception) {
            // Stay soft-deleted (hidden); the SyncManager retries the delete later.
            logger.w(e) { "Failed to delete folder $currentId online, kept PENDING_DELETE" }
            Result.success(Unit)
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

    // Root-hash persistence (change detection). Kept per account in Settings, so it outlives the ViewModel:
    // reopening an unchanged account can skip the whole /bookmark download.
    override suspend fun getPersistedRootHash(account: NextcloudAccount): String? {
        val stored = settings.get(rootHashKey(account), "")
        return stored.ifBlank { null }
    }

    override suspend fun setPersistedRootHash(account: NextcloudAccount, hash: String) {
        settings[rootHashKey(account)] = hash
    }

    /**
     * The number is the version of what is kept in Room. Changing it downloads everything once more: the tags with a
     * backslash stored by the first version cannot be read back.
     */
    private fun rootHashKey(account: NextcloudAccount): String =
        "${ROOT_HASH_PREFIX}v2_${accountId(account)}"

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

            // The server answers `{"status":"success"}` EVEN IF it renamed nothing. It happens when the
            // bookmarks that carry the tag belong to ANOTHER user and are only seen through a shared folder:
            // `PUT /tag/{old}` looks in the caller's bookmarks and finds none. So the tags are read again.
            val serverTags = runCatching { bookmarksApi.getTags() }.getOrNull()
            if (serverTags != null && newTag !in serverTags) {
                logger.w { "The server accepted the rename '$originalName'→'$newTag' but did not apply it" }
                // Undo the optimistic write so the screen does not lie.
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
            val tags = bm.tagList
            if (oldTag in tags) {
                // Dedup in case the new name already tagged this bookmark.
                val rewritten = tags.map { if (it == oldTag) newTag else it }.distinct()
                bookmarkDao.upsertBookmark(bm.copy(tags = encodeTags(rewritten)))
            }
        }
    }

    /** Strip a deleted tag from every bookmark's `tags` CSV (the second representation). */
    private suspend fun removeTagFromBookmarks(accId: String, tag: String) {
        bookmarkDao.getAllBookmarks(accId).forEach { bm ->
            val tags = bm.tagList
            if (tag in tags) {
                bookmarkDao.upsertBookmark(bm.copy(tags = encodeTags(tags.filter { it != tag })))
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

    // Quick bookmark creation

    // Offline cache operations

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

            // In parallel, not in series. `/folder/shared` only returns ids, so there is one request per
            // folder, and each can take more than a second.
            val folders = coroutineScope {
                folderIds.chunked(PARALLEL_REQUESTS).flatMap { batch ->
                    batch.map { folderId ->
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
            // The local cache may still have it.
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
