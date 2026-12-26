package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Sync of the Notes changes queued offline. A deferred 412 (the note changed elsewhere) is not
 * propagated: the note is parked in CONFLICT for the user to resolve.
 *
 * Owns no coroutine scope; the caller decides when to sync.
 */
interface NotesSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    /** The notes with two versions, waiting for the user to choose. The one written here is only on this device. */
    fun observeConflictCount(account: NextcloudAccount): Flow<Int>
    fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>>

    /**
     * The changes of the queue that the server refused, until [refusedChangesShown]. They wait here because the queue
     * is usually drained with Notes closed, and they are undone on the device.
     */
    val refusedChanges: StateFlow<List<RefusedNoteChange>>
    fun refusedChangesShown(shown: List<RefusedNoteChange>)
}

/** @property title the one of the note. */
data class RefusedNoteChange(val title: String, val kind: Kind) {
    enum class Kind {
        EDIT,
        /** The text that could not be saved is in a new note. */
        EDIT_KEPT_IN_COPY,
        DELETE
    }
}
