package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.MergeManager
import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class BoardRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase,
    private val mergeManager: MergeManager
) : BoardRepository {
    
    private val logger = Logger.withTag("BoardRepository")
    private val boardDao = database.boardDao()
    private val labelDao = database.labelDao()
    
    /**
     * Fetch boards from server without any processing
     * Just returns the domain boards from the API
     */
    override suspend fun fetchBoardsFromServer(
        account: NextcloudAccount,
        details: Boolean
    ): Result<List<Board>> {
        return try {
            val remoteBoards = deckApi.getBoards(details = details)
            val remoteBoardDomains = remoteBoards.map { it.toDomain() }
            
            // If details were requested, store labels temporarily
            // (they'll be saved when mergeAndSaveBoards is called)
            if (details) {
                remoteBoards.forEach { board ->
                    board.labels?.let { labels ->
                        // Store in a temporary map for later use
                        boardLabelsCache[board.id] = labels.map { it.toDomain() }
                    }
                }
            }
            
            Result.success(remoteBoardDomains)
        } catch (e: Exception) {
            logger.e("Failed to fetch boards from server", e)
            Result.failure(e)
        }
    }
    
    /**
     * Merge server boards with local data and save to database
     * This method handles the merge logic and database updates
     */
    override suspend fun mergeAndSaveBoards(
        serverBoards: List<Board>,
        details: Boolean
    ): Result<Unit> {
        return try {
            // Convert to entities
            val remoteBoardEntities = serverBoards.map { it.toEntity() }
            val localBoards = boardDao.getAllBoardsSync()
            
            // Merge with local changes
            val mergedBoards = mergeManager.mergeWithLocalChanges(localBoards, remoteBoardEntities)
            
            // Update local database
            val mergedIds = mergedBoards.map { it.id }.toSet()
            val localIds = localBoards.map { it.id }.toSet()
            val toDelete = localIds - mergedIds
            
            logger.d { "Boards to delete: $toDelete (merged: $mergedIds, local: $localIds)" }
            
            toDelete.forEach { boardId ->
                logger.d { "Deleting board $boardId (not in server response)" }
                boardDao.deleteBoardById(boardId)
            }
            
            boardDao.insertBoards(mergedBoards)
            
            // Handle labels if details were requested
            if (details) {
                val mergedBoardIds = mergedBoards.map { it.id }.toSet()
                mergedBoardIds.forEach { boardId ->
                    boardLabelsCache[boardId]?.let { labels ->
                        labelDao.insertLabels(labels.map { it.toEntity(boardId) })
                    }
                }
                // Clear cache after use
                boardLabelsCache.clear()
            }
            
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e("Failed to merge and save boards", e)
            Result.failure(e)
        }
    }
    
    // Temporary cache for labels when fetching with details
    private val boardLabelsCache = mutableMapOf<Int, List<com.desarrollodroide.nextcloudapps.model.deck.Label>>()
    
    override fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return boardDao.getAllActiveBoards()
            .map { entities -> entities.map { it.toDomain() } }
    }
    
    override fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?> {
        return boardDao.observeBoardWithStacks(boardId)
            .map { it?.toDomain() }
    }
    
    /**
     * Legacy sync method for backward compatibility
     * Now just calls the separated methods
     */
    override suspend fun syncBoards(account: NextcloudAccount, details: Boolean): Result<Unit> {
        return try {
            val serverBoardsResult = fetchBoardsFromServer(account, details)
            if (serverBoardsResult.isFailure) {
                return serverBoardsResult.map { }
            }
            
            val serverBoards = serverBoardsResult.getOrThrow()
            mergeAndSaveBoards(serverBoards, details)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    /**
     * This overload with SyncManager is deprecated - UseCase now orchestrates
     * Kept for backward compatibility but delegates to the simple version
     */
    override suspend fun syncBoards(
        account: NextcloudAccount, 
        details: Boolean,
        syncManager: SyncManager?
    ): Result<Unit> {
        // Just delegate to the simple version
        // SyncManager orchestration is now handled by UseCase
        return syncBoards(account, details)
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        return try {
            val board = deckApi.createBoard(
                title = title,
                color = color
            )
            
            val currentTime = Clock.System.now().epochSeconds
            val fixedBoard = board.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }
            
            val pendingBoards = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_CREATE)
            pendingBoards.filter { 
                it.title == title && it.color == color 
            }.forEach { pendingBoard ->
                boardDao.deleteBoardById(pendingBoard.id)
            }
            
            val syncedEntity = fixedBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED)
            boardDao.insertBoard(syncedEntity)
            
            Result.success(fixedBoard)
        } catch (e: Exception) {
            try {
                val currentTime = Clock.System.now().epochSeconds
                val localBoard = Board.createLocal(title = title, color = color).copy(
                    lastModified = currentTime
                )
                
                val localBoardEntity = localBoard.toEntity().copy(
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                
                boardDao.insertBoard(localBoardEntity)
                
                Result.success(localBoard)
            } catch (dbError: Exception) {
                Result.failure(e)
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Result<Board> {
        return try {
            val board = deckApi.getBoard(boardId = boardId)
            
            val currentTime = Clock.System.now().epochSeconds
            val fixedBoard = board.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }
            
            val existingBoard = boardDao.getBoardById(boardId)
            val boardEntity = if (existingBoard?.syncStatus == SyncStatus.PENDING_UPDATE ||
                                   existingBoard?.syncStatus == SyncStatus.PENDING_DELETE) {
                existingBoard
            } else {
                fixedBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED)
            }
            
            boardDao.insertBoard(boardEntity)
            
            Result.success(boardEntity.toDomain())
        } catch (e: Exception) {
            val cachedBoard = boardDao.getBoardById(boardId)
            if (cachedBoard != null) {
                Result.success(cachedBoard.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board> {
        return try {
            val board = deckApi.updateBoard(
                boardId = boardId,
                title = request.title,
                color = request.color,
                archived = request.archived
            )
            
            val currentTime = Clock.System.now().epochSeconds
            val fixedBoard = board.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }
            
            boardDao.insertBoard(fixedBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED))
            Result.success(fixedBoard)
        } catch (e: Exception) {
            val existingBoard = boardDao.getBoardById(boardId)
            if (existingBoard != null) {
                val currentTime = Clock.System.now().epochSeconds
                val updatedBoard = existingBoard.copy(
                    title = request.title ?: existingBoard.title,
                    color = request.color ?: existingBoard.color,
                    archived = request.archived ?: existingBoard.archived,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    lastModified = currentTime
                )
                boardDao.updateBoard(updatedBoard)
                Result.success(updatedBoard.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int): Result<Unit> {
        return try {
            deckApi.deleteBoard(boardId = boardId)
            
            boardDao.deleteBoardById(boardId)
            Result.success(Unit)
        } catch (e: Exception) {
            val existingBoard = boardDao.getBoardById(boardId)
            if (existingBoard != null) {
                val currentTime = Clock.System.now().epochSeconds
                val deletedBoard = existingBoard.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    deletedAt = currentTime.toInt(),
                    lastModified = currentTime
                )
                boardDao.updateBoard(deletedBoard)
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Int,
        withCards: Boolean,
        withAssignments: Boolean,
        withLabels: Boolean,
        withDueDate: Boolean,
        moveCardsToLeftStack: Boolean,
        restoreArchivedCards: Boolean
    ): Result<Board> {
        return try {
            val board = deckApi.cloneBoard(
                boardId = boardId,
                withCards = withCards,
                withAssignments = withAssignments,
                withLabels = withLabels,
                withDueDate = withDueDate,
                moveCardsToLeftStack = moveCardsToLeftStack,
                restoreArchivedCards = restoreArchivedCards
            )
            
            boardDao.insertBoard(board.toDomain().toEntity())
            
            Result.success(board.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override fun clearBoardsCache() {
        deckApi.clearBoardsCache()
    }
    
    override suspend fun clearLocalCache() {
        boardDao.deleteAllBoards()
    }
    
    // Sync-specific methods
    override suspend fun getPendingCreateBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingUpdateBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingDeleteBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {
        // Atomic transaction: delete old + insert new
        boardDao.deleteBoardById(oldId)
        boardDao.insertBoard(newBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED))
    }
    
    override suspend fun markBoardAsSynced(boardId: Int) {
        boardDao.updateSyncStatus(boardId, SyncStatus.SYNCED)
    }
    
    override suspend fun deletePendingBoard(boardId: Int) {
        boardDao.deleteBoardById(boardId)
    }
    
    override fun observePendingCreateBoards(): Flow<List<Board>> {
        return boardDao.observeBoardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { entities -> entities.map { it.toDomain() } }
    }
    
    override fun observePendingUpdateBoards(): Flow<List<Board>> {
        return boardDao.observeBoardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { entities -> entities.map { it.toDomain() } }
    }
    
    override fun observePendingDeleteBoards(): Flow<List<Board>> {
        return boardDao.observeBoardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { entities -> entities.map { it.toDomain() } }
    }
}
