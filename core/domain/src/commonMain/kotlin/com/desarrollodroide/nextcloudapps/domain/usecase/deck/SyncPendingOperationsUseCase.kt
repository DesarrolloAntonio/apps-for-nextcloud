package com.desarrollodroide.nextcloudapps.domain.usecase.deck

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
    private val cardRepository: CardRepository,
    // DATA-22: hacen falta para poder descartar de verdad tableros, etiquetas y comentarios.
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
                    stackRepository.discardPendingStackUpdate(operation.entityId)
                    // Como CARD_UPDATE: sin invalidar el ETag, el siguiente refresco da 304 y el
                    // nombre descartado se queda en el móvil (autopass 2026-10-07).
                    clearStacksEtagForStack(operation.entityId)
                }
                PendingSyncOperationType.STACK_DELETE -> {
                    // QA-A5-02: igual que con los tableros, descartar el borrado tiene que
                    // devolver la lista; con «synced» a secas se quedaba escondida (`deletedAt`).
                    stackRepository.undoPendingStackDelete(operation.entityId)
                }
                // DATA-22: los tableros, etiquetas y comentarios caían en un `else` vacío.
                //
                // El usuario abría «Sync pending changes», le daba a descartar, la hoja decía que
                // sí y **la operación seguía en la cola**: reaparecía al siguiente arranque y se
                // volvía a intentar contra el servidor. Descartar algo y que no se descarte es de
                // las cosas que más desconfianza generan. Todas las primitivas ya existían en los
                // repositorios; sólo faltaba llamarlas.
                PendingSyncOperationType.BOARD_CREATE -> {
                    // Creado sin red y ya no se quiere: se tira la fila local, nunca llegó al servidor.
                    boardRepository.deletePendingBoard(operation.entityId)
                }
                PendingSyncOperationType.BOARD_UPDATE -> {
                    // Sale de la cola y el siguiente refresco trae la versión del servidor. Sin
                    // invalidar el ETag de la lista, ese refresco daba 304 y el título descartado se
                    // quedaba en el móvil para siempre — y viajaba en el siguiente PUT del tablero
                    // (archivar, por ejemplo), que manda el título entero (autopass 2026-10-07).
                    boardRepository.discardPendingBoardUpdate(operation.entityId)
                }
                PendingSyncOperationType.BOARD_DELETE -> {
                    // QA-A5-01: descartar el borrado tiene que **devolver el tablero**. Marcarlo
                    // «synced» a secas dejaba `deletedAt` puesto: el tablero seguía escondido —todas
                    // las consultas filtran `deletedAt = 0`— y el siguiente sync lo volvía a poner
                    // en PENDING_DELETE, así que acababa borrado en el servidor de todos modos.
                    boardRepository.undoPendingBoardDelete(operation.entityId)
                }
                PendingSyncOperationType.LABEL_CREATE -> {
                    boardRepository.deletePendingLabel(operation.entityId)
                }
                PendingSyncOperationType.LABEL_UPDATE,
                PendingSyncOperationType.LABEL_DELETE -> {
                    boardRepository.markLabelAsSynced(operation.entityId)
                    // Las etiquetas llegan con la lista de tableros: misma razón que BOARD_UPDATE.
                    boardRepository.clearBoardsCache()
                }
                PendingSyncOperationType.COMMENT_CREATE,
                PendingSyncOperationType.COMMENT_UPDATE,
                PendingSyncOperationType.COMMENT_DELETE -> {
                    commentRepository.deletePendingComment(operation.entityId)
                }
                // Las asignaciones también caían en el `else`: la papelera de la hoja no hacía nada.
                // Ya no hay `else`: un tipo nuevo sin descarte no compila, en vez de fallar callado.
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
            // Sólo la fila en cola: si el servidor ya lo tiene asignado, eso se queda.
            cardRepository.discardPendingAssign(operation.entityId, uid)
        } else {
            // Vuelve a SYNCED: sigue asignado, como en el servidor.
            cardRepository.markAssignedUserAsSynced(operation.entityId, uid)
        }
    }

    private suspend fun discardCardLabel(operation: PendingSyncOperation) {
        val labelId = operation.pendingLabelId ?: return
        if (operation.type == PendingSyncOperationType.LABEL_ASSIGN) {
            // Se puso sin red y nunca llegó al servidor: fuera la fila y fuera de la tarjeta.
            cardRepository.deletePendingCardLabel(operation.entityId, labelId)
        } else {
            // Vuelve a SYNCED: la etiqueta sigue puesta, como en el servidor.
            cardRepository.markCardLabelAsSynced(operation.entityId, labelId)
        }
    }

    /** Como [clearStacksEtagForCard], para una lista. */
    private suspend fun clearStacksEtagForStack(stackId: Int) {
        try {
            stackRepository.clearStacksCache(cardRepository.getBoardIdForStack(stackId))
        } catch (_: Exception) {
            // La lista puede no existir ya; el refresco completo la quitará.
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
        // Autopass 2026-10-07: sólo se contaban listas y tarjetas. Una asignación, una etiqueta o un
        // comentario hechos sin red —o el propio tablero renombrado— dejaban el tablero sin botón de
        // sincronizar mientras la lista de tableros decía «1».
        val otras = combine(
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
            val cardIds = v[0].filterIsInstance<com.desarrollodroide.nextcloudapps.model.deck.Card>()
                .filter { it.stackId in stackIds }.map { it.id }.toSet()
            val asignaciones = (v[1] + v[2]).filterIsInstance<com.desarrollodroide.nextcloudapps.model.deck.AssignedUser>()
                .count { it.cardId in cardIds }
            val etiquetasDeTarjeta = (v[3] + v[4]).filterIsInstance<com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel>()
                .count { it.cardId in cardIds }
            val comentarios = (v[5] + v[6] + v[7]).filterIsInstance<com.desarrollodroide.nextcloudapps.model.deck.Comment>()
                .count { it.objectId in cardIds }
            val tablero = (v[8] + v[9]).filterIsInstance<com.desarrollodroide.nextcloudapps.model.deck.Board>()
                .count { it.id == boardId }
            val etiquetas = (v[10] + v[11] + v[12]).filterIsInstance<com.desarrollodroide.nextcloudapps.model.deck.Label>()
                .count { it.boardId == boardId }
            asignaciones + etiquetasDeTarjeta + comentarios + tablero + etiquetas
        }
        return combine(otras, listasYTarjetas(boardId, stackIds)) { a, b -> a + b }
    }

    @Suppress("UNCHECKED_CAST")
    private fun listasYTarjetas(boardId: Int, stackIds: Set<Int>): Flow<Int> {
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
