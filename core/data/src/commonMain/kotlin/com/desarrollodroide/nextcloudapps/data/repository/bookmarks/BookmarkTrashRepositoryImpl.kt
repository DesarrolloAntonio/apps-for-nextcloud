package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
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

    override suspend fun getDeletedBookmarks(account: NextcloudAccount): Result<List<Bookmark>> = suspendRunCatching {
        bookmarksApi.getDeletedBookmarks().data?.map { it.toDomain() } ?: emptyList()
    }

    override suspend fun getDeletedFolders(account: NextcloudAccount): Result<List<Folder>> = suspendRunCatching {
        bookmarksApi.getDeletedFolders().data?.map { it.toDomain() } ?: emptyList()
    }

    override suspend fun restoreBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> = suspendRunCatching {
        bookmarksApi.undeleteBookmark(folderId, bookmarkId)
    }

    override suspend fun restoreFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> = suspendRunCatching {
        bookmarksApi.undeleteFolder(folderId)
    }

    override suspend fun emptyTrash(account: NextcloudAccount): Result<Unit> = suspendRunCatching {
        bookmarksApi.emptyTrash()
    }

    override suspend fun permanentlyDeleteBookmark(
        account: NextcloudAccount,
        folderId: Int,
        bookmarkId: Int
    ): Result<Unit> = suspendRunCatching {
        bookmarksApi.hardDeleteBookmarkInFolder(folderId, bookmarkId)
        // The local cache may still have it.
        try {
            val accountId = "${account.username}@${account.serverUrl}"
            bookmarkDao.deleteBookmark(bookmarkId, accountId)
        } catch (_: Exception) { /* cache cleanup is best-effort */ }
    }

    override suspend fun permanentlyDeleteFolder(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> = suspendRunCatching {
        bookmarksApi.hardDeleteFolder(folderId)
    }
}
