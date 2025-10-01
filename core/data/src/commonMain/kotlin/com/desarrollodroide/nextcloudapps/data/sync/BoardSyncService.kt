package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Unified service that handles both syncing pending operations and merging with local data.
 * Combines functionality from DeckSyncManager and DeckMergeManager.
 */
class BoardSyncService(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository,
    private val cardRepository: CardRepository
) : SyncManager, MergeManager {
    
    private val logger = Logger.withTag("BoardSyncService")
    
    // ==================== SyncManager Implementation ====================
    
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
                        logger.d { "Board ${localBoard.id}: server modified after local sync, discarding local changes" }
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
    
    override suspend fun getPendingSyncCount(): Int {
        val pendingBoards = boardRepository.getPendingCreateBoards().size +
                boardRepository.getPendingUpdateBoards().size +
                boardRepository.getPendingDeleteBoards().size
        
        val pendingCards = cardRepository.getPendingCreateCards().size +
                cardRepository.getPendingUpdateCards().size +
                cardRepository.getPendingDeleteCards().size
        
        return pendingBoards + pendingCards
    }
    
    override fun observePendingSyncCount(): Flow<Int> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards()
        ) { create, update, delete ->
            create.size + update.size + delete.size
        }
    }
    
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
        
        return operations.sortedByDescending { it.timestamp }
    }
    
    // ==================== MergeManager Implementation ====================
    
    override suspend fun mergeWithLocalChanges(
        localBoards: List<BoardEntity>,
        remoteBoards: List<BoardEntity>
    ): List<BoardEntity> {
        val localById = localBoards.associateBy { it.id }
        val remoteById = remoteBoards.associateBy { it.id }
        val merged = mutableListOf<BoardEntity>()
        
        // Process all unique IDs from both local and remote
        val allIds = (localById.keys + remoteById.keys).distinct()
        
        for (id in allIds) {
            val local = localById[id]
            val remote = remoteById[id]
            
            logger.d { "Processing board $id: local=${local?.syncStatus}, localDeletedAt=${local?.deletedAt}, remoteDeletedAt=${remote?.deletedAt}" }
            
            when {
                // Board only exists locally
                local != null && remote == null -> {
                    handleLocalOnlyBoard(local)?.let { merged.add(it) }
                }
                
                // Board only exists remotely (new from server)
                local == null && remote != null -> {
                    handleRemoteOnlyBoard(remote)?.let { merged.add(it) }
                }
                
                // Board exists in both places - CHECK FOR CONFLICTS
                local != null && remote != null -> {
                    handleBoardInBothPlaces(local, remote)?.let { merged.add(it) }
                }
            }
        }
        
        logger.d { "Merged ${merged.size} boards from ${localBoards.size} local and ${remoteBoards.size} remote" }
        return merged
    }
    
    private fun handleLocalOnlyBoard(local: BoardEntity): BoardEntity? {
        // Check if it's a local board with negative ID (created offline)
        if (local.id < 0) {
            when (local.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    logger.d { "Keeping local pending create for board ${local.id} (offline creation)" }
                    return local // Keep local creation
                }
                else -> {
                    logger.d { "Board ${local.id} has negative ID but not PENDING_CREATE, removing" }
                    return null // Don't add to merged = delete locally
                }
            }
        } else {
            when (local.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    logger.d { "Keeping local pending create for board ${local.id}" }
                    return local // Keep local creation
                }
                SyncStatus.PENDING_DELETE -> {
                    logger.d { "Board ${local.id} marked for deletion, not adding to merged" }
                    return null // Already marked for deletion, don't re-add
                }
                SyncStatus.SYNCED, SyncStatus.PENDING_UPDATE -> {
                    // Board was deleted on server, remove locally
                    logger.d { "Board ${local.id} was deleted on server, removing locally" }
                    return null // Don't add to merged = delete locally
                }
            }
        }
    }
    
    private fun handleRemoteOnlyBoard(remote: BoardEntity): BoardEntity? {
        // Check if board is deleted on server
        if (remote.deletedAt > 0) {
            logger.d { "Board ${remote.id} is deleted on server (deletedAt=${remote.deletedAt}), not adding" }
            return null // Don't add deleted boards
        } else {
            logger.d { "New board ${remote.id} from server, adding as synced" }
            return remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }
    
    private fun handleBoardInBothPlaces(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        logger.d { "Board ${local.id} exists in both local and remote" }
        
        // Handle deletion conflicts first
        return when {
            // Both marked as deleted - server wins (use server's deletedAt)
            local.deletedAt > 0 && remote.deletedAt > 0 -> {
                logger.d { "Board ${local.id}: both deleted, removing from local" }
                null // Both deleted, remove from local
            }
            
            // Local deleted but not on server - conflict based on timestamps
            local.deletedAt > 0 && remote.deletedAt == 0 -> {
                handleLocalDeletedRemoteActive(local, remote)
            }
            
            // Server deleted but not locally - server wins unless we have pending changes
            local.deletedAt == 0 && remote.deletedAt > 0 -> {
                handleRemoteDeletedLocalActive(local, remote)
            }
            
            // Neither is deleted - normal sync logic
            else -> handleNormalSync(local, remote)
        }
    }
    
    private fun handleLocalDeletedRemoteActive(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        return if (local.syncStatus == SyncStatus.PENDING_DELETE) {
            if (remote.lastModified > local.deletedAt) {
                logger.d { "Board ${local.id}: server modified AFTER local delete, restoring board" }
                remote.copy(syncStatus = SyncStatus.SYNCED)
            } else {
                logger.d { "Board ${local.id}: local delete AFTER or SAME TIME as server modification, keeping deletion" }
                local
            }
        } else if (local.deletedAt > remote.lastModified) {
            logger.d { "Board ${local.id}: local deleted after server modified, keeping deletion" }
            local.copy(syncStatus = SyncStatus.PENDING_DELETE)
        } else {
            logger.d { "Board ${local.id}: server modified after local delete, restoring board" }
            remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }
    
    private fun handleRemoteDeletedLocalActive(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        return if (local.syncStatus == SyncStatus.PENDING_UPDATE && 
                    local.lastModified > remote.deletedAt) {
            logger.d { "Board ${local.id}: local changes after server deletion, conflict!" }
            // Conflict: local has changes after server deletion
            local.copy(
                title = "${local.title} (DELETED ON SERVER)",
                syncStatus = SyncStatus.PENDING_UPDATE
            )
        } else {
            logger.d { "Board ${local.id}: deleted on server, removing locally" }
            null // Server deleted, remove locally
        }
    }
    
    private fun handleNormalSync(local: BoardEntity, remote: BoardEntity): BoardEntity {
        return when (local.syncStatus) {
            SyncStatus.PENDING_CREATE -> {
                // This shouldn't happen, but if it does, the server version wins
                logger.d { "Board ${local.id}: PENDING_CREATE but exists on server, using server version" }
                remote.copy(syncStatus = SyncStatus.SYNCED)
            }
            SyncStatus.PENDING_UPDATE -> {
                logger.d { "Board ${local.id}: has pending local changes, keeping local version to preserve user edits" }
                local
            }
            SyncStatus.PENDING_DELETE -> {
                logger.d { "Board ${local.id}: marked for deletion, keeping pending delete" }
                // User wants to delete locally, proceed with deletion
                local // Keep the pending delete status
            }
            SyncStatus.SYNCED -> {
                logger.d { "Board ${local.id}: both synced, comparing timestamps" }
                // Use server version if it's newer, otherwise keep local
                if (remote.lastModified > local.lastModified || remote.deletedAt != local.deletedAt) {
                    logger.d { "Server version newer or deletedAt changed for board ${local.id}" }
                    remote.copy(syncStatus = SyncStatus.SYNCED)
                } else {
                    logger.d { "Local version same or newer for board ${local.id}" }
                    local // Keep local (same or newer)
                }
            }
        }
    }
}
