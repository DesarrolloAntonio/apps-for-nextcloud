package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class Label(
    val id: Int,
    val title: String,
    val color: String, // Hexadecimal color (e.g., "31CC7C")
    val boardId: Int,
    val cardId: Int? = null,
    val lastModified: Long = 0,
    val etag: String? = null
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
