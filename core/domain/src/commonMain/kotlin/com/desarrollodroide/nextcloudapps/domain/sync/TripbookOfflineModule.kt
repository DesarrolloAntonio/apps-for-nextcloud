package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

class TripbookOfflineModule(
    private val syncManager: TripbookSyncManagerContract,
    private val repository: TripbookRepository
) : OfflineModule {
    override val name = "tripbook"

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observeUploadCount(account)

    /** Also what waits for an answer of the user, what waits behind it, and the images the server does not take. */
    override fun observeOnlyHereCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account)

    override suspend fun clearLocalData() = repository.clearLocalCache()
}
