package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarkSharesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.*
import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.mapper.*
import kotlinx.coroutines.flow.map

internal class BookmarkSharesRepositoryImpl(
    private val bookmarksApi: BookmarksApi
) : BookmarkSharesRepository {

    override suspend fun getFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> = suspendRunCatching {
        bookmarksApi.getFolderPublicToken(folderId).item
    }

    override suspend fun createFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<String> = suspendRunCatching {
        bookmarksApi.createFolderPublicToken(folderId).item
    }

    override suspend fun deleteFolderPublicToken(
        account: NextcloudAccount,
        folderId: Int
    ): Result<Unit> = suspendRunCatching {
        bookmarksApi.deleteFolderPublicToken(folderId)
    }

    override suspend fun getFolderShares(
        account: NextcloudAccount,
        folderId: Int
    ): Result<List<Share>> = suspendRunCatching {
        bookmarksApi.getFolderShares(folderId).data?.map { it.toDomain() } ?: emptyList()
    }

    override suspend fun createShare(
        account: NextcloudAccount,
        folderId: Int,
        participant: String,
        type: Int,
        canWrite: Boolean,
        canShare: Boolean
    ): Result<Share> = suspendRunCatching {
        val request = CreateShareRequest(
            participant = participant,
            type = type,
            canWrite = canWrite,
            canShare = canShare
        )
        bookmarksApi.createShare(folderId, request.toDTO()).item?.toDomain() ?: error("Failed to create share")
    }

    override suspend fun updateShare(
        account: NextcloudAccount,
        shareId: Int,
        canWrite: Boolean,
        canShare: Boolean
    ): Result<Share> = suspendRunCatching {
        val request = UpdateShareRequest(canWrite = canWrite, canShare = canShare)
        bookmarksApi.updateShare(shareId, request.toDTO()).item?.toDomain() ?: error("Failed to update share")
    }

    override suspend fun deleteShare(
        account: NextcloudAccount,
        shareId: Int
    ): Result<Unit> = suspendRunCatching {
        bookmarksApi.deleteShare(shareId)
    }
}
