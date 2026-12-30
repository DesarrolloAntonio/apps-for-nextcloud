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

    // CRUD operations
    suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack>

    /**
     * @param onServer the list as the server has it, if it has just been read. Without it, it is read here: the server
     *   wants the whole list, and what [request] does not change cannot go as the device has it, which may be behind.
     */
    suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest,
        onServer: Stack? = null
    ): Result<Stack>

    /** The lists of a board as they are on the server, without saving them. */
    suspend fun getServerStacks(boardId: Int): Result<List<Stack>> = Result.success(emptyList())

    suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit>

    suspend fun getPendingCreateStacks(boardId: Int): List<Stack>
    suspend fun getPendingUpdateStacks(boardId: Int): List<Stack>

    /** What was edited in one of [getPendingUpdateStacks]: `title`, `order`. Empty = not known, so all of it. */
    suspend fun getPendingUpdateFields(stackId: Int): Set<String> = emptySet()
    suspend fun getPendingDeleteStacks(boardId: Int): List<Stack>

    fun observePendingCreateStacks(boardId: Int): Flow<List<Stack>>
    fun observePendingUpdateStacks(boardId: Int): Flow<List<Stack>>
    fun observePendingDeleteStacks(boardId: Int): Flow<List<Stack>>

    // Global pending stacks observation (all boards)
    fun observeAllPendingCreateStacks(): Flow<List<Stack>>
    fun observeAllPendingUpdateStacks(): Flow<List<Stack>>
    fun observeAllPendingDeleteStacks(): Flow<List<Stack>>

    /** What has just been changed and the queue cannot go up at once: the same list would be sent twice. */
    suspend fun oneUploadAtATime(block: suspend () -> Unit) = block()

    /**
     * The change of a list is on the server. [sent] is the list as it was then, [fields] what was waiting in it (empty
     * = not known, so all), and [saved] the list as it is there: what has been changed in between is still waiting.
     */
    suspend fun stackUploaded(sent: Stack, saved: Stack, fields: Set<String>) = replacePendingStack(sent.id, saved)

    /**
     * Writes locally, in one go, the order the user has just left (position = index), and leaves it waiting to go up.
     * Call it before uploading the reorder: otherwise each server response arrives separately and the screen
     * goes through intermediate orders (the column "goes back" and then jumps).
     */
    suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) {}

    suspend fun markStackAsSynced(stackId: Int)

    /** Like `BoardRepository.discardPendingBoardUpdate`, for a list. */
    suspend fun discardPendingStackUpdate(stackId: Int) = markStackAsSynced(stackId)

    /** Undoes a pending local delete: the list is back. */
    suspend fun undoPendingStackDelete(stackId: Int)
    suspend fun replacePendingStack(oldId: Int, newStack: Stack)
    suspend fun deletePendingStack(stackId: Int)

    /** The list as it is on the device. */
    suspend fun getLocalStack(stackId: Int): Stack? = null

    /**
     * [newStack] takes the place of a list that somebody deleted, only with the cards that have something to upload:
     * the others were deleted with it.
     */
    suspend fun bringBackStack(oldId: Int, newStack: Stack) = replacePendingStack(oldId, newStack)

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
