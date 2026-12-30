package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/** How many changes made offline still have not reached the server, adding up every [OfflineModule]. */
class ObservePendingOfflineChangesUseCase(private val offlineModules: List<OfflineModule>) {
    /**
     * @param includeReading `false` for the trigger of the automatic upload while the app is open. News fills its queue
     * **just by reading**: if that scheduled the upload, the list would sync non-stop while you read. It uploads its
     * own changes when switching feed or folder and when the app goes to the background.
     */
    operator fun invoke(account: NextcloudAccount, includeReading: Boolean = true): Flow<Int> =
        offlineModules
            .filter { includeReading || !it.isFilledByReading }
            .map { it.observePendingCount(account) }
            .sum()

    /** What is only on this device, and would be lost by signing out. The warnings before deleting it use this. */
    fun onlyHere(account: NextcloudAccount): Flow<Int> = offlineModules.map { it.observeOnlyHereCount(account) }.sum()

    /** With nothing to combine there would be no value at all, instead of a zero. */
    private fun List<Flow<Int>>.sum(): Flow<Int> =
        if (isEmpty()) flowOf(0) else combine(this) { counts -> counts.sum() }
}
