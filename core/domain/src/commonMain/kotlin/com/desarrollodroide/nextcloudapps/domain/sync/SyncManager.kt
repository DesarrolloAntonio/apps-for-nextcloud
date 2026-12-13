package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import kotlinx.coroutines.flow.Flow

/**
 * Interface for managing synchronization of offline changes with the server
 */
interface SyncManager {
    /**
     * Sync all pending operations with the server
     * @param account The Nextcloud account
     * @param serverBoards Optional mutable snapshot of current server boards. If provided it will be mutated in place;
     *                     if null, the implementation will fetch a fresh snapshot from the API.
     * @return Result with the number of successfully synced operations
     */
    suspend fun syncPendingOperations(
        account: NextcloudAccount,
        serverBoards: MutableList<Board>? = null
    ): Result<Int>
    
    /**
     * Get the count of pending sync operations
     */
    suspend fun getPendingSyncCount(): Int
    
    /**
     * Observe the count of pending sync operations reactively
     */
    fun observePendingSyncCount(): Flow<Int>
    
    /**
     * Observe the list of pending sync operations with details
     */
    fun observePendingSyncItems(): Flow<List<PendingSyncOperation>>
}
