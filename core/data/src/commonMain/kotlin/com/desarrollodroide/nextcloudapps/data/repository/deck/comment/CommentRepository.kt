package com.desarrollodroide.nextcloudapps.data.repository.deck.comment

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment

interface CommentRepository {
    suspend fun getComments(
        account: NextcloudAccount,
        cardId: Int,
        limit: Int = 100,
        offset: Int = 0
    ): Result<List<Comment>>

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
}
