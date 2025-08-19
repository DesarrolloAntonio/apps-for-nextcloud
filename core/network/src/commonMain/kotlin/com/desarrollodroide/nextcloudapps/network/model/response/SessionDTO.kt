package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.Serializable

@Serializable
data class SessionResponseDTO(
    val token: String
)

@Serializable
data class CreateSessionRequestDTO(
    val boardId: Long
)

@Serializable
data class SyncSessionRequestDTO(
    val boardId: Long,
    val token: String
)

@Serializable
data class CloseSessionRequestDTO(
    val boardId: Long,
    val token: String
)
