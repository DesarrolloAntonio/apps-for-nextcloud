package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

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
}
