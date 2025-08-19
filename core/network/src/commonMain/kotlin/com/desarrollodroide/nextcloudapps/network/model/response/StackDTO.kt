package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StackDTO(
    val id: Long,
    val title: String,
    val boardId: Long,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val cards: List<CardDTO> = emptyList(),
    val order: Int,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class CreateStackRequestDTO(
    val title: String,
    val order: Int = 999
)

@Serializable
data class UpdateStackRequestDTO(
    val title: String? = null,
    val order: Int? = null
)
