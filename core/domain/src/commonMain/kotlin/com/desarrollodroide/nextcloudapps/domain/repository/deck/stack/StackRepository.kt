package com.desarrollodroide.nextcloudapps.domain.repository.deck.stack

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import kotlinx.coroutines.flow.Flow

interface StackRepository {
    // Fetch and observe
    suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>>

    fun observeStacks(
        boardId: Int
    ): Flow<List<Stack>>

    suspend fun refreshStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit>

    // CRUD operations
    suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack>

    suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest
    ): Result<Stack>

    suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit>
    
    // Sync-specific methods for offline support
    suspend fun hasPendingOperations(boardId: Int): Boolean
    
    suspend fun getPendingCreateStacks(boardId: Int): List<Stack>
    suspend fun getPendingUpdateStacks(boardId: Int): List<Stack>
    suspend fun getPendingDeleteStacks(boardId: Int): List<Stack>
    
    // Pending count operations (by boardId)
    suspend fun getPendingCreateStacksCount(boardId: Int): Int
    suspend fun getPendingUpdateStacksCount(boardId: Int): Int
    suspend fun getPendingDeleteStacksCount(boardId: Int): Int

    // Total pending count operations (across all boards)
    suspend fun getTotalPendingCreateStacksCount(): Int
    suspend fun getTotalPendingUpdateStacksCount(): Int
    suspend fun getTotalPendingDeleteStacksCount(): Int
    
    fun observePendingCreateStacks(boardId: Int): Flow<List<Stack>>
    fun observePendingUpdateStacks(boardId: Int): Flow<List<Stack>>
    fun observePendingDeleteStacks(boardId: Int): Flow<List<Stack>>

    // Global pending stacks observation (all boards)
    fun observeAllPendingCreateStacks(): Flow<List<Stack>>
    fun observeAllPendingUpdateStacks(): Flow<List<Stack>>
    fun observeAllPendingDeleteStacks(): Flow<List<Stack>>

    /**
     * Writes locally, in one go, the order the user has just left (position = index).
     * It is called before uploading the reorder: otherwise each server response arrived separately
     * and the screen went through intermediate orders (the column "went back" and then jumped).
     */
    suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) {}

    suspend fun markStackAsSynced(stackId: Int)

    /** Like `BoardRepository.discardPendingBoardUpdate`, for a list. */
    suspend fun discardPendingStackUpdate(stackId: Int) = markStackAsSynced(stackId)

    /** Undoes a pending local delete: the list is back. */
    suspend fun undoPendingStackDelete(stackId: Int)
    suspend fun replacePendingStack(oldId: Int, newStack: Stack)
    suspend fun deletePendingStack(stackId: Int)

    /**
     * Clear the ETag cache for stacks of a specific board.
     * This forces a full refresh on the next sync.
     */
    suspend fun clearStacksCache(boardId: Int)

    /**
     * Deletes the stack ETags of ALL boards (`deck_stacks_etag_*`).
     *
     * Those ETags live in Settings, not in Room, so `clearLocalCache()` empties the database and
     * leaves them intact. After a logout + login, the client still sends the `If-None-Match` of the
     * previous session, the server answers 304 and the boards look EMPTY until something invalidates
     * the cache. [clearStacksCache] does not work here because it needs the id of each board, and by
     * then the boards table is already deleted.
     */
    suspend fun clearAllStacksEtags()

    suspend fun hasLocalCards(boardId: Int): Boolean

    /**
     * Fetches archived cards from the server and saves them to the local database.
     * The regular /stacks endpoint does not return archived cards, so this method
     * calls the /stacks/archived endpoint separately.
     */
    suspend fun fetchArchivedCards(boardId: Int): Result<Unit>

    // Helper method to get stack ID for a card
    suspend fun getStackIdForCard(cardId: Int): Int

    /**
     * Ids of the stacks this board has stored on the phone.
     *
     * When draining a column created offline we have to check whether the server already has an
     * identical one (the earlier POST may have arrived and the response got lost) and adopt it
     * instead of duplicating. A server stack that is ALREADY a local row does not count as a twin:
     * adopting it would merge two different columns into one.
     */
    suspend fun getLocalStackIds(boardId: Int): Set<Int>
}
