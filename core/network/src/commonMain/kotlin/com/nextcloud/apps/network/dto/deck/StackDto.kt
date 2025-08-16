package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StackDto(
    val id: Long,
    val title: String,
    val boardId: Long,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val cards: List<CardDto> = emptyList(),
    val order: Int,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class CreateStackRequestDto(
    val title: String,
    val order: Int = 999
)

@Serializable
data class UpdateStackRequestDto(
    val title: String? = null,
    val order: Int? = null
)
