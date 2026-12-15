package com.desarrollodroide.nextcloudapps.model.bookmarks

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Folder(
    val id: Int,
    val title: String,
    @SerialName("parent_folder")
    val parentFolder: Int,
    val userId: String? = null,
    val userDisplayName: String? = null,
    val children: List<Folder>? = null
)

@Serializable
data class CreateFolderRequest(
    val title: String,
    @SerialName("parent_folder")
    val parentFolder: Int = -1
)

@Serializable
data class UpdateFolderRequest(
    val title: String? = null,
    @SerialName("parent_folder")
    val parentFolder: Int? = null
)
