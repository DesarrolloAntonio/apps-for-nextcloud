package com.desarrollodroide.nextcloudapps.domain.repository.deck.board

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlinx.coroutines.flow.Flow

interface BoardRepository {
    // Core operations - Reactive (SSOT)
    fun observeBoards(account: NextcloudAccount): Flow<List<Board>>

    // One-time read operations (no reactive updates)
    suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board?
    
    // Separated sync operations for clean architecture
    suspend fun fetchBoardsFromServer(account: NextcloudAccount): Result<List<Board>>
    suspend fun mergeAndSaveBoards(serverBoards: List<Board>): Result<Unit>
    
    // Refresh operations - Update cache from server
    /**
     * Refresh a single board from the server.
     * 
     * @return Result<Boolean> where:
     *   - true = Board was modified and updated from server (200 OK)
     *   - false = Board was not modified, using cached version (304 Not Modified)
     */
    suspend fun refreshBoard(account: NextcloudAccount, boardId: Int): Result<Boolean>
    
    // CRUD operations
    suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board>
    suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board>
    suspend fun deleteBoard(account: NextcloudAccount, boardId: Int): Result<Unit>
    suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Int,
        withCards: Boolean = false,
        withAssignments: Boolean = false,
        withLabels: Boolean = false,
        withDueDate: Boolean = false,
        moveCardsToLeftStack: Boolean = false,
        restoreArchivedCards: Boolean = false
    ): Result<Board>
    
    // Cache operations
    suspend fun clearBoardsCache()
    suspend fun clearLocalCache()
    suspend fun hasCachedBoards(): Boolean
    
    // Sync-specific operations
    suspend fun getPendingCreateBoards(): List<Board>
    suspend fun getPendingUpdateBoards(): List<Board>

    /** What was edited in one of [getPendingUpdateBoards]: `title`, `color`, `archived`. Empty = not known, so all. */
    suspend fun getPendingUpdateFields(boardId: Int): Set<String> = emptySet()
    suspend fun getPendingDeleteBoards(): List<Board>

    /** The ones on the device, with the ones created offline. */
    suspend fun getLocalBoardIds(): Set<Int> = emptySet()

    /** What has just been done to a board and the queue cannot go up at once: the same one would be sent twice. */
    suspend fun oneUploadAtATime(block: suspend () -> Unit) = block()

    /**
     * The change of a board is on the server. [sent] is the board as it was then, [fields] what was waiting in it
     * (empty = not known, so all), and [saved] the board as it is there: what has been changed in between is still
     * waiting.
     */
    suspend fun boardUploaded(sent: Board, saved: Board, fields: Set<String>) = replacePendingBoard(sent.id, saved)

    suspend fun replacePendingBoard(oldId: Int, newBoard: Board)
    suspend fun markBoardAsSynced(boardId: Int)

    /**
     * Discards a pending edit: it leaves the queue and the next refresh brings the server's version.
     *
     * [markBoardAsSynced] is not enough: the offline edit sets `lastModified` = now, and the merge of two
     * SYNCED rows keeps the most recent one, i.e. the discarded local one. The real implementation sets
     * `lastModified` to 0 and forgets the ETag of the list, so the next refresh is not a 304.
     */
    suspend fun discardPendingBoardUpdate(boardId: Int) {
        markBoardAsSynced(boardId)
        clearBoardsCache()
    }

    /** Undoes a pending local delete: the board is back. */
    suspend fun undoPendingBoardDelete(boardId: Int)
    suspend fun deletePendingBoard(boardId: Int)

    // Pending count operations

    // Observable sync operations
    fun observePendingCreateBoards(): Flow<List<Board>>
    fun observePendingUpdateBoards(): Flow<List<Board>>
    fun observePendingDeleteBoards(): Flow<List<Board>>
    
    suspend fun shareBoard(account: NextcloudAccount, boardId: Int, participant: User): Result<Unit>
    suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int): Result<Unit>
    suspend fun updateBoardPermissions(account: NextcloudAccount, boardId: Int, aclId: Int, canEdit: Boolean, canShare: Boolean, canManage: Boolean): Result<Unit>
    suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String): Result<Unit>

    // Label operations
    suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String): Result<Label>
    suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String): Result<Label>
    suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int): Result<Unit>

    // Label Sync-specific operations
    suspend fun getPendingCreateLabels(): List<Label>
    suspend fun getPendingUpdateLabels(): List<Label>
    suspend fun getPendingDeleteLabels(): List<Label>

    /** What has just been done to a label and the queue cannot go up at once: the same one would be sent twice. */
    suspend fun oneLabelAtATime(block: suspend () -> Unit) = block()

    /**
     * The server has the label as [saved]. [sent] is how it was here then: what has been done to it since then is still
     * waiting.
     */
    suspend fun labelUploaded(sent: Label, saved: Label) = replacePendingLabel(sent.id, saved)

    /**
     * The server does not accept what was waiting in the label, [sent]. Unless it has changed, it is as [server] has
     * it.
     */
    suspend fun takeLabelOfServer(sent: Label, server: Label) = replacePendingLabel(sent.id, server)
    suspend fun replacePendingLabel(oldId: Int, newLabel: Label)
    suspend fun markLabelAsSynced(labelId: Int)
    suspend fun deletePendingLabel(labelId: Int)
    
    fun observePendingCreateLabels(): Flow<List<Label>>
    fun observePendingUpdateLabels(): Flow<List<Label>>
    fun observePendingDeleteLabels(): Flow<List<Label>>

    // Activity operations
    suspend fun getBoardActivity(boardId: Int): Result<List<Activity>>
    suspend fun getCardActivity(cardId: Int): Result<List<Activity>>
}
