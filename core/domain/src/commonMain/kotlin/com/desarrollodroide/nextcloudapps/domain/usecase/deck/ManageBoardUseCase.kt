package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlinx.coroutines.flow.Flow

class ManageBoardUseCase(
    private val boardRepository: BoardRepository,
    private val syncManager: SyncManager
) {
    
    /**
     * Observe boards reactively.
     * Pure observation without side effects.
     */
    fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return boardRepository.observeBoards(account)
    }
    
    /**
     * Sync boards with server.
     * Acts as the true orchestrator of the sync process:
     * 1) Fetches boards from server (single API call)
     * 2) Syncs pending operations using fetched boards
     * 3) Re-fetches boards if updates were pushed
     * 4) Merges and saves to database
     */
    suspend fun syncBoards(
        account: NextcloudAccount,
        details: Boolean = false
    ): Result<Unit> {
        return runCatching {
            // Step 1: Fetch boards from server (single API call)
            // The initial snapshot is required to correctly resolve pending creates and updates:
            // - it lets the sync manager detect if a "new" board already exists remotely (duplicate create)
            // - it carries lastModified information needed for conflict detection on updates.
            val initialBoards = boardRepository.fetchBoardsFromServer(account, details)
                .getOrElse { throw it }

            // Step 2: Sync pending operations using the fetched boards
            val syncedCount = syncManager.syncPendingOperations(account, initialBoards)
                .getOrElse { throw it }

            // Step 2b: Refresh boards after pending operations were applied (only when changes were pushed)
            val boardsForMerge = if (syncedCount > 0) {
                boardRepository.fetchBoardsFromServer(account, details)
                    .getOrElse { throw it }
            } else {
                initialBoards
            }

            // Step 3: Merge server boards with local and save to database
            boardRepository.mergeAndSaveBoards(boardsForMerge, details)
                .getOrElse { throw it }
        }
    }
    
    /**
     * Get a single board
     */
    suspend fun getBoard(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Board> {
        return boardRepository.getBoard(account, boardId)
    }
    
    /**
     * Update board title
     */
    suspend fun updateBoardTitle(
        account: NextcloudAccount,
        boardId: Int,
        board: Board,
        newTitle: String
    ): Result<Board> {
        // Validate title
        if (newTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Board title cannot be empty"))
        }
        if (newTitle.length > 100) {
            return Result.failure(IllegalArgumentException("Board title cannot exceed 100 characters"))
        }
        
        val request = UpdateBoardRequest(
            title = newTitle,
            color = board.color,
            archived = board.archived
        )
        
        return boardRepository.updateBoard(account, boardId, request)
    }
    
    /**
     * Update board color
     */
    suspend fun updateBoardColor(
        account: NextcloudAccount,
        boardId: Int,
        board: Board,
        newColor: String
    ): Result<Board> {
        // Validate color
        if (!newColor.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(IllegalArgumentException("Color must be a valid hex color (6 characters)"))
        }
        
        val request = UpdateBoardRequest(
            title = board.title,
            color = newColor,
            archived = board.archived
        )
        
        return boardRepository.updateBoard(account, boardId, request)
    }
    
    /**
     * Archive a board
     */
    suspend fun archiveBoard(
        account: NextcloudAccount,
        boardId: Int,
        board: Board
    ): Result<Board> {
        if (board.archived) {
            return Result.failure(IllegalStateException("Board is already archived"))
        }
        
        val request = UpdateBoardRequest(
            title = board.title,
            color = board.color,
            archived = true
        )
        
        return boardRepository.updateBoard(account, boardId, request)
    }
    
    /**
     * Unarchive a board
     */
    suspend fun unarchiveBoard(
        account: NextcloudAccount,
        boardId: Int,
        board: Board
    ): Result<Board> {
        if (!board.archived) {
            return Result.failure(IllegalStateException("Board is not archived"))
        }
        
        val request = UpdateBoardRequest(
            title = board.title,
            color = board.color,
            archived = false
        )
        
        return boardRepository.updateBoard(account, boardId, request)
    }
    
    /**
     * Delete a board
     * Warning: This will delete all stacks and cards in the board
     */
    suspend fun deleteBoard(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit> {
        return boardRepository.deleteBoard(account, boardId)
    }
    
    /**
     * Clone a board with options
     */
    suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Int,
        withCards: Boolean = false,
        withAssignments: Boolean = false,
        withLabels: Boolean = false,
        withDueDate: Boolean = false,
        moveCardsToLeftStack: Boolean = false,
        restoreArchivedCards: Boolean = false
    ): Result<Board> {
        return boardRepository.cloneBoard(
            account = account,
            boardId = boardId,
            withCards = withCards,
            withAssignments = withAssignments,
            withLabels = withLabels,
            withDueDate = withDueDate,
            moveCardsToLeftStack = moveCardsToLeftStack,
            restoreArchivedCards = restoreArchivedCards
        )
    }
    
    /**
     * Clear boards cache
     */
    fun clearBoardsCache() {
        boardRepository.clearBoardsCache()
    }
    
    /**
     * Clear local cache (for debugging)
     */
    suspend fun clearLocalCache() {
        boardRepository.clearLocalCache()
    }
}
