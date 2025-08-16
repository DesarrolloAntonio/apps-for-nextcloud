package com.nextcloud.apps.data.repository

import com.nextcloud.apps.model.NextcloudAccount
import com.nextcloud.apps.model.deck.*
import com.nextcloud.apps.network.api.NextcloudDeckApi
import com.nextcloud.apps.network.api.NextcloudDeckCommentsApi
import com.nextcloud.apps.network.api.NextcloudDeckAttachmentsApi
import com.nextcloud.apps.network.api.NextcloudDeckSessionApi
import com.nextcloud.apps.network.api.NextcloudDeckConfigApi
import com.nextcloud.apps.network.model.CreateBoardRequest
import com.nextcloud.apps.network.model.CreateCommentRequest
import com.nextcloud.apps.network.model.CreateStackRequest
import com.nextcloud.apps.network.model.ReorderCardRequest
import com.nextcloud.apps.network.model.UpdateCommentRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class DeckRepositoryImpl(
    private val deckApi: NextcloudDeckApi,
    private val commentsApi: NextcloudDeckCommentsApi,
    private val attachmentsApi: NextcloudDeckAttachmentsApi,
    private val sessionApi: NextcloudDeckSessionApi,
    private val configApi: NextcloudDeckConfigApi
) : DeckRepository {
    
    override suspend fun getBoards(account: NextcloudAccount, details: Boolean): Result<List<Board>> {
        return try {
            val boards = deckApi.getBoards(account, details)
            Result.success(boards.map { it.toDomainModel() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        return try {
            val request = CreateBoardRequest(
                title = title,
                color = color
            )
            val board = deckApi.createBoard(account, request)
            Result.success(board.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun getBoard(account: NextcloudAccount, boardId: Long): Result<Board> {
        return try {
            val board = deckApi.getBoard(account, boardId)
            Result.success(board.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Long, request: UpdateBoardRequest): Result<Board> {
        return try {
            val networkRequest = com.nextcloud.apps.network.model.UpdateBoardRequest(
                title = request.title,
                color = request.color,
                archived = request.archived
            )
            val board = deckApi.updateBoard(account, boardId, networkRequest)
            Result.success(board.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Long): Result<Unit> {
        return try {
            deckApi.deleteBoard(account, boardId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun getStacks(account: NextcloudAccount, boardId: Long): Result<List<Stack>> {
        return try {
            val stacks = deckApi.getStacks(account, boardId)
            Result.success(stacks.map { it.toDomainModel() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun createStack(account: NextcloudAccount, boardId: Long, title: String, order: Int): Result<Stack> {
        return try {
            val request = CreateStackRequest(
                title = title,
                order = order
            )
            val stack = deckApi.createStack(account, boardId, request)
            Result.success(stack.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateStack(account: NextcloudAccount, boardId: Long, stackId: Long, request: UpdateStackRequest): Result<Stack> {
        return try {
            val networkRequest = com.nextcloud.apps.network.model.UpdateStackRequest(
                title = request.title,
                order = request.order
            )
            val stack = deckApi.updateStack(account, boardId, stackId, networkRequest)
            Result.success(stack.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteStack(account: NextcloudAccount, boardId: Long, stackId: Long): Result<Unit> {
        return try {
            deckApi.deleteStack(account, boardId, stackId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun getCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Card> {
        return try {
            val card = deckApi.getCard(account, boardId, stackId, cardId)
            Result.success(card.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun createCard(account: NextcloudAccount, boardId: Long, stackId: Long, request: CreateCardRequest): Result<Card> {
        return try {
            val networkRequest = com.nextcloud.apps.network.model.CreateCardRequest(
                title = request.title,
                description = request.description,
                order = request.order,
                duedate = request.duedate,
                assignedUsers = request.assignedUsers,
                labels = request.labels
            )
            val card = deckApi.createCard(account, boardId, stackId, networkRequest)
            Result.success(card.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, request: UpdateCardRequest): Result<Card> {
        return try {
            val networkRequest = com.nextcloud.apps.network.model.UpdateCardRequest(
                title = request.title,
                description = request.description,
                order = request.order,
                duedate = request.duedate,
                archived = request.archived
            )
            val card = deckApi.updateCard(account, boardId, stackId, cardId, networkRequest)
            Result.success(card.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Unit> {
        return try {
            deckApi.deleteCard(account, boardId, stackId, cardId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun reorderCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, order: Int, newStackId: Long): Result<Card> {
        return try {
            val request = ReorderCardRequest(
                order = order,
                stackId = newStackId
            )
            val card = deckApi.reorderCard(account, boardId, stackId, cardId, request)
            Result.success(card.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<AssignedUser> {
        return try {
            val user = deckApi.assignUserToCard(account, boardId, stackId, cardId, userId)
            Result.success(user.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<Unit> {
        return try {
            deckApi.unassignUserFromCard(account, boardId, stackId, cardId, userId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit> {
        return try {
            deckApi.assignLabelToCard(account, boardId, stackId, cardId, labelId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit> {
        return try {
            deckApi.removeLabelFromCard(account, boardId, stackId, cardId, labelId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun getComments(account: NextcloudAccount, cardId: Long, limit: Int, offset: Int): Result<List<Comment>> {
        return try {
            val comments = commentsApi.getComments(
                account = account,
                objectType = "deckCard",
                objectId = cardId.toString(),
                limit = limit,
                offset = offset
            )
            Result.success(comments.map { it.toDomainModel() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun createComment(account: NextcloudAccount, cardId: Long, message: String, parentId: Long?): Result<Comment> {
        return try {
            val request = CreateCommentRequest(
                message = message,
                parentId = parentId
            )
            val comment = commentsApi.createComment(account, cardId, request)
            Result.success(comment.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun updateComment(account: NextcloudAccount, cardId: Long, commentId: Long, message: String): Result<Comment> {
        return try {
            val request = UpdateCommentRequest(
                message = message
            )
            val comment = commentsApi.updateComment(account, cardId, commentId, request)
            Result.success(comment.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteComment(account: NextcloudAccount, cardId: Long, commentId: Long): Result<Unit> {
        return try {
            commentsApi.deleteComment(account, cardId, commentId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun getAttachments(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<List<Attachment>> {
        return try {
            val attachments = attachmentsApi.getAttachments(account, boardId, stackId, cardId)
            Result.success(attachments.map { it.toDomainModel() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun uploadAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, fileName: String, fileData: ByteArray): Result<Attachment> {
        return try {
            val attachment = attachmentsApi.uploadAttachment(account, boardId, stackId, cardId, fileName, fileData)
            Result.success(attachment.toDomainModel())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun deleteAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, attachmentId: Long): Result<Unit> {
        return try {
            attachmentsApi.deleteAttachment(account, boardId, stackId, cardId, attachmentId)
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
}

// Extension functions for mapping
private fun com.nextcloud.apps.network.model.Board.toDomainModel(): Board {
    // Implement mapping logic here
    TODO("Implement mapping from network model to domain model")
}

private fun com.nextcloud.apps.network.model.Stack.toDomainModel(): Stack {
    TODO("Implement mapping from network model to domain model")
}

private fun com.nextcloud.apps.network.model.Card.toDomainModel(): Card {
    TODO("Implement mapping from network model to domain model")
}

private fun com.nextcloud.apps.network.model.AssignedUser.toDomainModel(): AssignedUser {
    TODO("Implement mapping from network model to domain model")
}

private fun com.nextcloud.apps.network.model.Comment.toDomainModel(): Comment {
    TODO("Implement mapping from network model to domain model")
}

private fun com.nextcloud.apps.network.model.Attachment.toDomainModel(): Attachment {
    TODO("Implement mapping from network model to domain model")
}
