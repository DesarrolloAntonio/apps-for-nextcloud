package com.desarrollodroide.nextcloudapps.network.model.response.bookmarks

import kotlinx.serialization.Serializable

@Serializable
data class TagDTO(
    val name: String,
    val count: Int? = null
)

@Serializable
data class RenameTagRequestDTO(
    val name: String
)

@Serializable
data class TagResponseDTO(
    val status: String
)
