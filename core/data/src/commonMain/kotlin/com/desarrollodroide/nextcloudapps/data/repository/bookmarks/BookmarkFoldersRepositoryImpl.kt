package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.buildHierarchy
import com.desarrollodroide.nextcloudapps.data.database.mappers.flattenToEntities
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkFoldersRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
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

internal const val ROOT_HASH_PREFIX = "bookmarks_root_hash_"

/** How many requests per folder run at once when fetching the shared ones. */
private const val PARALLEL_REQUESTS = 6

internal class BookmarkFoldersRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    bookmarkTagDao: BookmarkTagDao,
    private val settings: Settings,
    now: () -> Long
) : BookmarkFoldersRepository {

    private val logger = Logger.withTag("BookmarkFoldersRepository")
    private val uploader = BookmarkUploader(bookmarksApi, bookmarkDao, bookmarkFolderDao, bookmarkTagDao, now)

    /**
     * The folders that a download must not touch: the ones with unsynced local changes, and the ones that have changed
     * since it was asked for, when these were the ones there were [before].
     */
    private suspend fun protectedFolderIds(accountId: String, before: List<BookmarkFolderEntity>): Set<Int> {
        val now = bookmarkFolderDao.getFolders(accountId)
        val pending = now.filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
        val changed = (before.toSet() - now.toSet()) + (now.toSet() - before.toSet())
        return (pending + changed).map { it.id }.toSet()
    }

    /**
     * The ones of the [server] that are waiting here to be created: the answer to the first try was lost. The queue
     * joins them, and until then they would be seen twice.
     */
    private suspend fun twinsOfPending(accountId: String, me: String, server: List<BookmarkFolderEntity>): Set<Int> {
        val here = bookmarkFolderDao.getFolders(accountId)
        val known = here.map { it.id }.toSet()
        val there = server.map { it.id }.toSet()
        return here.filter { it.id.isTemporaryFolder() }.mapNotNull { row ->
            val sentAfter = row.sentAfter ?: return@mapNotNull null
            // One made inside a folder that is gone goes to the root.
            val parent = row.parentFolder.takeIf { it in there } ?: ROOT_FOLDER
            server.filter { it.title == row.title && it.parentFolder == parent && it.id > sentAfter }
                .singleOrNull()?.takeIf { it.userId == me && it.id !in known }?.id
        }.toSet()
    }

    override suspend fun getFolderHierarchy(
        account: NextcloudAccount,
        root: Int,
        layers: Int?
    ): Result<List<Folder>> {
        return try {
            val before = bookmarkFolderDao.getFolders(account.bookmarksId)
            val response = bookmarksApi.getFolderHierarchy(root, layers)
            val folders = response.data?.map { it.toDomain() } ?: emptyList()

            // Cache folders (flatten hierarchy for storage), never clobbering pending offline rows.
            if (root == -1) {
                try {
                    val accId = account.bookmarksId
                    val protected = protectedFolderIds(accId, before)
                    val flattened = folders.flattenToEntities(accId)
                    val twins = twinsOfPending(accId, account.username, flattened)
                    bookmarkFolderDao.upsertFolders(flattened.filter { it.id !in protected && it.id !in twins })

                    // Prunes the folders deleted on the server. Only the FULL tree is pruned: with `layers` the
                    // response is truncated in depth, so deep folders would not appear in `flattened` and
                    // pruning would delete them while alive. And only SYNCED rows, so creations/renames/deletes
                    // made offline are not thrown away.
                    if (layers == null) {
                        val serverIds = flattened.map { it.id }.toHashSet()
                        val stale = bookmarkFolderDao.getSyncedFolderIds(accId)
                            .filterNot { it in serverIds || it in protected }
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
        val id = account.bookmarksId
        val parent = UploadedIds.folder(parentFolder)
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
                val real = uploader.create(optimistic, ServerFolders(bookmarksApi), account.username)
                logger.d { "✅ Folder synced: $tempId → ${real?.id}" }
                Result.success((real ?: optimistic).toDomain())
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
        val id = account.bookmarksId
        val existing = bookmarkFolderDao.getFolderById(UploadedIds.folder(folderId), id)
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
            return Result.failure(NotPossibleException(UiMessage.REASON_BEING_DELETED))
        }

        val newStatus = if (existing.syncStatus == BookmarksSyncStatus.PENDING_CREATE) {
            BookmarksSyncStatus.PENDING_CREATE
        } else {
            BookmarksSyncStatus.PENDING_UPDATE
        }
        val changed = existing.copy(
            title = request.title ?: existing.title,
            parentFolder = request.parentFolder?.let(UploadedIds::folder) ?: existing.parentFolder,
            syncStatus = newStatus
        )
        val changedFields = changed.fieldsChangedSince(existing)
        // The form sends the name and the place, also when only one of them is new.
        if (changedFields.isEmpty() && existing.syncStatus == BookmarksSyncStatus.SYNCED) {
            return Result.success(existing.toDomain())
        }
        // What the queue has not uploaded yet goes along. If it is not known what that was, both things.
        val isAllPending = existing.syncStatus == BookmarksSyncStatus.PENDING_UPDATE && existing.pendingFields == null
        val updated = changed.copy(
            pendingFields = if (isAllPending) {
                null
            } else {
                (changedFields + existing.pendingFields?.split(",").orEmpty()).joinToString(",")
            },
            // With another name or place it is another one: if the server made the first one, that one stays as it is.
            sentAfter = existing.sentAfter.takeIf { changedFields.isEmpty() }
        )
        bookmarkFolderDao.upsertFolder(updated)

        // Not on the server yet, or its new parent isn't: the queue takes care.
        if (newStatus == BookmarksSyncStatus.PENDING_CREATE || updated.parentFolder.isTemporaryFolder()) {
            return Result.success(updated.toDomain())
        }

        return try {
            val refusal = InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, updated.id) {
                uploader.uploadEdit(updated, ServerFolders(bookmarksApi))
            }
            if (refusal != null) return Result.failure(NotPossibleException(refusal))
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
        val id = account.bookmarksId
        val currentId = UploadedIds.folder(folderId)
        // Created offline: there is nothing to tell the server, unless it went out and the answer was lost.
        if (currentId.isTemporaryFolder()) uploader.forgetFolder(id, currentId)
        // Soft-delete: hidden from the tree immediately; the row survives until the server confirms.
        val folder = bookmarkFolderDao.getFolderById(currentId, id)
            ?: return if (currentId.isTemporaryFolder()) {
                Result.success(Unit)
            } else {
                Result.failure(NotPossibleException(UiMessage.REASON_REFRESH))
            }
        val deleted = folder.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE)
        bookmarkFolderDao.upsertFolder(deleted)
        // It is being created right now: whoever is doing it leaves it to be deleted.
        if (currentId.isTemporaryFolder() && InFlightUploads.isInFlight(InFlightUploads.BOOKMARK_FOLDERS, currentId)) {
            return Result.success(Unit)
        }
        return try {
            val refused = InFlightUploads.track(InFlightUploads.BOOKMARK_FOLDERS, currentId) {
                uploader.delete(listOf(deleted), account.username)
            }
            if (refused.isEmpty()) Result.success(Unit)
            else Result.failure(NotPossibleException(UiMessage.REASON_NOT_ALLOWED))
        } catch (e: Exception) {
            // Stay soft-deleted (hidden); the SyncManager retries the delete later.
            logger.w(e) { "Failed to delete folder $currentId online, kept PENDING_DELETE" }
            Result.success(Unit)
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
        "${ROOT_HASH_PREFIX}v2_${account.bookmarksId}"

    override fun observeFolders(
        account: NextcloudAccount
    ): Flow<List<Folder>> {
        val accId = account.bookmarksId
        // Visible = everything except folders soft-deleted offline (PENDING_DELETE).
        return bookmarkFolderDao.observeVisibleFolders(accId).map { entities ->
            entities.buildHierarchy()
        }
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
}
