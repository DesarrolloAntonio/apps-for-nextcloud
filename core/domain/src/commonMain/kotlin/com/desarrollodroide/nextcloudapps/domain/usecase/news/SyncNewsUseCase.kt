package com.desarrollodroide.nextcloudapps.domain.usecase.news

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount

class SyncNewsUseCase(
    private val newsRepository: NewsRepository
) {
    suspend fun performInitialSync(
        account: NextcloudAccount,
        onProgress: ((itemsSynced: Int) -> Unit)? = null
    ): Result<Unit> {
        return newsRepository.performInitialSync(account, onProgress)
    }

    /** Completes a first sync that was cut short. */
    suspend fun fetchOlderItems(account: NextcloudAccount): Result<Int> =
        newsRepository.fetchOlderItems(account)
}
