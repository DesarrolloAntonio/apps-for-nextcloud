package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.data.database.dao.BookmarkDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkTrashRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.mapper.*
import kotlinx.coroutines.flow.map

internal class BookmarkTrashRepositoryImpl(
    private val bookmarksApi: BookmarksApi,
    private val bookmarkDao: BookmarkDao
) : BookmarkTrashRepository {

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
