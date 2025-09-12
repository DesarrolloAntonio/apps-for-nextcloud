package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class CreateSessionRequest(
    val boardId: Int
)

@Serializable
data class SessionResponse(
    val token: String
)

@Serializable
data class SyncSessionRequest(
    val boardId: Int,
    val token: String
)

@Serializable
data class CloseSessionRequest(
    val boardId: Int,
    val token: String
)
