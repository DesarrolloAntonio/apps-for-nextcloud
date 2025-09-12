package com.desarrollodroide.nextcloudapps.data.repository

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import com.desarrollodroide.nextcloudapps.network.api.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.api.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class DeckRepositoryImpl(
    private val deckApi: DeckApi,
    private val commentsApi: DeckCommentsApi,
    private val attachmentsApi: DeckAttachmentsApi,
    private val sessionApi: DeckSessionApi,
    private val configApi: DeckConfigApi
) : DeckRepository {

    override suspend fun getBoards(account: NextcloudAccount, details: Boolean): Result<List<Board>> {
        return try {
            val boards = deckApi.getBoards(details = details)
            Result.success(boards.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        return try {
            val board = deckApi.createBoard(
                title = title,
                color = color
            )
            Result.success(board.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getBoard(account: NextcloudAccount, boardId: Long): Result<Board> {
        return try {
            val board = deckApi.getBoard(boardId = boardId)
            Result.success(board.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateBoard(account: NextcloudAccount, boardId: Long, request: UpdateBoardRequest): Result<Board> {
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

    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Long): Result<Unit> {
        return try {
            deckApi.deleteBoard(boardId = boardId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getStacks(account: NextcloudAccount, boardId: Long): Result<List<Stack>> {
        return try {
            val stacks = deckApi.getStacks(boardId = boardId)
            Result.success(stacks.map { it.toDomain() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createStack(account: NextcloudAccount, boardId: Long, title: String, order: Int): Result<Stack> {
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

    override suspend fun updateStack(account: NextcloudAccount, boardId: Long, stackId: Long, request: UpdateStackRequest): Result<Stack> {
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

    override suspend fun deleteStack(account: NextcloudAccount, boardId: Long, stackId: Long): Result<Unit> {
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

    override suspend fun getCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Card> {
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

    override suspend fun createCard(account: NextcloudAccount, boardId: Long, stackId: Long, request: CreateCardRequest): Result<Card> {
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

    override suspend fun updateCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, request: UpdateCardRequest): Result<Card> {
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

    override suspend fun deleteCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Unit> {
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

    override suspend fun reorderCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, order: Int, newStackId: Long): Result<Card> {
        return try {
            val card = deckApi.reorderCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                order = order,
                newStackId = if (newStackId != stackId) newStackId else null
            )
            Result.success(card.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<AssignedUser> {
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

    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<Unit> {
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

    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit> {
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

    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit> {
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

    override suspend fun getComments(account: NextcloudAccount, cardId: Long, limit: Int, offset: Int): Result<List<Comment>> {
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

    override suspend fun createComment(account: NextcloudAccount, cardId: Long, message: String, parentId: Long?): Result<Comment> {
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

    override suspend fun updateComment(account: NextcloudAccount, cardId: Long, commentId: Long, message: String): Result<Comment> {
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

    override suspend fun deleteComment(account: NextcloudAccount, cardId: Long, commentId: Long): Result<Unit> {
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

    override suspend fun getAttachments(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<List<Attachment>> {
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

    override suspend fun uploadAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, fileName: String, fileData: ByteArray): Result<Attachment> {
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

    override suspend fun deleteAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, attachmentId: Long): Result<Unit> {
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

    override fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return flow {
            getBoards(account, details = false).onSuccess { boards ->
                emit(boards)
            }
        }
    }

    override fun observeBoard(account: NextcloudAccount, boardId: Long): Flow<Board?> {
        return flow {
            getBoard(account, boardId).onSuccess { board ->
                emit(board)
            }.onFailure {
                emit(null)
            }
        }
    }
    
    override suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Long,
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
            Result.success(board.toDomain())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override fun clearBoardsCache() {
        deckApi.clearBoardsCache()
    }
}
