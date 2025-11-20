package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest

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

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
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

        return pendingBoards + pendingStacks + pendingCards
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observePendingSyncCount(): Flow<Int> {
        return boardRepository.observePendingCreateBoards()
            .combine(boardRepository.observePendingUpdateBoards()) { create, update -> create + update }
            .combine(boardRepository.observePendingDeleteBoards()) { boards, delete -> boards + delete }
            .flatMapLatest { allBoards ->
                if (allBoards.isEmpty()) {
                    return@flatMapLatest combine(
                        cardRepository.observePendingCreateCards(),
                        cardRepository.observePendingUpdateCards(),
                        cardRepository.observePendingDeleteCards()
                    ) { arrays: Array<*> ->
                        @Suppress("UNCHECKED_CAST")
                        val createCards = arrays[0] as List<*>

                        @Suppress("UNCHECKED_CAST")
                        val updateCards = arrays[1] as List<*>

                        @Suppress("UNCHECKED_CAST")
                        val deleteCards = arrays[2] as List<*>
                        createCards.size + updateCards.size + deleteCards.size
                    }
                }

                val stackFlows = allBoards.map { board ->
                    combine(
                        stackRepository.observePendingCreateStacks(board.id),
                        stackRepository.observePendingUpdateStacks(board.id),
                        stackRepository.observePendingDeleteStacks(board.id)
                    ) { create, update, delete ->
                        create.size + update.size + delete.size
                    }
                }

                combine(
                    stackFlows + listOf(
                        cardRepository.observePendingCreateCards(),
                        cardRepository.observePendingUpdateCards(),
                        cardRepository.observePendingDeleteCards()
                    )
                ) { arrays: Array<*> ->
                    val stackCounts = arrays.take(allBoards.size).sumOf { it as Int }

                    @Suppress("UNCHECKED_CAST")
                    val createCards = arrays[allBoards.size] as List<*>

                    @Suppress("UNCHECKED_CAST")
                    val updateCards = arrays[allBoards.size + 1] as List<*>

                    @Suppress("UNCHECKED_CAST")
                    val deleteCards = arrays[allBoards.size + 2] as List<*>

                    allBoards.size + stackCounts + createCards.size + updateCards.size + deleteCards.size
                }
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return boardRepository.observePendingCreateBoards()
            .combine(boardRepository.observePendingUpdateBoards()) { create, update -> create + update }
            .combine(boardRepository.observePendingDeleteBoards()) { boards, delete -> boards + delete }
            .flatMapLatest { allBoards ->
                if (allBoards.isEmpty()) {
                    return@flatMapLatest combine(
                        cardRepository.observePendingCreateCards(),
                        cardRepository.observePendingUpdateCards(),
                        cardRepository.observePendingDeleteCards()
                    ) { arrays: Array<*> ->
                        @Suppress("UNCHECKED_CAST")
                        val createCards = arrays[0] as List<Card>

                        @Suppress("UNCHECKED_CAST")
                        val updateCards = arrays[1] as List<Card>

                        @Suppress("UNCHECKED_CAST")
                        val deleteCards = arrays[2] as List<Card>

                        buildPendingSyncOperationsList(
                            emptyList(), emptyList(), emptyList(),
                            emptyList(), emptyList(), emptyList(),
                            createCards, updateCards, deleteCards
                        )
                    }
                }

                val stackFlows = allBoards.flatMap { board ->
                    listOf(
                        stackRepository.observePendingCreateStacks(board.id),
                        stackRepository.observePendingUpdateStacks(board.id),
                        stackRepository.observePendingDeleteStacks(board.id)
                    )
                }

                combine(
                    stackFlows + listOf(
                        cardRepository.observePendingCreateCards(),
                        cardRepository.observePendingUpdateCards(),
                        cardRepository.observePendingDeleteCards()
                    )
                ) { arrays: Array<*> ->
                    val createStacks =
                        mutableListOf<com.desarrollodroide.nextcloudapps.model.deck.Stack>()
                    val updateStacks =
                        mutableListOf<com.desarrollodroide.nextcloudapps.model.deck.Stack>()
                    val deleteStacks =
                        mutableListOf<com.desarrollodroide.nextcloudapps.model.deck.Stack>()

                    var index = 0
                    allBoards.forEach { _ ->
                        @Suppress("UNCHECKED_CAST")
                        createStacks.addAll(arrays[index++] as List<com.desarrollodroide.nextcloudapps.model.deck.Stack>)
                        @Suppress("UNCHECKED_CAST")
                        updateStacks.addAll(arrays[index++] as List<com.desarrollodroide.nextcloudapps.model.deck.Stack>)
                        @Suppress("UNCHECKED_CAST")
                        deleteStacks.addAll(arrays[index++] as List<com.desarrollodroide.nextcloudapps.model.deck.Stack>)
                    }

                    @Suppress("UNCHECKED_CAST")
                    val createCards = arrays[index++] as List<Card>

                    @Suppress("UNCHECKED_CAST")
                    val updateCards = arrays[index++] as List<Card>

                    @Suppress("UNCHECKED_CAST")
                    val deleteCards = arrays[index] as List<Card>

                    buildPendingSyncOperationsList(
                        allBoards,
                        emptyList(),
                        emptyList(),
                        createStacks, updateStacks, deleteStacks,
                        createCards, updateCards, deleteCards
                    )
                }
            }
    }

    private fun buildPendingSyncOperationsList(
        createBoards: List<Board>,
        updateBoards: List<Board>,
        deleteBoards: List<Board>,
        createStacks: List<com.desarrollodroide.nextcloudapps.model.deck.Stack>,
        updateStacks: List<com.desarrollodroide.nextcloudapps.model.deck.Stack>,
        deleteStacks: List<com.desarrollodroide.nextcloudapps.model.deck.Stack>,
        createCards: List<Card>,
        updateCards: List<Card>,
        deleteCards: List<Card>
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

        return operations.sortedByDescending { it.timestamp }
    }
}
