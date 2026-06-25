package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.pow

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
    private val cardRepository: CardRepository
) {
    
    /**
     * Sync all pending operations with the server.
     * Simple one-shot sync without retry.
     */
    suspend fun syncPendingOperations(account: NextcloudAccount): Result<Int> {
        return syncManager.syncPendingOperations(account)
    }
    
    /**
     * Sync with automatic retry on failure.
     * Uses exponential backoff: 1s, 2s, 4s, 8s...
     */
    suspend fun syncWithRetry(
        account: NextcloudAccount,
        maxRetries: Int = 3
    ): Result<Int> {
        repeat(maxRetries) { attempt ->
            val result = syncManager.syncPendingOperations(account)
            
            if (result.isSuccess) {
                return result
            }
            
            // Don't delay after last attempt
            if (attempt < maxRetries - 1) {
                val delayMs = 2.0.pow(attempt).toLong() * 1000
                delay(delayMs)
            }
        }
        
        return Result.failure(
            Exception("Failed to sync after $maxRetries attempts")
        )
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
                    stackRepository.markStackAsSynced(operation.entityId)
                }
                PendingSyncOperationType.STACK_DELETE -> {
                    stackRepository.markStackAsSynced(operation.entityId)
                }
                else -> {
                    // For other types (boards, labels, etc.), just log for now
                    // These can be implemented as needed
                }
            }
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
     * Observe pending sync count for a specific board.
     * Combines stack and card pending operations filtered by board.
     */
    @Suppress("UNCHECKED_CAST")
    fun observePendingSyncCountForBoard(boardId: Int, stackIds: Set<Int>): Flow<Int> {
        return combine(
            stackRepository.observePendingCreateStacks(boardId),
            stackRepository.observePendingUpdateStacks(boardId),
            stackRepository.observePendingDeleteStacks(boardId),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            cardRepository.observePendingCloneCards()
        ) { values: Array<*> ->
            val createStacks = values[0] as List<com.desarrollodroide.nextcloudapps.model.deck.Stack>
            val updateStacks = values[1] as List<com.desarrollodroide.nextcloudapps.model.deck.Stack>
            val deleteStacks = values[2] as List<com.desarrollodroide.nextcloudapps.model.deck.Stack>
            val createCards = values[3] as List<com.desarrollodroide.nextcloudapps.model.deck.Card>
            val updateCards = values[4] as List<com.desarrollodroide.nextcloudapps.model.deck.Card>
            val deleteCards = values[5] as List<com.desarrollodroide.nextcloudapps.model.deck.Card>
            val cloneCards = values[6] as List<com.desarrollodroide.nextcloudapps.model.deck.Card>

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
