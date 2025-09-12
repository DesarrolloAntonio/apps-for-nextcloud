package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.network.model.response.SessionDTO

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
