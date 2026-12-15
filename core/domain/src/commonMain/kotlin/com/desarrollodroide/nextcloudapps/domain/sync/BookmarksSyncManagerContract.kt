package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * Sync of the Bookmarks changes queued offline.
 *
 * Owns no coroutine scope; the caller decides when to sync.
 */
interface BookmarksSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /**
     * Reasons for the submissions the server REJECTED in the last push, so the UI can report them.
     * `pushPending` only returns how many items were uploaded. Empty = the push was clean.
     */
    val lastPushErrors: List<String>

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    /** Which bookmarks are waiting to be uploaded, to mark them in the list as Notes does. */
    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>>
}
