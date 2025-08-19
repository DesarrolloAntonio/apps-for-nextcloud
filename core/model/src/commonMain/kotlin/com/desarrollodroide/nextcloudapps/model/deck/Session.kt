package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class CreateSessionRequest(
    val boardId: Long
)

@Serializable
data class SessionResponse(
    val token: String
)

@Serializable
data class SyncSessionRequest(
    val boardId: Long,
    val token: String
)

@Serializable
data class CloseSessionRequest(
    val boardId: Long,
    val token: String
)
