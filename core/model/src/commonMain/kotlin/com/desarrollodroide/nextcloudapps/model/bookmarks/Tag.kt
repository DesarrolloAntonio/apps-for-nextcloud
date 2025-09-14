package com.desarrollodroide.nextcloudapps.model.bookmarks

import kotlinx.serialization.Serializable

@Serializable
data class Tag(
    val name: String,
    val count: Int? = null
)

@Serializable
data class RenameTagRequest(
    val name: String
)

@Serializable
data class TagResponse(
    val status: String
)
