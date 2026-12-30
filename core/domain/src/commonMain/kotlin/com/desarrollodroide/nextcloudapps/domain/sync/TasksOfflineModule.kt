package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

class TasksOfflineModule(private val syncManager: TasksSyncManagerContract) : OfflineModule {
    override val name = "tasks"

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observeUploadCount(account)

    /** Also the tasks that wait for an answer of the user: what was written in them is only on this device. */
    override fun observeOnlyHereCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account)

    override suspend fun clearLocalData() = syncManager.forget()
}
