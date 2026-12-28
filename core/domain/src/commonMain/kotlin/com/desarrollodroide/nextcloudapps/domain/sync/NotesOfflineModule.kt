package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class NotesOfflineModule(
    private val syncManager: NotesSyncManagerContract,
    private val repository: NotesRepository
) : OfflineModule {
    override val name = "notes"

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.pushPending(account)

    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observePendingSyncCount(account)

    /** Also the notes that wait for the user to choose a version: the one written here is only on this device. */
    override fun observeOnlyHereCount(account: NextcloudAccount): Flow<Int> =
        combine(observePendingCount(account), syncManager.observeConflictCount(account)) { waiting, conflicts ->
            waiting + conflicts
        }

    override suspend fun clearLocalData() {
        repository.clearLocalCache()
        // They say the titles of the notes, and whoever signs in next would read them.
        syncManager.refusedChangesShown(syncManager.refusedChanges.value)
    }
}
