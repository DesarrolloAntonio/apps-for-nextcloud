package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class Label(
    val id: Long,
    val title: String,
    val color: String,
    val boardId: Long,
    val cardId: Long? = null
)

@Serializable
data class CreateLabelRequest(
    val title: String,
    val color: String
)

@Serializable
data class UpdateLabelRequest(
    val title: String? = null,
    val color: String? = null
)
