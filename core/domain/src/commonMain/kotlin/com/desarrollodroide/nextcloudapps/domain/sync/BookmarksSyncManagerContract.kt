package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * Sync of the Bookmarks changes queued offline. [pushPending] drains the queue; [pullUpdates]
 * refreshes from the server without overwriting unsynced local changes.
 *
 * Owns no coroutine scope; the caller decides when to sync.
 */
interface BookmarksSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /**
     * Reasons for the submissions the server REJECTED in the last push, so the UI can report them.
     * `pushPending` returns how many items were uploaded, and until now the ones that failed only
     * left a `logger.e`: the user saw "all good" while their folder stayed in the queue retrying
     * forever. Empty = the push was clean.
     */
    val lastPushErrors: List<String>
    suspend fun pullUpdates(account: NextcloudAccount): Result<Unit>
    suspend fun performFullSync(account: NextcloudAccount): Result<Unit>
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>
    /** Which bookmarks are waiting to be uploaded, to mark them in the list as Notes does. */
    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> =
        kotlinx.coroutines.flow.flowOf(emptySet())
}
