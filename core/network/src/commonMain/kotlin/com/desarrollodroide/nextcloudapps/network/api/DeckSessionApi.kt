package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.network.model.response.SessionDTO

interface DeckSessionApi {
    /**
     * Create a new session
     */
    suspend fun createSession(boardId: Long): SessionDTO
    
    /**
     * Sync session
     */
    suspend fun syncSession(
        boardId: Long,
        token: String
    ): List<Any>
    
    /**
     * Close session
     */
    suspend fun closeSession(
        boardId: Long,
        token: String
    )
}
