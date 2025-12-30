package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.news.NewsStatus

class SyncNewsUseCase(
    private val newsRepository: NewsRepository
) {
    suspend fun performInitialSync(account: NextcloudAccount): Result<Unit> {
        return newsRepository.performInitialSync(account)
    }

    suspend fun syncItems(account: NextcloudAccount, lastModified: Long): Result<Unit> {
        return newsRepository.syncItems(account, lastModified)
    }

    suspend fun getVersion(account: NextcloudAccount): Result<String> {
        return newsRepository.getVersion(account)
    }

    suspend fun getStatus(account: NextcloudAccount): Result<NewsStatus> {
        return newsRepository.getStatus(account)
    }
}
