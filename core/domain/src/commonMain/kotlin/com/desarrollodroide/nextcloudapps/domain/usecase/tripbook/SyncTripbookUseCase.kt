package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import kotlinx.coroutines.flow.Flow

/** Business-layer wrapper over [TripbookSyncManagerContract]. */
class SyncTripbookUseCase(private val syncManager: TripbookSyncManagerContract) {

    suspend operator fun invoke(account: NextcloudAccount): Result<TripbookAvailability> = syncManager.sync(account)

    /** The changes that are on their way. The ones that wait for the user are in [observeAttention]. */
    fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observeUploadCount(account)

    fun observeAttention(account: NextcloudAccount): Flow<List<TripbookAttention>> =
        syncManager.observeAttention(account)

    suspend fun answer(
        account: NextcloudAccount,
        attention: TripbookAttention,
        answer: AttentionAnswer
    ): Result<String?> = suspendRunCatching { syncManager.answer(account, attention, answer) }
}
