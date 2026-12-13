package com.desarrollodroide.nextcloudapps.domain.repository.deck.board

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlinx.coroutines.flow.Flow

interface BoardRepository {
    // Core operations - Reactive (SSOT)
    fun observeBoards(account: NextcloudAccount): Flow<List<Board>>
    fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?>
    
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
    
    // Check if there are pending operations
    suspend fun hasPendingOperations(): Boolean
    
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
    suspend fun getPendingDeleteBoards(): List<Board>
    suspend fun replacePendingBoard(oldId: Int, newBoard: Board)
    suspend fun markBoardAsSynced(boardId: Int)

    /**
     * Descarta una edición pendiente: sale de la cola y el siguiente refresco trae la del servidor.
     *
     * No basta con [markBoardAsSynced]: la edición sin red dejó `lastModified` = ahora, y la mezcla
     * de dos filas SYNCED se queda con la más reciente, o sea con la local descartada; y la lista
     * daba 304 de todos modos (autopass 2026-10-07). La implementación real pone `lastModified` a 0.
     */
    suspend fun discardPendingBoardUpdate(boardId: Int) {
        markBoardAsSynced(boardId)
        clearBoardsCache()
    }

    /** Deshace un borrado local pendiente: el tablero vuelve a estar (QA-A5-01). */
    suspend fun undoPendingBoardDelete(boardId: Int)
    suspend fun deletePendingBoard(boardId: Int)

    // Pending count operations
    suspend fun getPendingCreateBoardsCount(): Int
    suspend fun getPendingUpdateBoardsCount(): Int
    suspend fun getPendingDeleteBoardsCount(): Int
    
    // Observable sync operations
    fun observePendingCreateBoards(): Flow<List<Board>>
    fun observePendingUpdateBoards(): Flow<List<Board>>
    fun observePendingDeleteBoards(): Flow<List<Board>>
    
    suspend fun shareBoard(account: NextcloudAccount, boardId: Int, userName: String): Result<Unit>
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
