package com.desarrollodroide.nextcloudapps.model.bookmarks

import kotlinx.serialization.Serializable

@Serializable
data class Share(
    val id: Int,
    val folderId: Int,
    val participant: String,
    val type: Int,
    val canWrite: Boolean = false,
    val canShare: Boolean = false
)

@Serializable
data class CreateShareRequest(
    val participant: String,
    val type: Int,
    val canWrite: Boolean = false,
    val canShare: Boolean = false
)

@Serializable
data class UpdateShareRequest(
    val canWrite: Boolean,
    val canShare: Boolean
)

@Serializable
data class ShareResponse(
    val status: String,
    val item: Share? = null,
    val data: List<Share>? = null
)
