package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.first

/**
 * What [SyncAllPendingChangesUseCase] left behind: how many changes it uploaded, which modules failed and how many
 * changes are still waiting. A module that uploads some of its changes and not others does not fail.
 */
data class PendingSyncOutcome(
    val synced: Int,
    val failedModules: List<String>,
    val stillWaiting: Int = 0
) {
    val allSucceeded: Boolean get() = failedModules.isEmpty() && stillWaiting == 0
}

/**
 * Uploads whatever is left in the offline queue of **every module**, one after another.
 *
 * The screens only upload their own module, so without this a bookmark saved offline from the share sheet would
 * stay on the phone until Bookmarks is opened. It calls the same uploads the screens use. It is triggered outside the
 * screens by Android (WorkManager, when the network comes back, even if the app is closed) and iOS (on
 * returning to the foreground and in the background with `BGTaskScheduler`).
 *
 * A module that fails does not stop the others.
 */
class SyncAllPendingChangesUseCase(
    private val authRepository: AuthRepository,
    private val offlineModules: List<OfflineModule>
) {
    private val observePendingChanges = ObservePendingOfflineChangesUseCase(offlineModules)

    /** How many changes are still not uploaded, adding up all the modules. 0 without a session. */
    suspend fun pendingCount(): Int {
        val account = authRepository.getCurrentSession() ?: return 0
        return observePendingChanges(account).first()
    }

    suspend operator fun invoke(): PendingSyncOutcome {
        val account = authRepository.getCurrentSession() ?: return PendingSyncOutcome(0, emptyList())
        var synced = 0
        val failed = mutableListOf<String>()

        for (module in inUploadOrder(account)) {
            val result = try {
                module.pushPending(account)
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { synced += it }.onFailure { failed += module.name }
        }

        return PendingSyncOutcome(synced, failed, stillWaiting = observePendingChanges(account).first())
    }

    /**
     * In the background there may not be time for all. So what was written goes before what was only read, and the
     * shortest queue first: a note does not wait for twenty cards.
     */
    private suspend fun inUploadOrder(account: NextcloudAccount): List<OfflineModule> {
        val waiting = offlineModules.associateWith { module ->
            // One that cannot be counted does not stop the others.
            try { module.observePendingCount(account).first() } catch (e: Exception) { Int.MAX_VALUE }
        }
        return offlineModules.sortedWith(compareBy({ it.isFilledByReading }, { waiting[it] }))
    }
}
