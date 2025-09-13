package com.desarrollodroide.nextcloudapps.network.api.deck

import com.desarrollodroide.nextcloudapps.network.model.response.deck.SessionDTO

interface DeckSessionApi {
    /**
     * Create a new session
     */
    suspend fun createSession(boardId: Int): SessionDTO
    
    /**
     * Sync session
     */
    suspend fun syncSession(
        boardId: Int,
        token: String
    ): List<Any>
    
    /**
     * Close session
     */
    suspend fun closeSession(
        boardId: Int,
        token: String
    )
}
