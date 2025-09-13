package com.desarrollodroide.nextcloudapps.network.model.response.deck

import kotlinx.serialization.Serializable

@Serializable
data class SessionDTO(
    val token: String
)

@Serializable
data class CreateSessionRequestDTO(
    val boardId: Int
)

@Serializable
data class SyncSessionRequestDTO(
    val boardId: Int,
    val token: String
)

@Serializable
data class CloseSessionRequestDTO(
    val boardId: Int,
    val token: String
)
