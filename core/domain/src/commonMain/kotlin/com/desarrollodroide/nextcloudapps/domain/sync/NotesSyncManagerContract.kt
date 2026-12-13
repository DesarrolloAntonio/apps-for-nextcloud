package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * Sync of the Notes changes queued offline. A deferred 412 (the note changed elsewhere) is not
 * propagated: the note is parked in CONFLICT for the user to resolve.
 *
 * Owns no coroutine scope; the caller decides when to sync.
 */
interface NotesSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>
    suspend fun pullUpdates(account: NextcloudAccount): Result<Unit>
    suspend fun performFullSync(account: NextcloudAccount): Result<Unit>
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>
    fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>>
    fun observeConflictCount(account: NextcloudAccount): Flow<Int>
}
