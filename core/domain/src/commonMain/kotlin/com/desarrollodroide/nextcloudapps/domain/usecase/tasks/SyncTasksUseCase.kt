package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.flow.StateFlow

class SyncTasksUseCase(
    private val syncManager: TasksSyncManagerContract
) {
    suspend operator fun invoke(account: NextcloudAccount): Result<Unit> = syncManager.sync(account)

    /** Only uploads what was changed here. */
    suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    val notices: StateFlow<List<UiText>> get() = syncManager.notices

    fun noticesShown(shown: List<UiText>) = syncManager.noticesShown(shown)
}
