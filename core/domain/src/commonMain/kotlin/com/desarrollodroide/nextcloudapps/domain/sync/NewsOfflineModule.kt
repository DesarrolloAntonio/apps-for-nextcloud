package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

class NewsOfflineModule(
    private val syncManager: NewsSyncManagerContract,
    private val repository: NewsRepository
) : OfflineModule {
    override val name = "news"

    override val isFilledByReading = true

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> =
        syncManager.pushPendingChanges(account.id, waitForInFlight = true)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account.id)

    override suspend fun clearLocalData() = repository.clearLocalCache()
}
