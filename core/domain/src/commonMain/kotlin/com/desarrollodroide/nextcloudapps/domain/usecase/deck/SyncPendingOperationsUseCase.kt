package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository

import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.assignedUserUid
import com.desarrollodroide.nextcloudapps.model.deck.pendingLabelId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * UseCase for synchronizing pending offline operations with the server.
 * Adds business logic layer on top of SyncManager:
 * - Retry with exponential backoff
 * - Error handling and recovery
 * - Business validations
 */
class SyncPendingOperationsUseCase(
    private val syncManager: SyncManager,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository,
    // Needed to be able to really discard boards, labels and comments.
    private val boardRepository: BoardRepository,
    private val commentRepository: CommentRepository
) {

    /**
     * Sync all pending operations with the server.
     * Simple one-shot sync without retry.
     */
    suspend fun syncPendingOperations(account: NextcloudAccount): Result<Int> {
        return syncManager.syncPendingOperations(account)
    }

    /**
     * Get count of pending sync operations
     */
    suspend fun getPendingSyncCount(): Int {
        return syncManager.getPendingSyncCount()
    }
    
    /**
     * Observe count of pending sync operations reactively
     */
    fun observePendingSyncCount(): Flow<Int> {
        return syncManager.observePendingSyncCount()
    }
    
    /**
     * Observe list of pending operations reactively
     */
    fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return syncManager.observePendingSyncItems()
    }

    /**
     * Discard a pending operation without syncing it.
     * This removes the pending status and restores the entity to synced state,
     * or deletes it if it was a pending create/delete.
     *
     * For card operations, also clears the stacks ETag cache to force a refresh
     * that will properly clean up local data that no longer exists on the server.
     */
    suspend fun discardPendingOperation(operation: PendingSyncOperation): Result<Unit> {
        return runCatching {
            when (operation.type) {
                PendingSyncOperationType.CARD_CREATE -> {
                    // Card was created offline, delete it locally
                    cardRepository.deletePendingCard(operation.entityId)
                }
                PendingSyncOperationType.CARD_UPDATE -> {
                    // Card was modified offline, mark as synced (keep local changes)
                    cardRepository.markCardAsSynced(operation.entityId)
                    // Clear ETag to force refresh that may update/remove this card
                    clearStacksEtagForCard(operation.entityId)
                }
                PendingSyncOperationType.CARD_DELETE -> {
                    // Card was marked for deletion but couldn't sync (likely deleted on server)
                    // Delete it locally since it doesn't exist on server
                    cardRepository.deletePendingCard(operation.entityId)
                }
                PendingSyncOperationType.CARD_CLONE -> {
                    // Queued offline copy the user no longer wants: drop the optimistic placeholder
                    // card and its bridge row so it never reaches the server.
                    cardRepository.discardPendingClone(operation.entityId)
                }
                PendingSyncOperationType.STACK_CREATE -> {
                    stackRepository.deletePendingStack(operation.entityId)
                }
                PendingSyncOperationType.STACK_UPDATE -> {
                    stackRepository.discardPendingStackUpdate(operation.entityId)
                    // Without invalidating the ETag, the next refresh gives 304 and the discarded name stays on
                    // the phone.
                    clearStacksEtagForStack(operation.entityId)
                }
                PendingSyncOperationType.STACK_DELETE -> {
                    // Discarding the delete has to bring the list back: marked only as synced, `deletedAt`
                    // would keep it hidden.
                    stackRepository.undoPendingStackDelete(operation.entityId)
                }
                PendingSyncOperationType.BOARD_CREATE -> {
                    // Created offline and no longer wanted: the local row is dropped, it never reached the server.
                    boardRepository.deletePendingBoard(operation.entityId)
                }
                PendingSyncOperationType.BOARD_UPDATE -> {
                    // It leaves the queue and the next refresh brings the server's version. The list ETag has
                    // to be invalidated too: with a 304 the discarded title would stay on the phone, and the
                    // next PUT of the board (archiving, for example) would upload it.
                    boardRepository.discardPendingBoardUpdate(operation.entityId)
                }
                PendingSyncOperationType.BOARD_DELETE -> {
                    // Discarding the delete has to **bring the board back**. Marking it as synced is not enough:
                    // with `deletedAt` still set, every query hides it.
                    boardRepository.undoPendingBoardDelete(operation.entityId)
                }
                PendingSyncOperationType.LABEL_CREATE -> {
                    boardRepository.deletePendingLabel(operation.entityId)
                }
                PendingSyncOperationType.LABEL_UPDATE,
                PendingSyncOperationType.LABEL_DELETE -> {
                    boardRepository.markLabelAsSynced(operation.entityId)
                    // Labels arrive with the board list: same reason as BOARD_UPDATE.
                    boardRepository.clearBoardsCache()
                }
                PendingSyncOperationType.COMMENT_CREATE,
                PendingSyncOperationType.COMMENT_UPDATE,
                PendingSyncOperationType.COMMENT_DELETE -> {
                    commentRepository.deletePendingComment(operation.entityId)
                }
                // Assignments also fell into the `else`: the sheet's trash button did nothing.
                // There is no `else` anymore: a new type without a discard does not compile
                // instead of failing silently.
                PendingSyncOperationType.USER_ASSIGN,
                PendingSyncOperationType.USER_UNASSIGN -> discardUserAssignment(operation)
                PendingSyncOperationType.LABEL_ASSIGN,
                PendingSyncOperationType.LABEL_UNASSIGN -> discardCardLabel(operation)
            }
        }
    }

    private suspend fun discardUserAssignment(operation: PendingSyncOperation) {
        val uid = operation.assignedUserUid ?: return
        if (operation.type == PendingSyncOperationType.USER_ASSIGN) {
            // Only the queued row: if the server already has it assigned, that stays.
            cardRepository.discardPendingAssign(operation.entityId, uid)
        } else {
            // Goes back to SYNCED: still assigned, as on the server.
            cardRepository.markAssignedUserAsSynced(operation.entityId, uid)
        }
    }

    private suspend fun discardCardLabel(operation: PendingSyncOperation) {
        val labelId = operation.pendingLabelId ?: return
        if (operation.type == PendingSyncOperationType.LABEL_ASSIGN) {
            // It was set offline and never reached the server: remove the row and take it off the card.
            cardRepository.deletePendingCardLabel(operation.entityId, labelId)
        } else {
            // Goes back to SYNCED: the label is still set, as on the server.
            cardRepository.markCardLabelAsSynced(operation.entityId, labelId)
        }
    }

    /** Like [clearStacksEtagForCard], for a list. */
    private suspend fun clearStacksEtagForStack(stackId: Int) {
        try {
            stackRepository.clearStacksCache(cardRepository.getBoardIdForStack(stackId))
        } catch (_: Exception) {
            // The list may no longer exist; the full refresh will remove it.
        }
    }

    /**
     * Clear the stacks ETag cache for the board containing the given card.
     * This forces a full refresh on the next sync.
     */
    private suspend fun clearStacksEtagForCard(cardId: Int) {
        try {
            val stackId = stackRepository.getStackIdForCard(cardId)
            val boardId = cardRepository.getBoardIdForStack(stackId)
            stackRepository.clearStacksCache(boardId)
        } catch (_: Exception) {
            // Card or stack may not exist anymore, which is fine
        }
    }

    /**
     * Pending changes of one board: the board itself, its lists, cards, assignments, labels and comments.
     */
    @Suppress("UNCHECKED_CAST")
    fun observePendingSyncCountForBoard(boardId: Int, stackIds: Set<Int>): Flow<Int> {
        val otherPending = combine(
            listOf(
                cardRepository.observeAllCards(),
                cardRepository.observePendingAssignUsers(),
                cardRepository.observePendingUnassignUsers(),
                cardRepository.observePendingLabelAssignments(),
                cardRepository.observePendingLabelRemovals(),
                commentRepository.observePendingCreateComments(),
                commentRepository.observePendingUpdateComments(),
                commentRepository.observePendingDeleteComments(),
                boardRepository.observePendingUpdateBoards(),
                boardRepository.observePendingDeleteBoards(),
                boardRepository.observePendingCreateLabels(),
                boardRepository.observePendingUpdateLabels(),
                boardRepository.observePendingDeleteLabels()
            )
        ) { v: Array<List<*>> ->
            val cardIds = v[0].filterIsInstance<Card>()
                .filter { it.stackId in stackIds }.map { it.id }.toSet()
            val assignments = (v[1] + v[2]).filterIsInstance<AssignedUser>()
                .count { it.cardId in cardIds }
            val cardLabels = (v[3] + v[4]).filterIsInstance<PendingCardLabel>()
                .count { it.cardId in cardIds }
            val comments = (v[5] + v[6] + v[7]).filterIsInstance<Comment>()
                .count { it.objectId in cardIds }
            val boardPending = (v[8] + v[9]).filterIsInstance<Board>()
                .count { it.id == boardId }
            val labels = (v[10] + v[11] + v[12]).filterIsInstance<Label>()
                .count { it.boardId == boardId }
            assignments + cardLabels + comments + boardPending + labels
        }
        return combine(otherPending, listsAndCards(boardId, stackIds)) { a, b -> a + b }
    }

    @Suppress("UNCHECKED_CAST")
    private fun listsAndCards(boardId: Int, stackIds: Set<Int>): Flow<Int> {
        return combine(
            stackRepository.observePendingCreateStacks(boardId),
            stackRepository.observePendingUpdateStacks(boardId),
            stackRepository.observePendingDeleteStacks(boardId),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            cardRepository.observePendingCloneCards()
        ) { values: Array<*> ->
            val createStacks = values[0] as List<Stack>
            val updateStacks = values[1] as List<Stack>
            val deleteStacks = values[2] as List<Stack>
            val createCards = values[3] as List<Card>
            val updateCards = values[4] as List<Card>
            val deleteCards = values[5] as List<Card>
            val cloneCards = values[6] as List<Card>

            val boardCreateCards = createCards.filter { it.stackId in stackIds }
            val boardUpdateCards = updateCards.filter { it.stackId in stackIds }
            val boardDeleteCards = deleteCards.filter { it.stackId in stackIds }
            val boardCloneCards = cloneCards.filter { it.stackId in stackIds }

            createStacks.size + updateStacks.size + deleteStacks.size +
                boardCreateCards.size + boardUpdateCards.size + boardDeleteCards.size +
                boardCloneCards.size
        }
    }
}
