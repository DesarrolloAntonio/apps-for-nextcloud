package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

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
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class BookmarksRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao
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
        -((Clock.System.now().epochSeconds % 2_000_000_000L).toInt().coerceAtLeast(2))

    private fun allocateTempId(): Int {
        val id = nextTempId
        nextTempId = if (nextTempId <= Int.MIN_VALUE + 1) -2 else nextTempId - 1
        return id
    }

    /**
     * Anti-pisado (plan §5): never let a server fetch overwrite a row with unsynced local changes.
     * Returns the bookmark ids to exclude from a cache write.
     */
    private suspend fun protectedIds(accountId: String): Set<Int> =
        bookmarkDao.getAllBookmarks(accountId)
            .filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
            .map { it.id }
            .toSet()

    /** Folder ids with unsynced local changes — excluded from cache writes (anti-pisado). */
    private suspend fun protectedFolderIds(accountId: String): Set<Int> =
        bookmarkFolderDao.getFolders(accountId)
            .filter { it.syncStatus != BookmarksSyncStatus.SYNCED }
            .map { it.id }
            .toSet()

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
        duplicated: Boolean?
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
                duplicated = duplicated
            )
            val bookmarks = response.data?.map { it.toDomain() } ?: emptyList()

            // Cache results when fetching without server-only filters
            if (duplicated == null && unavailable == null && untagged == null) {
                try {
                    val accId = accountId(account)
                    val protected = protectedIds(accId)
                    bookmarkDao.upsertBookmarks(
                        bookmarks.filter { it.id !in protected }.map { it.toEntity(accId) }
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
        val updated = existing.copy(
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
            bookmarksApi.updateBookmark(bookmarkId, request.toDTO())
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
        // Soft-delete: hidden from the list immediately, the row (with its folders CSV) survives
        // until the server confirms the detaches.
        if (existing != null) {
            bookmarkDao.upsertBookmark(existing.copy(syncStatus = BookmarksSyncStatus.PENDING_DELETE))
        }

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
                    bookmarkFolderDao.upsertFolders(
                        folders.flattenToEntities(accId).filter { it.id !in protected }
                    )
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

        return try {
            val request = CreateFolderRequest(title = title, parentFolder = parentFolder)
            val real = bookmarksApi.createFolder(request.toDTO()).item?.toDomain()
                ?: return Result.success(optimistic.toDomain())
            bookmarkFolderDao.replacePendingFolder(tempId, id, real.toEntity(id))
            logger.d { "✅ Folder synced: $tempId → ${real.id}" }
            Result.success(real)
        } catch (e: Exception) {
            logger.w(e) { "Failed to create folder online, keeping local optimistic as pending" }
            Result.success(optimistic.toDomain())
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

    // Tag operations
    override suspend fun getTags(
        account: NextcloudAccount
    ): Result<List<String>> {
        return try {
            val tags = bookmarksApi.getTags()

            // Cache tags
            try {
                val accountId = "${account.username}@${account.serverUrl}"
                bookmarkTagDao.upsertTags(tags.map { it.toBookmarkTagEntity(accountId) })
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache tags" }
            }

            Result.success(tags)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteTag(
        account: NextcloudAccount,
        tag: String
    ): Result<Unit> {
        return try {
            bookmarksApi.deleteTag(tag)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun renameTag(
        account: NextcloudAccount,
        oldTag: String,
        newTag: String
    ): Result<Unit> {
        return try {
            val request = RenameTagRequest(name = newTag)
            bookmarksApi.renameTag(oldTag, request.toDTO())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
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

            // Fetch all bookmarks (anti-pisado: don't clobber rows with unsynced local changes)
            val bookmarksResponse = bookmarksApi.getBookmarks(limit = 500)
            val bookmarks = bookmarksResponse.data?.map { it.toDomain() } ?: emptyList()
            val protectedBookmarkIds = protectedIds(accountId)
            bookmarkDao.upsertBookmarks(
                bookmarks.filter { it.id !in protectedBookmarkIds }.map { it.toEntity(accountId) }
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

            val folders = mutableListOf<Folder>()
            for (folderId in folderIds) {
                try {
                    val response = bookmarksApi.getFolder(folderId)
                    response.item?.toDomain()?.let { folders += it }
                } catch (e: Exception) {
                    logger.w(e) { "Failed to fetch shared folder $folderId" }
                }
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
