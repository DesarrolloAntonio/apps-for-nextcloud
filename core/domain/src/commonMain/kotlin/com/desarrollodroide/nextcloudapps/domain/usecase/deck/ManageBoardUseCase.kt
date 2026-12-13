package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import kotlinx.coroutines.flow.Flow
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class ManageBoardUseCase(
    private val boardRepository: BoardRepository,
    private val cardRepository: CardRepository,
    private val syncManager: SyncManager,
    private val preferencesRepository: DeckPreferencesRepository
) {

    private val logger = Logger.withTag("ManageBoardUseCase")
    
    /**
     * Observe boards reactively.
     * Pure observation without side effects.
     */
    fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return boardRepository.observeBoards(account)
    }
    
    /**
     * Observe a single board reactively.
     * Pure observation without side effects.
     */
    fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?> {
        return boardRepository.observeBoard(account, boardId)
    }
    
    /**
     * Get a single board (one-time read from Room).
     * No reactive updates.
     */
    suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board? {
        return boardRepository.getBoard(account, boardId)
    }
    
    /**
     * Sync boards with server.
     * Always fetches with details=true to get ACL and labels.
     * Uses ETags to avoid unnecessary data transfer when boards haven't changed.
     *
     * IMPORTANT: ETags are NOT used if there are pending operations, because we need
     * fresh server data to properly sync and resolve conflicts.
     */
    @OptIn(ExperimentalTime::class)
    suspend fun syncBoards(account: NextcloudAccount): Result<Unit> {
        return runCatching {
            val hasPendingBoardOperations = boardRepository.hasPendingOperations()
            val hasPendingCardOperations = cardRepository.hasPendingOperations()
            val hasPendingOperations = hasPendingBoardOperations || hasPendingCardOperations

            if (hasPendingOperations) {
                logger.d { "🔄 Pending operations detected (boards=$hasPendingBoardOperations, cards=$hasPendingCardOperations) - clearing ETag cache to force full sync" }
                boardRepository.clearBoardsCache()
                preferencesRepository.clearBoardsSyncNotModified()
            } else {
                logger.d { "✅ No pending operations - ETags will be used if available" }
            }

            val initialBoards = boardRepository.fetchBoardsFromServer(account)
                .getOrElse { error ->
                    if (error is com.desarrollodroide.nextcloudapps.model.NotModifiedException) {
                        // Check if we actually have cached data
                        if (boardRepository.hasCachedBoards()) {
                            logger.d { "📦 Boards not modified (304) - using cached data" }
                            // Record that we got 304 - boards haven't changed, so stacks/cards are also up to date
                            preferencesRepository.setLastBoardsSyncNotModified(Clock.System.now().epochSeconds)
                            return Result.success(Unit)
                        } else {
                            // Cache is empty (e.g., after DB migration), force a full reload
                            logger.d { "📦 Got 304 but cache is empty - clearing ETag and retrying" }
                            boardRepository.clearBoardsCache()
                            // Retry the fetch - this will now get full data
                            return syncBoards(account)
                        }
                    }
                    throw error
                }

            // We got new data from server, clear the 304 flag
            preferencesRepository.clearBoardsSyncNotModified()

            val serverSnapshot = initialBoards.toMutableList()

            syncManager.syncPendingOperations(account, serverSnapshot)
                .getOrElse { throw it }

            boardRepository.mergeAndSaveBoards(serverSnapshot)
                .getOrElse { throw it }
        }
    }
    
    /**
     * Refresh a single board from server
     */
    suspend fun refreshBoard(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit> {
        return boardRepository.refreshBoard(account, boardId).map { Unit }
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
    suspend fun clearBoardsCache() {
        boardRepository.clearBoardsCache()
    }
    
    /**
     * Clear local cache (for debugging)
     */
    suspend fun clearLocalCache() {
        boardRepository.clearLocalCache()
    }
    
    suspend fun shareBoard(
        account: NextcloudAccount,
        boardId: Int,
        userName: String
    ): Result<Unit> {
        return boardRepository.shareBoard(
            account = account,
            boardId = boardId,
            userName = userName
        )
    }
    
    suspend fun removeUserFromBoard(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int
    ): Result<Unit> {
        return boardRepository.removeUserFromBoard(
            account = account,
            boardId = boardId,
            aclId = aclId
        )
    }
    
    suspend fun updateBoardPermissions(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ): Result<Unit> {
        return boardRepository.updateBoardPermissions(
            account = account,
            boardId = boardId,
            aclId = aclId,
            canEdit = canEdit,
            canShare = canShare,
            canManage = canManage
        )
    }
    
    suspend fun transferBoardOwnership(
        account: NextcloudAccount,
        boardId: Int,
        newOwnerUid: String
    ): Result<Unit> {
        return boardRepository.transferBoardOwnership(
            account = account,
            boardId = boardId,
            newOwnerUid = newOwnerUid
        )
    }

    // Label management
    suspend fun createLabel(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        color: String
    ): Result<com.desarrollodroide.nextcloudapps.model.deck.Label> {
        if (title.isBlank()) {
            return Result.failure(IllegalArgumentException("Label title cannot be empty"))
        }
        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(IllegalArgumentException("Color must be a valid hex color (6 characters)"))
        }
        return boardRepository.createLabel(account, boardId, title, color)
    }

    suspend fun updateLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int,
        title: String,
        color: String
    ): Result<com.desarrollodroide.nextcloudapps.model.deck.Label> {
        if (title.isBlank()) {
            return Result.failure(IllegalArgumentException("Label title cannot be empty"))
        }
        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(IllegalArgumentException("Color must be a valid hex color (6 characters)"))
        }
        return boardRepository.updateLabel(account, boardId, labelId, title, color)
    }

    suspend fun deleteLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int
    ): Result<Unit> {
        return boardRepository.deleteLabel(account, boardId, labelId)
    }

    // Activity operations
    suspend fun getBoardActivity(boardId: Int): Result<List<Activity>> {
        return boardRepository.getBoardActivity(boardId)
    }

    suspend fun getCardActivity(cardId: Int): Result<List<Activity>> {
        return boardRepository.getCardActivity(cardId)
    }
}
