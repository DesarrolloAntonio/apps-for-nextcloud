package com.desarrollodroide.nextcloudapps.network.model.response.deck

import kotlinx.serialization.Serializable

@Serializable
data class LabelDTO(
    val id: Int,
    val title: String,
    val color: String, // Hexadecimal color (e.g., "31CC7C")
    val boardId: Int? = null,
    val cardId: Int? = null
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
