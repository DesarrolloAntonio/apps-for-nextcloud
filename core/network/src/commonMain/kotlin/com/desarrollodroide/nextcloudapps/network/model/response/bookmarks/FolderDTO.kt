package com.desarrollodroide.nextcloudapps.network.model.response.bookmarks

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FolderDTO(
    val id: Int,
    val title: String,
    // Nullable with a default: trashed folders (`GET /folder/deleted`) come
    // back WITHOUT a `parent_folder` field because the server detached them
    // from their parent during soft-delete. Keeping this required would
    // throw MissingFieldException as soon as the user taps the Trash filter
    // — see the P0-11 runtime bug log. Downstream mappers should treat a
    // missing/null parent as root (-1).
    @SerialName("parent_folder")
    val parentFolder: Int? = null,
    val userId: String? = null,
    val userDisplayName: String? = null,
    val children: List<FolderDTO>? = null
)

@Serializable
data class FolderWithContentsDTO(
    val type: String,
    val id: String,
    val title: String? = null,
    val url: String? = null,
    val userId: String? = null,
    val children: List<FolderWithContentsDTO>? = null
)

@Serializable
data class CreateFolderRequestDTO(
    val title: String,
    @SerialName("parent_folder")
    val parentFolder: Int = -1
)

@Serializable
data class UpdateFolderRequestDTO(
    val title: String? = null,
    @SerialName("parent_folder")
    val parentFolder: Int? = null
)

@Serializable
data class FolderResponseDTO(
    val status: String,
    val item: FolderDTO? = null,
    val data: List<FolderDTO>? = null
)

@Serializable
data class FolderContentsResponseDTO(
    val status: String,
    val data: List<FolderWithContentsDTO>
)

@Serializable
data class FolderCountResponseDTO(
    val status: String,
    val item: Int
)

@Serializable
data class FolderChildOrderDTO(
    val type: String,
    val id: String,
    val children: List<FolderChildOrderDTO>? = null
)

@Serializable
data class FolderChildOrderRequestDTO(
    val data: List<FolderChildOrderDTO>
)

@Serializable
data class FolderChildOrderResponseDTO(
    val status: String,
    val data: List<FolderChildOrderDTO>? = null
)

@Serializable
data class PublicTokenResponseDTO(
    val status: String,
    val item: String
)

@Serializable
data class FolderHashResponseDTO(
    val status: String,
    val data: String
)

@Serializable
data class SharedFolderIdDTO(
    val id: Int
)

@Serializable
data class SharedFoldersResponseDTO(
    val status: String,
    val data: List<SharedFolderIdDTO> = emptyList()
)
