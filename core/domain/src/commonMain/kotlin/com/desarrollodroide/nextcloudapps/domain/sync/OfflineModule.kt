package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * A module that keeps data of the account on the device and takes changes without a connection.
 *
 * Uploading what is waiting, saying what would be lost and signing out go through all of them without knowing any. A new
 * one implements this and is registered in the Koin module of its own use cases, and there is no list to remember:
 *
 * `factory<OfflineModule>(named("notes")) { NotesOfflineModule(get(), get()) }`
 *
 * It needs the name: without it, Koin keeps only the last one.
 */
interface OfflineModule {
    /** For the log. */
    val name: String

    /**
     * Its queue fills just by looking: every article that scrolls past is a change. So a change does not start an
     * upload, and what the user has written in the other modules goes up first.
     */
    val isFilledByReading: Boolean get() = false

    /** @return how many changes it uploaded. It can go well and leave some waiting: see [observePendingCount]. */
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /** The changes that [pushPending] still has to take to the server. */
    fun observePendingCount(account: NextcloudAccount): Flow<Int>

    /** What [clearLocalData] would lose: also what waits for the user to decide, which nothing uploads until then. */
    fun observeOnlyHereCount(account: NextcloudAccount): Flow<Int> = observePendingCount(account)

    /**
     * Deletes everything it keeps of the account: the tables, and what it knows about the server. If an ETag survived,
     * the next one to sign in would get a 304 over an empty database, and would see nothing.
     */
    suspend fun clearLocalData()
}
