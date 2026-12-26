package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import kotlinx.coroutines.flow.first

/**
 * What [SyncAllPendingChangesUseCase] left behind: how many changes it uploaded, which modules failed and how many
 * changes are still waiting. A module that uploads some of its changes and not others does not fail.
 */
data class PendingSyncOutcome(
    val synced: Int,
    val failedModules: List<String>,
    val stillWaiting: Int = 0
) {
    val allSucceeded: Boolean get() = failedModules.isEmpty() && stillWaiting == 0
}

/**
 * Uploads whatever is left in the offline queue of **all four modules**, one after another.
 *
 * The screens only upload their own module, so without this a bookmark saved offline from the share sheet would
 * stay on the phone until Bookmarks is opened. It calls the same uploads the screens use (the
 * `SyncPending*UseCase` of each module are thin wrappers over these same managers). It is triggered outside the
 * screens by Android (WorkManager, when the network comes back, even if the app is closed) and iOS (on
 * returning to the foreground and in the background with `BGTaskScheduler`).
 *
 * A module that fails does not stop the others. It is the pair of [ObservePendingOfflineChangesUseCase]: a new
 * module with an offline queue has to be added to both.
 */
class SyncAllPendingChangesUseCase(
    private val authRepository: AuthRepository,
    private val observePendingChanges: ObservePendingOfflineChangesUseCase,
    private val deckSyncManager: SyncManager,
    private val notesSyncManager: NotesSyncManagerContract,
    private val bookmarksSyncManager: BookmarksSyncManagerContract,
    private val newsSyncManager: NewsSyncManagerContract
) {
    /** How many changes are still not uploaded, adding up the four modules. 0 without a session. */
    suspend fun pendingCount(): Int {
        val account = authRepository.getCurrentSession() ?: return 0
        return observePendingChanges(account).first()
    }

    suspend operator fun invoke(): PendingSyncOutcome {
        val account = authRepository.getCurrentSession() ?: return PendingSyncOutcome(0, emptyList())
        var synced = 0
        val failed = mutableListOf<String>()

        suspend fun run(module: String, push: suspend () -> Result<Int>) {
            val result = try {
                push()
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { synced += it }.onFailure { failed += module }
        }

        run("bookmarks") { bookmarksSyncManager.pushPending(account) }
        run("notes") { notesSyncManager.pushPending(account) }
        run("deck") { deckSyncManager.syncPendingOperations(account) }
        run("news") { newsSyncManager.pushPendingChanges(account.id, waitForInFlight = true) }

        return PendingSyncOutcome(synced, failed, stillWaiting = observePendingChanges(account).first())
    }
}
