package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * How many changes made offline still have not reached the server, adding up **all four modules**.
 *
 * The logout warning uses it: signing out deletes the local databases and, with them, that queue.
 * A new module with an offline queue has to be added here.
 */
class ObservePendingOfflineChangesUseCase(
    private val deckSyncManager: SyncManager,
    private val notesSyncManager: NotesSyncManagerContract,
    private val bookmarksSyncManager: BookmarksSyncManagerContract,
    private val newsSyncManager: NewsSyncManagerContract
) {
    /**
     * @param includeNews `false` for the trigger of the automatic upload while the app is open.
     * News fills its queue **just by reading**: every article that scrolls past becomes pending.
     * If that schedules the upload, the list syncs non-stop while you read. News uploads its own
     * changes when switching feed or folder and when the app goes to the background.
     */
    operator fun invoke(account: NextcloudAccount, includeNews: Boolean = true): Flow<Int> = combine(
        // The Deck queue is global; the other three are per account.
        deckSyncManager.observePendingSyncCount(),
        notesSyncManager.observePendingSyncCount(account),
        bookmarksSyncManager.observePendingSyncCount(account),
        if (includeNews) newsSyncManager.observePendingSyncCount(account.id) else flowOf(0)
    ) { deck, notes, bookmarks, news -> deck + notes + bookmarks + news }

    /**
     * What is only on this device, and would be lost by deleting its data: also the notes that wait for the user to
     * choose a version, which nothing uploads until then.
     */
    fun onlyHere(account: NextcloudAccount): Flow<Int> =
        combine(invoke(account), notesSyncManager.observeConflictCount(account)) { waiting, conflicts ->
            waiting + conflicts
        }
}
