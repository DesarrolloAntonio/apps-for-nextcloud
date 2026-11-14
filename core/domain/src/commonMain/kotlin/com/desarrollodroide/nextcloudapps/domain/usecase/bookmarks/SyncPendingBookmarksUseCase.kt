package com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks

import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * Business-layer wrapper over [BookmarksSyncManagerContract] (mirrors SyncNotesUseCase): drains
 * queued offline bookmark mutations and refreshes from the server, and exposes the reactive
 * pending-sync count for the UI badge. F3 of docs/OFFLINE_FIRST_WRITES_PLAN.md.
 *
 * Distinct from [SyncBookmarksUseCase], which is the older folder-hash diff helper.
 */
class SyncPendingBookmarksUseCase(
    private val syncManager: BookmarksSyncManagerContract
) {
    /** Push queued offline mutations, then pull the latest from the server. */
    suspend fun syncAll(account: NextcloudAccount): Result<Unit> =
        syncManager.performFullSync(account)

    /** Push queued offline mutations only (e.g. on app foreground / pull-to-refresh). */
    suspend fun push(account: NextcloudAccount): Result<Int> =
        syncManager.pushPending(account)

    /** Motivos de lo que el servidor rechazó en el último push (vacío si fue limpio). */
    val lastPushErrors: List<String> get() = syncManager.lastPushErrors

    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        syncManager.observePendingSyncCount(account)

    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> =
        syncManager.observePendingBookmarkIds(account)
}
