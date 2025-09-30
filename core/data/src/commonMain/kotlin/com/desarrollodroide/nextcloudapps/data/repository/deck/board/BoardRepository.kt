package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlinx.coroutines.flow.Flow

interface BoardRepository {
    // Core operations
    fun observeBoards(account: NextcloudAccount): Flow<List<Board>>
    fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?>
    suspend fun syncBoards(account: NextcloudAccount, details: Boolean): Result<Unit>
    suspend fun syncBoards(account: NextcloudAccount, details: Boolean, syncManager: SyncManager?): Result<Unit>
    
    // Separated sync operations for clean architecture
    suspend fun fetchBoardsFromServer(account: NextcloudAccount, details: Boolean): Result<List<Board>>
    suspend fun mergeAndSaveBoards(serverBoards: List<Board>, details: Boolean): Result<Unit>
    
    // CRUD operations
    suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board>
    suspend fun getBoard(account: NextcloudAccount, boardId: Int): Result<Board>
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
    fun clearBoardsCache()
    suspend fun clearLocalCache()
    
    // Sync-specific operations
    suspend fun getPendingCreateBoards(): List<Board>
    suspend fun getPendingUpdateBoards(): List<Board>
    suspend fun getPendingDeleteBoards(): List<Board>
    suspend fun replacePendingBoard(oldId: Int, newBoard: Board)
    suspend fun markBoardAsSynced(boardId: Int)
    suspend fun deletePendingBoard(boardId: Int)
    
    // Observable sync operations
    fun observePendingCreateBoards(): Flow<List<Board>>
    fun observePendingUpdateBoards(): Flow<List<Board>>
    fun observePendingDeleteBoards(): Flow<List<Board>>
}
