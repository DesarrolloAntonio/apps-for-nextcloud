package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Sync of the Bookmarks changes queued offline.
 *
 * Owns no coroutine scope; the caller decides when to sync.
 */
interface BookmarksSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /**
     * What the user has to know about the changes uploaded so far: the ones the server refused, or could not take as they
     * were. They wait here until [noticesShown], because the queue is usually drained with Bookmarks closed.
     */
    val notices: StateFlow<List<UiText>>
    fun noticesShown(shown: List<UiText>)

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    /** Which bookmarks are waiting to be uploaded, to mark them in the list as Notes does. */
    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>>
}
