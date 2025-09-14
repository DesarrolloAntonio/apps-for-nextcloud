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
data class FolderWithContents(
    val type: String,
    val id: String,
    val title: String? = null,
    val url: String? = null,
    val userId: String? = null,
    val children: List<FolderWithContents>? = null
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

@Serializable
data class FolderResponse(
    val status: String,
    val item: Folder? = null,
    val data: List<Folder>? = null
)

@Serializable
data class FolderContentsResponse(
    val status: String,
    val data: List<FolderWithContents>
)

@Serializable
data class FolderCountResponse(
    val status: String,
    val item: Int
)

@Serializable
data class FolderChildOrder(
    val type: String,
    val id: String,
    val children: List<FolderChildOrder>? = null
)

@Serializable
data class FolderChildOrderRequest(
    val data: List<FolderChildOrder>
)

@Serializable
data class FolderChildOrderResponse(
    val status: String,
    val data: List<FolderChildOrder>? = null
)

@Serializable
data class PublicTokenResponse(
    val status: String,
    val item: String
)

@Serializable
data class FolderHashResponse(
    val status: String,
    val data: String
)
