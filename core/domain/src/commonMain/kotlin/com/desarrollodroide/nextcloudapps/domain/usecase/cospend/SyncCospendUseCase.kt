package com.desarrollodroide.nextcloudapps.domain.usecase.cospend

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import kotlinx.coroutines.flow.Flow

/** Business-layer wrapper over [CospendSyncManagerContract]. */
class SyncCospendUseCase(private val syncManager: CospendSyncManagerContract) {

    suspend operator fun invoke(account: NextcloudAccount): Result<CospendAvailability> = syncManager.sync(account)

    /** Only what the user has changed, without looking at the projects where they did not. */
    suspend fun push(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observePendingSyncCount(account)

    fun observeAttention(account: NextcloudAccount): Flow<List<CospendAttention>> =
        syncManager.observeAttention(account)

    suspend fun answer(account: NextcloudAccount, attention: CospendAttention, answer: CospendAnswer): Result<Unit> =
        suspendRunCatching { syncManager.answer(account, attention, answer) }

    suspend fun refreshBin(account: NextcloudAccount, projectId: String): Result<Unit> =
        syncManager.refreshBin(account, projectId)

    suspend fun deleteForGood(account: NextcloudAccount, projectId: String, billId: Long): Result<Unit> =
        syncManager.deleteForGood(account, projectId, billId)

    suspend fun emptyBin(account: NextcloudAccount, projectId: String): Result<Unit> =
        syncManager.emptyBin(account, projectId)
}
