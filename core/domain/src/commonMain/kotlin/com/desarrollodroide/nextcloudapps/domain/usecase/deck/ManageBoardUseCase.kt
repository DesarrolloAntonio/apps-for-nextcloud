package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ManageBoardUseCase(
    private val boardRepository: BoardRepository,
    private val syncManager: SyncManager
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
     * IMPORTANT: ETags are NOT used if anything is pending, of whatever type: the server would answer that nothing has
     * changed, and the queue is uploaded with what it sends.
     */
    suspend fun syncBoards(account: NextcloudAccount): Result<Unit> = syncMutex.withLock { downloadAndMerge(account) }

    /** Two syncs at once would merge the answer of one with what the repository noted down for the other. */
    private val syncMutex = Mutex()

    private suspend fun downloadAndMerge(account: NextcloudAccount): Result<Unit> {
        return suspendRunCatching {
            val pending = syncManager.getPendingSyncCount()

            if (pending > 0) {
                logger.d { "🔄 $pending pending operations - clearing ETag cache to force full sync" }
                boardRepository.clearBoardsCache()
            } else {
                logger.d { "✅ No pending operations - ETags will be used if available" }
            }

            val initialBoards = boardRepository.fetchBoardsFromServer(account)
                .getOrElse { error ->
                    if (error is NotModifiedException) {
                        // Check if we actually have cached data
                        if (boardRepository.hasCachedBoards()) {
                            logger.d { "📦 Boards not modified (304) - using cached data" }
                            return Result.success(Unit)
                        } else {
                            // Cache is empty (e.g., after DB migration), force a full reload
                            logger.d { "📦 Got 304 but cache is empty - clearing ETag and retrying" }
                            boardRepository.clearBoardsCache()
                            // Retry the fetch - this will now get full data
                            return downloadAndMerge(account)
                        }
                    }
                    throw error
                }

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
        newTitle: String
    ): Result<Board> {
        // Validate title
        if (newTitle.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.BOARD_TITLE_EMPTY))
        }
        if (newTitle.length > 100) {
            return Result.failure(InvalidInputException(UiMessage.BOARD_TITLE_TOO_LONG.text(100)))
        }
        
        return boardRepository.updateBoard(account, boardId, UpdateBoardRequest(title = newTitle))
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
            return Result.failure(NotPossibleException(UiMessage.BOARD_ALREADY_ARCHIVED))
        }
        
        return boardRepository.updateBoard(account, boardId, UpdateBoardRequest(archived = true))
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
            return Result.failure(NotPossibleException(UiMessage.BOARD_NOT_IN_ARCHIVE))
        }
        
        return boardRepository.updateBoard(account, boardId, UpdateBoardRequest(archived = false))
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

    suspend fun shareBoard(
        account: NextcloudAccount,
        boardId: Int,
        participant: User
    ): Result<Unit> {
        return boardRepository.shareBoard(
            account = account,
            boardId = boardId,
            participant = participant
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
    ): Result<Label> {
        if (title.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.LABEL_TITLE_EMPTY))
        }
        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(InvalidInputException(UiMessage.COLOR_NOT_VALID))
        }
        return boardRepository.createLabel(account, boardId, title, color)
    }

    suspend fun updateLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int,
        title: String,
        color: String
    ): Result<Label> {
        if (title.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.LABEL_TITLE_EMPTY))
        }
        if (!color.matches(Regex("^[0-9A-Fa-f]{6}$"))) {
            return Result.failure(InvalidInputException(UiMessage.COLOR_NOT_VALID))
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
