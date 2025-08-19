package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.network.model.response.CommentDTO

interface DeckCommentsApi {
    /**
     * Get comments for a card
     */
    suspend fun getComments(
        cardId: Long,
        limit: Int = 20,
        offset: Int = 0
    ): List<CommentDTO>
    
    /**
     * Create a comment
     */
    suspend fun createComment(
        cardId: Long,
        message: String,
        parentId: Long? = null
    ): CommentDTO
    
    /**
     * Update a comment
     */
    suspend fun updateComment(
        cardId: Long,
        commentId: Long,
        message: String
    ): CommentDTO
    
    /**
     * Delete a comment
     */
    suspend fun deleteComment(
        cardId: Long,
        commentId: Long
    )
}