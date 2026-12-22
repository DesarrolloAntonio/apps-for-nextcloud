package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

class ManageCommentsUseCase(
    private val commentRepository: CommentRepository
) {
    suspend fun getComments(account: NextcloudAccount, cardId: Int): Result<List<Comment>> =
        commentRepository.getComments(account, cardId)

    suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int? = null
    ): Result<Comment> {
        if (message.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.COMMENT_EMPTY))
        }
        if (message.length > 1000) {
            return Result.failure(InvalidInputException(UiMessage.COMMENT_TOO_LONG.text(1000)))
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
            return Result.failure(InvalidInputException(UiMessage.COMMENT_EMPTY))
        }
        if (message.length > 1000) {
            return Result.failure(InvalidInputException(UiMessage.COMMENT_TOO_LONG.text(1000)))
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
