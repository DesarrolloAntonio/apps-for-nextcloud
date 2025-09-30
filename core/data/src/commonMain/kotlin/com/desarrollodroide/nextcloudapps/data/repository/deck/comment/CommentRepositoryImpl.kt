package com.desarrollodroide.nextcloudapps.data.repository.deck.comment

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

class CommentRepositoryImpl(
    private val commentsApi: DeckCommentsApi
) : CommentRepository {
    
    private val logger = Logger.withTag("CommentRepository")
    
    override suspend fun getComments(
        account: NextcloudAccount,
        cardId: Int,
        limit: Int,
        offset: Int
    ): Result<List<Comment>> {
        return try {
            val comments = commentsApi.getComments(
                cardId = cardId,
                limit = limit,
                offset = offset
            )
            Result.success(comments.map { it.toDomain() })
        } catch (e: Exception) {
            logger.e(e) { "Failed to get comments for card $cardId" }
            Result.failure(e)
        }
    }
    
    override suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int?
    ): Result<Comment> {
        return try {
            val comment = commentsApi.createComment(
                cardId = cardId,
                message = message,
                parentId = parentId
            )
            Result.success(comment.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to create comment for card $cardId" }
            Result.failure(e)
        }
    }
    
    override suspend fun updateComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int,
        message: String
    ): Result<Comment> {
        return try {
            val comment = commentsApi.updateComment(
                cardId = cardId,
                commentId = commentId,
                message = message
            )
            Result.success(comment.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to update comment $commentId" }
            Result.failure(e)
        }
    }
    
    override suspend fun deleteComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int
    ): Result<Unit> {
        return try {
            commentsApi.deleteComment(
                cardId = cardId,
                commentId = commentId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to delete comment $commentId" }
            Result.failure(e)
        }
    }
}
