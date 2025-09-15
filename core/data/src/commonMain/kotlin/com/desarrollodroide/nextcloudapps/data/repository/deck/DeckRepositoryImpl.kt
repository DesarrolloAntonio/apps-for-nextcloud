package com.desarrollodroide.nextcloudapps.data.repository.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.SyncStatus
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

class DeckRepositoryImpl(
    private val deckApi: DeckApi,
    private val commentsApi: DeckCommentsApi,
    private val attachmentsApi: DeckAttachmentsApi,
    private val sessionApi: DeckSessionApi,
    private val configApi: DeckConfigApi,
    private val database: DeckDatabase
) : DeckRepository {
    
    private val logger = Logger.withTag("DeckRepository")
    private val boardDao = database.boardDao()
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()

    // Database as Single Source of Truth - Always read from DB
    override fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return boardDao.getAllActiveBoards()
            .map { entities -> entities.map { it.toDomain() } }
            .onStart {
                // Try to refresh from network in background
                refreshBoardsFromNetwork(account)
            }
    }
    
    override fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?> {
        return boardDao.observeBoardWithStacks(boardId)
            .map { it?.toDomain() }
            .onStart {
                // Try to refresh from network in background
                refreshBoardFromNetwork(account, boardId)
            }
    }

    override suspend fun getBoards(account: NextcloudAccount, details: Boolean): Result<List<Board>> {
        return try {
            // Try to get fresh data from API
            val boards = deckApi.getBoards(details = details)
            
            // Save to database (SSOT)
            boardDao.insertBoards(boards.map { it.toDomain().toEntity() })
            
            // Save labels if we got detailed data
            if (details) {
                boards.forEach { board ->
                    board.labels?.let { labels ->
                        labelDao.insertLabels(
                            labels.map { it.toDomain().toEntity(board.id) }
                        )
                    }
                }
            }
            
            Result.success(boards.map { it.toDomain() })
        } catch (e: Exception) {
            logger.e("Error fetching boards from API, using cached data", e)
            
            // If network fails, return cached data from DB
            try {
                val cachedBoards = boardDao.getBoardsBySyncStatus(SyncStatus.SYNCED)
                
                if (cachedBoards.isNotEmpty()) {
                    Result.success(cachedBoards.map { it.toDomain() })
                } else {
                    Result.failure(Exception("No cached data available"))
                }
            } catch (dbError: Exception) {
                Result.failure(e)
            }
        }
    }

    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        return try {
            // Create on server
            val board = deckApi.createBoard(
                title = title,
                color = color
            )
            
            // Save to database
            boardDao.insertBoard(board.toDomain().toEntity())
            
            Result.success(board.toDomain())
        } catch (e: Exception) {
            // If network fails, create locally with pending sync status
            try {
                @OptIn(ExperimentalTime::class)
                val currentTime = Clock.System.now().toEpochMilliseconds()
                val tempId = -currentTime.toInt()
                val localBoard = Board(
                    id = tempId,
                    title = title,
                    color = color,
                    archived = false,
                    owner = Owner(primaryKey = "local", uid = "local", displayname = "Local"),
                    permissions = Permissions(read = true, edit = true, manage = true, share = false),
                    lastModified = currentTime.toInt(),
                    etag = null,
                    shared = 0,
                    deletedAt = 0,
                    labels = emptyList(),
                    acl = emptyList(),
                    users = emptyList(),
                    settings = BoardSettings()
                )
                
                boardDao.insertBoard(localBoard.toEntity().copy(syncStatus = SyncStatus.PENDING_CREATE))
                Result.success(localBoard)
            } catch (dbError: Exception) {
                Result.failure(e)
            }
        }
    }

    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Result<Board> {
        return try {
            // Try to get from API
            val board = deckApi.getBoard(boardId = boardId)
            
            // Save to database
            boardDao.insertBoard(board.toDomain().toEntity())
            
            Result.success(board.toDomain())
        } catch (e: Exception) {
            // If network fails, get from database
            val cachedBoard = boardDao.getBoardById(boardId)
            if (cachedBoard != null) {
                Result.success(cachedBoard.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board> {
        return try {
            val board = deckApi.updateBoard(
                boardId = boardId,
                title = request.title,
                color = request.color,
                archived = request.archived
            )
            Result.success(board.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int): Result<Unit> {
        return try {
            deckApi.deleteBoard(boardId = boardId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getStacks(account: NextcloudAccount, boardId: Int): Result<List<Stack>> {
        return try {
            // Get from API
            val stacks = deckApi.getStacks(boardId = boardId)
            
            // Save to database with cards
            stacks.forEach { stack ->
                stackDao.insertStack(stack.toDomain().toEntity(boardId))
                
                // Save cards if present
                stack.cards?.forEach { card ->
                    cardDao.insertCard(card.toDomain().toEntity())
                    
                    // Save labels and assigned users
                    card.labels?.forEach { label ->
                        labelDao.insertLabel(label.toDomain().toEntity(boardId))
                    }
                }
            }
            
            Result.success(stacks.map { it.toDomain() })
        } catch (e: Exception) {
            // If network fails, get from database
            try {
                // Need to get stacks synchronously - we should add a suspend method to StackDao
                // For now, let's get stacks without cards
                val cachedStacks = stackDao.getStacksBySyncStatus(SyncStatus.SYNCED)
                    .filter { it.boardId == boardId }
                
                if (cachedStacks.isNotEmpty()) {
                    Result.success(cachedStacks.map { it.toDomain() })
                } else {
                    Result.failure(Exception("No cached stacks available"))
                }
            } catch (dbError: Exception) {
                Result.failure(e)
            }
        }
    }

    override suspend fun createStack(account: NextcloudAccount, boardId: Int, title: String, order: Int): Result<Stack> {
        return try {
            val stack = deckApi.createStack(
                boardId = boardId,
                title = title,
                order = order
            )
            Result.success(stack.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateStack(account: NextcloudAccount, boardId: Int, stackId: Int, request: UpdateStackRequest): Result<Stack> {
        return try {
            val stack = deckApi.updateStack(
                boardId = boardId,
                stackId = stackId,
                title = request.title,
                order = request.order
            )
            Result.success(stack.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteStack(account: NextcloudAccount, boardId: Int, stackId: Int): Result<Unit> {
        return try {
            deckApi.deleteStack(
                boardId = boardId,
                stackId = stackId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int): Result<Card> {
        return try {
            val card = deckApi.getCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId
            )
            Result.success(card.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createCard(account: NextcloudAccount, boardId: Int, stackId: Int, request: CreateCardRequest): Result<Card> {
        return try {
            val card = deckApi.createCard(
                boardId = boardId,
                stackId = stackId,
                title = request.title,
                type = request.type ?: "plain",
                description = request.description,
                order = request.order,
                duedate = request.duedate
            )
            Result.success(card.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, request: UpdateCardRequest): Result<Card> {
        return try {
            val card = deckApi.updateCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                title = request.title,
                description = request.description,
                type = request.type,
                order = request.order,
                duedate = request.duedate,
                archived = request.archived
            )
            Result.success(card.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int): Result<Unit> {
        return try {
            deckApi.deleteCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun reorderCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int): Result<Card> {
        return try {
            // Reorder on server
            val card = deckApi.reorderCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                order = order,
                newStackId = if (newStackId != stackId) newStackId else null
            )
            
            // Update in database
            cardDao.updateCard(card.toDomain().toEntity())
            
            Result.success(card.toDomain())
        } catch (e: Exception) {
            // If network fails, update locally
            val existingCard = cardDao.getCardById(cardId)
            if (existingCard != null) {
                @OptIn(ExperimentalTime::class)
                val currentTime = Clock.System.now().toEpochMilliseconds()
                val updatedCard = existingCard.copy(
                    stackId = newStackId,
                    order = order,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    locallyModified = currentTime
                )
                cardDao.updateCard(updatedCard)
                Result.success(updatedCard.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }
    
    // Helper methods for background sync
    private suspend fun refreshBoardsFromNetwork(account: NextcloudAccount) {
        try {
            val boards = deckApi.getBoards(details = false)
            boardDao.insertBoards(boards.map { it.toDomain().toEntity() })
        } catch (e: Exception) {
            logger.d { "Background refresh failed: ${e.message}" }
        }
    }
    
    private suspend fun refreshBoardFromNetwork(account: NextcloudAccount, boardId: Int) {
        try {
            val board = deckApi.getBoard(boardId = boardId)
            boardDao.insertBoard(board.toDomain().toEntity())
        } catch (e: Exception) {
            logger.d { "Background refresh for board $boardId failed: ${e.message}" }
        }
    }
    
    // New method to clear local cache
    suspend fun clearLocalCache() {
        // Clear all tables manually
        // Since we don't have deleteAll methods for all DAOs,
        // we can only clear boards which will cascade delete related data
        boardDao.deleteAllBoards()
        // Note: If foreign key constraints are set properly with CASCADE,
        // deleting boards should also delete related stacks, cards, and labels
    }
    
    // New method to get sync status
    suspend fun getPendingSyncCount(): Int {
        val pendingBoards = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_CREATE).size +
                boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_UPDATE).size +
                boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_DELETE).size
        
        val pendingCards = cardDao.getCardsBySyncStatus(SyncStatus.PENDING_CREATE).size +
                cardDao.getCardsBySyncStatus(SyncStatus.PENDING_UPDATE).size +
                cardDao.getCardsBySyncStatus(SyncStatus.PENDING_DELETE).size
        
        return pendingBoards + pendingCards
    }

    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String): Result<AssignedUser> {
        return try {
            val user = deckApi.assignUser(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                userId = userId
            )
            Result.success(user.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String): Result<Unit> {
        return try {
            deckApi.unassignUser(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                userId = userId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int): Result<Unit> {
        return try {
            deckApi.assignLabel(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                labelId = labelId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int): Result<Unit> {
        return try {
            deckApi.removeLabel(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                labelId = labelId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getComments(account: NextcloudAccount, cardId: Int, limit: Int, offset: Int): Result<List<Comment>> {
        return try {
            val comments = commentsApi.getComments(
                cardId = cardId,
                limit = limit,
                offset = offset
            )
            Result.success(comments.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createComment(account: NextcloudAccount, cardId: Int, message: String, parentId: Int?): Result<Comment> {
        return try {
            val comment = commentsApi.createComment(
                cardId = cardId,
                message = message,
                parentId = parentId
            )
            Result.success(comment.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateComment(account: NextcloudAccount, cardId: Int, commentId: Int, message: String): Result<Comment> {
        return try {
            val comment = commentsApi.updateComment(
                cardId = cardId,
                commentId = commentId,
                message = message
            )
            Result.success(comment.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteComment(account: NextcloudAccount, cardId: Int, commentId: Int): Result<Unit> {
        return try {
            commentsApi.deleteComment(
                cardId = cardId,
                commentId = commentId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getAttachments(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int): Result<List<Attachment>> {
        return try {
            val attachments = attachmentsApi.getAttachments(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId
            )
            Result.success(attachments.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun uploadAttachment(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, fileName: String, fileData: ByteArray): Result<Attachment> {
        return try {
            val attachment = attachmentsApi.uploadAttachment(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                fileName = fileName,
                fileData = fileData
            )
            Result.success(attachment.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteAttachment(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, attachmentId: Int): Result<Unit> {
        return try {
            attachmentsApi.deleteAttachment(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                attachmentId = attachmentId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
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
            
            // Save cloned board to database
            boardDao.insertBoard(board.toDomain().toEntity())
            
            Result.success(board.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override fun clearBoardsCache() {
        deckApi.clearBoardsCache()
        // Database cache will be cleared separately if needed
    }
}
