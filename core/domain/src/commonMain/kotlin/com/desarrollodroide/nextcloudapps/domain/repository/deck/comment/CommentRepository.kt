package com.desarrollodroide.nextcloudapps.domain.repository.deck.comment

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import kotlinx.coroutines.flow.Flow

interface CommentRepository {

    /** All the comments of a card, with the ones that have not been uploaded yet. */
    suspend fun getComments(account: NextcloudAccount, cardId: Int): Result<List<Comment>>

    suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int? = null
    ): Result<Comment>

    suspend fun updateComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int,
        message: String
    ): Result<Comment>

    suspend fun deleteComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int
    ): Result<Unit>

    // Pending sync methods
    suspend fun getPendingCreateComments(): List<Comment>

    suspend fun isHere(commentId: Int): Boolean = false
    suspend fun getPendingUpdateComments(): List<Comment>
    suspend fun getPendingDeleteComments(): List<Comment>
    fun observePendingCreateComments(): Flow<List<Comment>>
    fun observePendingUpdateComments(): Flow<List<Comment>>
    fun observePendingDeleteComments(): Flow<List<Comment>>
    suspend fun deletePendingComment(commentId: Int)

    /**
     * Discards what is waiting to be uploaded: a new comment is deleted, a deleted one comes back, and an edited one
     * has again the text of the server.
     */
    suspend fun discardPendingComment(commentId: Int)
    suspend fun markCommentAsSynced(oldId: Int, newId: Int, comment: Comment)
}
