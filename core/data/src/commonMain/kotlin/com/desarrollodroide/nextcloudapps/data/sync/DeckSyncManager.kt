package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class DeckSyncManager(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) : SyncManager {
    private val logger = Logger.withTag("DeckSyncManager")

    override suspend fun syncPendingOperations(
        account: NextcloudAccount,
        serverBoards: MutableList<Board>?
    ): Result<Int> {
        var synced = 0

        return runCatching {
            val currentServerBoards = serverBoards ?: deckApi.getBoards(details = false)
                .boards
                .map { it.toDomain() }
                .toMutableList()

            synced += syncPendingBoards(currentServerBoards)
            synced += syncPendingStacks(currentServerBoards)
            synced += syncPendingCards()
            synced += syncPendingLabels()

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
    }

    private suspend fun syncPendingLabels(): Int {
        var synced = 0

        boardRepository.getPendingCreateLabels().forEach { label ->
            try {
                // Check if we can find the board ID. If the board was also created offline, 
                // it should have been synced by now (syncPendingBoards runs first) 
                // and the label should be associated with the valid board ID.
                // However, BoardRepository.createLabel takes boardId.
                // If the label is associated with a temporary board ID, and that board sync failed,
                // we might have an issue. But syncPendingBoards handles ID replacement.
                // If board sync succeeded, the local board ID is now correct (positive).
                // If board sync failed, the local board ID is still negative.
                // Server won't accept negative board ID.
                
                if (label.boardId < 0) {
                     logger.w { "Skipping label sync for board ${label.boardId} (board not synced yet)" }
                     return@forEach
                }

                val createdDTO = deckApi.createLabel(
                    boardId = label.boardId,
                    title = label.title,
                    color = label.color
                )
                val created = createdDTO.toDomain()
                boardRepository.replacePendingLabel(label.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync label ${label.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateLabels().forEach { label ->
            try {
                if (label.boardId < 0) return@forEach
                
                deckApi.updateLabel(
                    boardId = label.boardId,
                    labelId = label.id,
                    title = label.title,
                    color = label.color
                )
                boardRepository.markLabelAsSynced(label.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update label ${label.id}", e)
            }
        }

        boardRepository.getPendingDeleteLabels().forEach { label ->
            try {
                if (label.boardId < 0) {
                    // If board is local-only and deleted, we just delete the label locally
                    boardRepository.deletePendingLabel(label.id)
                    synced++
                    return@forEach
                }

                deckApi.deleteLabel(
                    boardId = label.boardId,
                    labelId = label.id
                )
                boardRepository.deletePendingLabel(label.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to delete label ${label.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingBoards(serverBoards: MutableList<Board>): Int {
        var synced = 0

        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                val existingServerBoard = serverBoards.firstOrNull {
                    it.title == board.title && it.color == board.color
                }

                if (existingServerBoard != null) {
                    boardRepository.deletePendingBoard(board.id)
                    synced++
                } else {
                    val createdDTO = deckApi.createBoard(
                        title = board.title,
                        color = board.color
                    )
                    val created = createdDTO.toDomain()
                    boardRepository.replacePendingBoard(board.id, created)
                    serverBoards.add(created)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateBoards().forEach { localBoard ->
            try {
                val serverBoard = serverBoards.find { it.id == localBoard.id }

                if (serverBoard != null) {
                    if (serverBoard.lastModified > localBoard.lastModified) {
                        logger.d { "Board ${localBoard.id}: server modified after local sync, discarding local changes" }
                        boardRepository.replacePendingBoard(localBoard.id, serverBoard)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            serverBoards[index] = serverBoard
                        }
                        synced++
                    } else {
                        logger.d { "Board ${localBoard.id}: server unchanged, pushing local changes" }
                        deckApi.updateBoard(
                            boardId = localBoard.id,
                            title = localBoard.title,
                            color = localBoard.color,
                            archived = localBoard.archived
                        )
                        boardRepository.markBoardAsSynced(localBoard.id)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            serverBoards[index] = localBoard
                        }
                        synced++
                    }
                } else {
                    logger.d { "Board ${localBoard.id}: doesn't exist on server, discarding" }
                    boardRepository.deletePendingBoard(localBoard.id)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${localBoard.id}", e)
            }
        }

        boardRepository.getPendingDeleteBoards().forEach { board ->
            try {
                deckApi.deleteBoard(boardId = board.id)
                boardRepository.deletePendingBoard(board.id)
                serverBoards.removeAll { it.id == board.id }
                synced++
            } catch (e: Exception) {
                logger.e("Failed to delete board ${board.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingStacks(serverBoards: List<Board>): Int {
        var synced = 0

        serverBoards.forEach { board ->
            stackRepository.getPendingCreateStacks(board.id).forEach { stack ->
                try {
                    val createdDTO = deckApi.createStack(
                        boardId = board.id,
                        title = stack.title,
                        order = stack.order
                    )
                    val created = createdDTO.toDomain()
                    stackRepository.replacePendingStack(stack.id, created)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to sync stack ${stack.id}: ${e.message}", e)
                }
            }

            stackRepository.getPendingUpdateStacks(board.id).forEach { localStack ->
                try {
                    deckApi.updateStack(
                        boardId = board.id,
                        stackId = localStack.id,
                        title = localStack.title,
                        order = localStack.order
                    )
                    stackRepository.markStackAsSynced(localStack.id)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to update stack ${localStack.id}", e)
                }
            }

            stackRepository.getPendingDeleteStacks(board.id).forEach { stack ->
                try {
                    deckApi.deleteStack(
                        boardId = board.id,
                        stackId = stack.id
                    )
                    stackRepository.deletePendingStack(stack.id)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to delete stack ${stack.id}", e)
                }
            }
        }

        return synced
    }

    private suspend fun syncPendingCards(): Int {
        var synced = 0

        cardRepository.getPendingCreateCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                val createdDTO = deckApi.createCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    title = card.title,
                    type = card.type,
                    description = card.description,
                    order = card.order,
                    duedate = card.duedate
                )
                val created = createdDTO.toDomain()
                cardRepository.replacePendingCard(card.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync card ${card.id}", e)
            }
        }

        cardRepository.getPendingUpdateCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                deckApi.updateCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id,
                    title = card.title,
                    description = card.description,
                    type = card.type,
                    owner = card.owner,
                    order = card.order,
                    duedate = card.duedate,
                    archived = card.archived,
                    done = card.done
                )
                cardRepository.markCardAsSynced(card.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update card ${card.id}", e)
            }
        }

        cardRepository.getPendingDeleteCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                deckApi.deleteCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id
                )
                cardRepository.deletePendingCard(card.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to delete card ${card.id}", e)
            }
        }

        return synced
    }

    override suspend fun getPendingSyncCount(): Int {
        val pendingBoards = boardRepository.getPendingCreateBoards().size +
                boardRepository.getPendingUpdateBoards().size +
                boardRepository.getPendingDeleteBoards().size

        val allBoards = boardRepository.getPendingCreateBoards() +
                boardRepository.getPendingUpdateBoards() +
                boardRepository.getPendingDeleteBoards()

        var pendingStacks = 0
        allBoards.forEach { board ->
            pendingStacks += stackRepository.getPendingCreateStacks(board.id).size +
                    stackRepository.getPendingUpdateStacks(board.id).size +
                    stackRepository.getPendingDeleteStacks(board.id).size
        }

        val pendingCards = cardRepository.getPendingCreateCards().size +
                cardRepository.getPendingUpdateCards().size +
                cardRepository.getPendingDeleteCards().size

        val pendingLabels = boardRepository.getPendingCreateLabels().size +
                boardRepository.getPendingUpdateLabels().size +
                boardRepository.getPendingDeleteLabels().size

        return pendingBoards + pendingStacks + pendingCards + pendingLabels
    }

    override fun observePendingSyncCount(): Flow<Int> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards(),
            stackRepository.observeAllPendingCreateStacks(),
            stackRepository.observeAllPendingUpdateStacks(),
            stackRepository.observeAllPendingDeleteStacks(),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            boardRepository.observePendingCreateLabels(),
            boardRepository.observePendingUpdateLabels(),
            boardRepository.observePendingDeleteLabels()
        ) { arrays: Array<*> ->
            @Suppress("UNCHECKED_CAST")
            val createBoards = arrays[0] as List<*>
            @Suppress("UNCHECKED_CAST")
            val updateBoards = arrays[1] as List<*>
            @Suppress("UNCHECKED_CAST")
            val deleteBoards = arrays[2] as List<*>
            @Suppress("UNCHECKED_CAST")
            val createStacks = arrays[3] as List<*>
            @Suppress("UNCHECKED_CAST")
            val updateStacks = arrays[4] as List<*>
            @Suppress("UNCHECKED_CAST")
            val deleteStacks = arrays[5] as List<*>
            @Suppress("UNCHECKED_CAST")
            val createCards = arrays[6] as List<*>
            @Suppress("UNCHECKED_CAST")
            val updateCards = arrays[7] as List<*>
            @Suppress("UNCHECKED_CAST")
            val deleteCards = arrays[8] as List<*>
            @Suppress("UNCHECKED_CAST")
            val createLabels = arrays[9] as List<*>
            @Suppress("UNCHECKED_CAST")
            val updateLabels = arrays[10] as List<*>
            @Suppress("UNCHECKED_CAST")
            val deleteLabels = arrays[11] as List<*>

            createBoards.size + updateBoards.size + deleteBoards.size +
                createStacks.size + updateStacks.size + deleteStacks.size +
                createCards.size + updateCards.size + deleteCards.size +
                createLabels.size + updateLabels.size + deleteLabels.size
        }
    }

    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards(),
            stackRepository.observeAllPendingCreateStacks(),
            stackRepository.observeAllPendingUpdateStacks(),
            stackRepository.observeAllPendingDeleteStacks(),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            boardRepository.observePendingCreateLabels(),
            boardRepository.observePendingUpdateLabels(),
            boardRepository.observePendingDeleteLabels()
        ) { arrays: Array<*> ->
            @Suppress("UNCHECKED_CAST")
            val createBoards = arrays[0] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val updateBoards = arrays[1] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val deleteBoards = arrays[2] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val createStacks = arrays[3] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val updateStacks = arrays[4] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val deleteStacks = arrays[5] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val createCards = arrays[6] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val updateCards = arrays[7] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val deleteCards = arrays[8] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val createLabels = arrays[9] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val updateLabels = arrays[10] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val deleteLabels = arrays[11] as List<Label>

            buildPendingSyncOperationsList(
                createBoards, updateBoards, deleteBoards,
                createStacks, updateStacks, deleteStacks,
                createCards, updateCards, deleteCards,
                createLabels, updateLabels, deleteLabels
            )
        }
    }

    private fun buildPendingSyncOperationsList(
        createBoards: List<Board>,
        updateBoards: List<Board>,
        deleteBoards: List<Board>,
        createStacks: List<Stack>,
        updateStacks: List<Stack>,
        deleteStacks: List<Stack>,
        createCards: List<Card>,
        updateCards: List<Card>,
        deleteCards: List<Card>,
        createLabels: List<Label>,
        updateLabels: List<Label>,
        deleteLabels: List<Label>
    ): List<PendingSyncOperation> {
        val operations = mutableListOf<PendingSyncOperation>()

        createBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_create_${board.id}",
                    type = PendingSyncOperationType.BOARD_CREATE,
                    title = "Create board: ${board.title}",
                    description = "Creating new board",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        updateBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_update_${board.id}",
                    type = PendingSyncOperationType.BOARD_UPDATE,
                    title = "Update board: ${board.title}",
                    description = "Saving changes to board",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        deleteBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_delete_${board.id}",
                    type = PendingSyncOperationType.BOARD_DELETE,
                    title = "Delete board: ${board.title}",
                    description = "Removing board from server",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        createStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_create_${stack.id}",
                    type = PendingSyncOperationType.STACK_CREATE,
                    title = "Stack: ${stack.title}",
                    description = "Creating new stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        updateStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_update_${stack.id}",
                    type = PendingSyncOperationType.STACK_UPDATE,
                    title = "Stack: ${stack.title}",
                    description = "Updating stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        deleteStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_delete_${stack.id}",
                    type = PendingSyncOperationType.STACK_DELETE,
                    title = "Stack: ${stack.title}",
                    description = "Deleting stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        createCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_create_${card.id}",
                    type = PendingSyncOperationType.CARD_CREATE,
                    title = "Create card: ${card.title}",
                    description = "Creating new card",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        updateCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_update_${card.id}",
                    type = PendingSyncOperationType.CARD_UPDATE,
                    title = "Update card: ${card.title}",
                    description = "Saving changes to card",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        deleteCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_delete_${card.id}",
                    type = PendingSyncOperationType.CARD_DELETE,
                    title = "Delete card: ${card.title}",
                    description = "Removing card from server",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        createLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_create_${label.id}",
                    type = PendingSyncOperationType.LABEL_CREATE,
                    title = "Create label: ${label.title}",
                    description = "Creating new label",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        updateLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_update_${label.id}",
                    type = PendingSyncOperationType.LABEL_UPDATE,
                    title = "Update label: ${label.title}",
                    description = "Saving changes to label",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        deleteLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_delete_${label.id}",
                    type = PendingSyncOperationType.LABEL_DELETE,
                    title = "Delete label: ${label.title}",
                    description = "Removing label from server",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        return operations.sortedByDescending { it.timestamp }
    }
}
