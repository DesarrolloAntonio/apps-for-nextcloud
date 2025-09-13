package com.desarrollodroide.nextcloudapps.network.api.deck

import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO

interface DeckCommentsApi {
    /**
     * Get comments for a card
     */
    suspend fun getComments(
        cardId: Int,
        limit: Int = 20,
        offset: Int = 0
    ): List<CommentDTO>
    
    /**
     * Create a comment
     */
    suspend fun createComment(
        cardId: Int,
        message: String,
        parentId: Int? = null
    ): CommentDTO
    
    /**
     * Update a comment
     */
    suspend fun updateComment(
        cardId: Int,
        commentId: Int,
        message: String
    ): CommentDTO
    
    /**
     * Delete a comment
     */
    suspend fun deleteComment(
        cardId: Int,
        commentId: Int
    )
}