package com.desarrollodroide.nextcloudapps.network.model.response.bookmarks

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RenameTagRequestDTO(
    val name: String,
    @SerialName("old_name")
    val oldName: String? = null
)

@Serializable
data class TagResponseDTO(
    val status: String
)
