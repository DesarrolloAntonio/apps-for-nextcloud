package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.Serializable

@Serializable
data class CreateSessionRequestDto(
    val boardId: Long
)

@Serializable
data class SessionResponseDto(
    val token: String
)

@Serializable
data class SyncSessionRequestDto(
    val boardId: Long,
    val token: String
)

@Serializable
data class CloseSessionRequestDto(
    val boardId: Long,
    val token: String
)
