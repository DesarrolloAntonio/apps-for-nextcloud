package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkFolderDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkTagDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.buildHierarchy
import com.desarrollodroide.nextcloudapps.data.database.mappers.flattenToEntities
import com.desarrollodroide.nextcloudapps.data.database.mappers.toBookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.mapper.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BookmarksRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao,
    private val bookmarkFolderDao: BookmarkFolderDao,
    private val bookmarkTagDao: BookmarkTagDao
) : BookmarksRepository {

    private val logger = Logger.withTag("BookmarksRepository")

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
                    val accountId = "${account.username}@${account.serverUrl}"
                    bookmarkDao.upsertBookmarks(bookmarks.map { it.toEntity(accountId) })
                } catch (e: Exception) {
                    logger.w(e) { "Failed to cache bookmarks" }
                }
            }

            Result.success(bookmarks)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createBookmark(
        account: NextcloudAccount,
        url: String,
        title: String?,
        description: String?,
        tags: List<String>,
        folders: List<Int>
    ): Result<Bookmark> {
        return try {
            val request = CreateBookmarkRequest(
                url = url,
                title = title,
                description = description,
                tags = tags,
                folders = folders.ifEmpty { listOf(-1) }
            )
            val response = bookmarksApi.createBookmark(request.toDTO())
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("No bookmark returned from API"))
        } catch (e: Exception) {
            Result.failure(e)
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

    override suspend fun updateBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        request: UpdateBookmarkRequest
    ): Result<Bookmark> {
        return try {
            val response = bookmarksApi.updateBookmark(bookmarkId, request.toDTO())
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to update bookmark"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int
    ): Result<Unit> {
        return try {
            // IMPORTANT: `DELETE /bookmark/{id}` is a HARD delete on the server
            // (it nukes the row entirely). To send the bookmark to trash we must
            // detach it from every parent folder via
            // `DELETE /folder/{folderId}/bookmarks/{bookmarkId}` (without hardDelete),
            // which the server treats as a soft-delete.
            val folderIds = runCatching {
                bookmarksApi.getBookmark(bookmarkId).item?.folders
            }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(-1)

            for (folderId in folderIds) {
                try {
                    bookmarksApi.removeBookmarkFromFolder(folderId, bookmarkId)
                } catch (e: Exception) {
                    logger.w(e) { "Failed to detach bookmark $bookmarkId from folder $folderId" }
                }
            }

            // Remove from local cache so it disappears from the UI immediately;
            // the Room table is used as source of truth for observable flows.
            try {
                val accountId = "${account.username}@${account.serverUrl}"
                bookmarkDao.deleteBookmark(bookmarkId, accountId)
            } catch (e: Exception) {
                logger.w(e) { "Failed to remove bookmark from cache" }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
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

            // Cache folders (flatten hierarchy for storage)
            if (root == -1) {
                try {
                    val accountId = "${account.username}@${account.serverUrl}"
                    bookmarkFolderDao.upsertFolders(folders.flattenToEntities(accountId))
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
        return try {
            val request = CreateFolderRequest(
                title = title,
                parentFolder = parentFolder
            )
            val response = bookmarksApi.createFolder(request.toDTO())
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to create folder"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateFolder(
        account: NextcloudAccount,
        folderId: Int,
        request: UpdateFolderRequest
    ): Result<Folder> {
        return try {
            val response = bookmarksApi.updateFolder(folderId, request.toDTO())
            response.item?.toDomain()?.let {
                Result.success(it)
            } ?: Result.failure(IllegalStateException("Failed to update folder"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> {
        return try {
            bookmarksApi.deleteFolder(folderId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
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
        val accountId = "${account.username}@${account.serverUrl}"
        return bookmarkDao.observeAllBookmarks(accountId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeFolders(
        account: NextcloudAccount
    ): Flow<List<Folder>> {
        val accountId = "${account.username}@${account.serverUrl}"
        return bookmarkFolderDao.observeFolders(accountId).map { entities ->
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

            // Fetch all bookmarks
            val bookmarksResponse = bookmarksApi.getBookmarks(limit = 500)
            val bookmarks = bookmarksResponse.data?.map { it.toDomain() } ?: emptyList()
            bookmarkDao.upsertBookmarks(bookmarks.map { it.toEntity(accountId) })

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
