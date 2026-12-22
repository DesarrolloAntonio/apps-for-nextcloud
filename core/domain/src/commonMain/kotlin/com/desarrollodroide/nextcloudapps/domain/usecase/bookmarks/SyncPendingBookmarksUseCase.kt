package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Business-layer wrapper over [BookmarksSyncManagerContract]: drains queued offline bookmark mutations and
 * exposes the reactive pending-sync count for the UI badge.
 */
class SyncPendingBookmarksUseCase(
    private val syncManager: BookmarksSyncManagerContract
) {

    /** Push queued offline mutations only (e.g. on app foreground / pull-to-refresh). */
    suspend fun push(account: NextcloudAccount): Result<Int> =
        syncManager.pushPending(account)

    /** See [BookmarksSyncManagerContract.notices]. */
    val notices: StateFlow<List<UiText>> get() = syncManager.notices

    fun noticesShown(shown: List<UiText>) = syncManager.noticesShown(shown)

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account)

    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> =
        syncManager.observePendingBookmarkIds(account)
}
