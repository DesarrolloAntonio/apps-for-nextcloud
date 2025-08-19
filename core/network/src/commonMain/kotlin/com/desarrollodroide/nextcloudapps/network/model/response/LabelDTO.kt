package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.Serializable

@Serializable
data class LabelDTO(
    val id: Long,
    val title: String,
    val color: String,
    val boardId: Long,
    val cardId: Long? = null
)

@Serializable
data class CreateLabelRequestDTO(
    val title: String,
    val color: String
)

@Serializable
data class UpdateLabelRequestDTO(
    val title: String? = null,
    val color: String? = null
)
