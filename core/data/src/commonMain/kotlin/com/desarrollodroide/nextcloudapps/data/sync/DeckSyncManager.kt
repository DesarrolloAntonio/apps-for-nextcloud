package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Implementation of SyncManager that manages synchronization of offline changes with the server
 */
class DeckSyncManager(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository,
    private val cardRepository: CardRepository
) : SyncManager {
    private val logger = Logger.withTag("DeckSyncManager")
    
    /**
     * Sync all pending operations with the server
     * @param serverBoards Optional list of current server boards. If not provided, will fetch from API.
     */
    override suspend fun syncPendingOperations(
        account: NextcloudAccount,
        serverBoards: MutableList<Board>?
    ): Result<Int> {
        var synced = 0

        return runCatching {
            // Use provided boards or fetch from server
            val currentServerBoards = serverBoards ?: deckApi.getBoards(details = false)
                .map { it.toDomain() }
                .toMutableList()

            // Sync pending boards
            synced += syncPendingBoards(currentServerBoards)

            // Sync pending cards
            synced += syncPendingCards()

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
    }

    private suspend fun syncPendingBoards(serverBoards: MutableList<Board>): Int {
        var synced = 0
        
        // Sync PENDING_CREATE boards
        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                // Check if a board with same title already exists on server
                val existingServerBoard = serverBoards.firstOrNull { 
                    it.title == board.title && it.color == board.color 
                }
                
                if (existingServerBoard != null) {
                    // Board already exists on server, just remove the local pending one
                    boardRepository.deletePendingBoard(board.id)
                    synced++
                } else {
                    val createdDTO = deckApi.createBoard(
                        title = board.title, 
                        color = board.color
                    )
                    val created = createdDTO.toDomain()
                    // Replace pending board with synced one (atomic)
                    boardRepository.replacePendingBoard(board.id, created)
                    serverBoards.add(created)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}: ${e.message}", e)
            }
        }
        
        // Sync PENDING_UPDATE boards
        boardRepository.getPendingUpdateBoards().forEach { localBoard ->
            try {
                // Get fresh server version
                val serverBoard = serverBoards.find { it.id == localBoard.id }
                
                if (serverBoard != null) {
                    // Compare server's lastModified with local's lastModified
                    if (serverBoard.lastModified > localBoard.lastModified) {
                        // Server changed after we last synced, discard local changes
                        logger.d { "Board ${localBoard.id}: server modified after local sync (server: ${serverBoard.lastModified} > local: ${localBoard.lastModified}), discarding local changes" }
                        boardRepository.replacePendingBoard(localBoard.id, serverBoard)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            serverBoards[index] = serverBoard
                        }
                        synced++
                    } else {
                        // Server hasn't changed since we last synced, safe to push local changes
                        logger.d { "Board ${localBoard.id}: server unchanged since local sync, pushing local changes" }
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
                    // Board doesn't exist on server, discard local changes
                    logger.d { "Board ${localBoard.id}: doesn't exist on server, discarding local changes" }
                    boardRepository.deletePendingBoard(localBoard.id)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${localBoard.id}", e)
            }
        }
        
        // Sync PENDING_DELETE boards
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
    
    private suspend fun syncPendingCards(): Int {
        var synced = 0
        
        // Sync PENDING_CREATE cards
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
        
        // Sync PENDING_UPDATE cards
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
        
        // Sync PENDING_DELETE cards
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
    
    
    /**
     * Get count of pending sync operations
     */
    override suspend fun getPendingSyncCount(): Int {
        val pendingBoards = boardRepository.getPendingCreateBoards().size +
                boardRepository.getPendingUpdateBoards().size +
                boardRepository.getPendingDeleteBoards().size
        
        val pendingCards = cardRepository.getPendingCreateCards().size +
                cardRepository.getPendingUpdateCards().size +
                cardRepository.getPendingDeleteCards().size
        
        return pendingBoards + pendingCards
    }
    
    /**
     * Observe count of pending sync operations
     */
    override fun observePendingSyncCount(): Flow<Int> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards()
        ) { create, update, delete ->
            create.size + update.size + delete.size
        }
    }
    
    /**
     * Observe pending sync operations with details
     */
    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards()
        ) { create, update, delete ->
            buildPendingSyncOperationsList(create, update, delete)
        }
    }
    
    private fun buildPendingSyncOperationsList(
        createBoards: List<Board>,
        updateBoards: List<Board>,
        deleteBoards: List<Board>
    ): List<PendingSyncOperation> {
        val operations = mutableListOf<PendingSyncOperation>()
        
        // Board operations
        createBoards.forEach { board ->
            operations.add(PendingSyncOperation(
                id = "board_create_${board.id}",
                type = PendingSyncOperationType.BOARD_CREATE,
                title = "Create board: ${board.title}",
                description = "Creating new board",
                entityId = board.id,
                timestamp = board.lastModified
            ))
        }
        
        updateBoards.forEach { board ->
            operations.add(PendingSyncOperation(
                id = "board_update_${board.id}",
                type = PendingSyncOperationType.BOARD_UPDATE,
                title = "Update board: ${board.title}",
                description = "Saving changes to board",
                entityId = board.id,
                timestamp = board.lastModified
            ))
        }
        
        deleteBoards.forEach { board ->
            operations.add(PendingSyncOperation(
                id = "board_delete_${board.id}",
                type = PendingSyncOperationType.BOARD_DELETE,
                title = "Delete board: ${board.title}",
                description = "Removing board from server",
                entityId = board.id,
                timestamp = board.lastModified
            ))
        }
        
        // Sort by timestamp (most recent first)
        return operations.sortedByDescending { it.timestamp }
    }
}
