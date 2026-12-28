package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

class CospendOfflineModule(
    private val syncManager: CospendSyncManagerContract,
    private val repository: CospendRepository
) : OfflineModule {
    override val name = "cospend"

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observeUploadCount(account)

    /** Also the expenses that wait for the user to decide, and the ones of a project that is not shared any more. */
    override fun observeOnlyHereCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account)

    override suspend fun clearLocalData() = repository.clearLocalCache()
}
