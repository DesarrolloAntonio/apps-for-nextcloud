package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.model.deck.SessionResponse

interface DeckSessionApi {
    /**
     * Create a new session
     */
    suspend fun createSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long
    ): OcsResponse<SessionResponse>
    
    /**
     * Sync session
     */
    suspend fun syncSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        token: String
    ): OcsResponse<List<Any>>
    
    /**
     * Close session
     */
    suspend fun closeSession(
        serverUrl: String,
        username: String,
        appPassword: String,
        boardId: Long,
        token: String
    ): OcsResponse<List<Any>>
}

data class OcsResponse<T>(
    val ocs: OcsWrapper<T>
)

data class OcsWrapper<T>(
    val meta: OcsMeta,
    val data: T
)

data class OcsMeta(
    val status: String,
    val statuscode: Int,
    val message: String
)
