package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment

class ManageCommentsUseCase(
    private val commentRepository: CommentRepository
) {
    suspend fun getComments(
        account: NextcloudAccount,
        cardId: Int,
        limit: Int = 100,
        offset: Int = 0
    ): Result<List<Comment>> {
        return commentRepository.getComments(account, cardId, limit, offset)
    }

    suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int? = null
    ): Result<Comment> {
        if (message.isBlank()) {
            return Result.failure(IllegalArgumentException("Comment message cannot be empty"))
        }
        if (message.length > 1000) {
            return Result.failure(IllegalArgumentException("Comment message cannot exceed 1000 characters"))
        }
        return commentRepository.createComment(account, cardId, message, parentId)
    }

    suspend fun updateComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int,
        message: String
    ): Result<Comment> {
        if (message.isBlank()) {
            return Result.failure(IllegalArgumentException("Comment message cannot be empty"))
        }
        if (message.length > 1000) {
            return Result.failure(IllegalArgumentException("Comment message cannot exceed 1000 characters"))
        }
        return commentRepository.updateComment(account, cardId, commentId, message)
    }

    suspend fun deleteComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int
    ): Result<Unit> {
        return commentRepository.deleteComment(account, cardId, commentId)
    }
}
