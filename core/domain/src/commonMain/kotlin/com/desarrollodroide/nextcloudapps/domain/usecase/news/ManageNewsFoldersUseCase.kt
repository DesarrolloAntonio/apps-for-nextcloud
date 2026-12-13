package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import kotlinx.coroutines.flow.Flow

class ManageNewsFoldersUseCase(
    private val newsRepository: NewsRepository
) {
    suspend fun getFolders(account: NextcloudAccount): Result<List<NewsFolder>> {
        return newsRepository.getFolders(account)
    }

    suspend fun createFolder(account: NextcloudAccount, name: String): Result<NewsFolder> {
        return newsRepository.createFolder(account, name)
    }

    suspend fun deleteFolder(account: NextcloudAccount, folderId: Long): Result<Unit> {
        return newsRepository.deleteFolder(account, folderId)
    }

    suspend fun renameFolder(
        account: NextcloudAccount,
        folderId: Long,
        name: String
    ): Result<Unit> {
        return newsRepository.renameFolder(account, folderId, name)
    }

    suspend fun markFolderRead(
        account: NextcloudAccount,
        folderId: Long,
        newestItemId: Long
    ): Result<Unit> {
        return newsRepository.markFolderRead(account, folderId, newestItemId)
    }

    fun observeFolders(account: NextcloudAccount): Flow<List<NewsFolder>> {
        return newsRepository.observeFolders(account)
    }
}
