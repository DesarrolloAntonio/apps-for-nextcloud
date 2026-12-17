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
     * What the user has to know about the changes uploaded so far: the ones the server refused, or could not take as they
     * were. They wait here until somebody asks, because the queue is usually drained with Bookmarks closed, and asking
     * takes them away.
     */
    fun takeNotices(): List<String>

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    /** Which bookmarks are waiting to be uploaded, to mark them in the list as Notes does. */
    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>>
}
