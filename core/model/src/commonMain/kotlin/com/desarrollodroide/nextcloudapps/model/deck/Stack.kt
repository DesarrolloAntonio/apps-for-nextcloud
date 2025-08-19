package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Stack(
    val id: Long,
    val title: String,
    val boardId: Long,
    val deletedAt: Long = 0,
    val lastModified: Long,
    val cards: List<Card> = emptyList(),
    val order: Int,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class CreateStackRequest(
    val title: String,
    val order: Int = 999
)

@Serializable
data class UpdateStackRequest(
    val title: String? = null,
    val order: Int? = null
)
