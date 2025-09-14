package com.desarrollodroide.nextcloudapps.network.model.response.bookmarks

import kotlinx.serialization.Serializable

@Serializable
data class ShareDTO(
    val id: Int,
    val folderId: Int,
    val participant: String,
    val type: Int,
    val canWrite: Boolean = false,
    val canShare: Boolean = false
)

@Serializable
data class CreateShareRequestDTO(
    val participant: String,
    val type: Int,
    val canWrite: Boolean = false,
    val canShare: Boolean = false
)

@Serializable
data class UpdateShareRequestDTO(
    val canWrite: Boolean,
    val canShare: Boolean
)

@Serializable
data class ShareResponseDTO(
    val status: String,
    val item: ShareDTO? = null,
    val data: List<ShareDTO>? = null
)
