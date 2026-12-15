package com.desarrollodroide.nextcloudapps.domain.usecase.notes

import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * Business-layer wrapper over [NotesSyncManagerContract] (mirrors SyncNewsUseCase): drains queued
 * offline note mutations and exposes the reactive pending / conflict
 * counts for the UI.
 */
class SyncNotesUseCase(
    private val syncManager: NotesSyncManagerContract
) {

    /** Push queued offline mutations only (e.g. right after a local edit, to reach the server fast). */
    suspend fun push(account: NextcloudAccount): Result<Int> =
        syncManager.pushPending(account)

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account)

    /** Which notes are still waiting to upload, to mark them in the list. */
    fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> =
        syncManager.observePendingNoteIds(account)
}
