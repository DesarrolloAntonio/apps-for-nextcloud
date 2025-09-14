package com.desarrollodroide.nextcloudapps.network.model.response.bookmarks

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BookmarkDTO(
    val id: Int,
    val url: String,
    val target: String? = null,
    val title: String,
    val description: String = "",
    val added: Long,
    val lastmodified: Long? = null,
    val clickcount: Int = 0,
    val available: Boolean = true,
    val archivedFile: Int? = null,
    val userId: String? = null,
    val tags: List<String> = emptyList(),
    val folders: List<Int> = emptyList(),
    val htmlContent: String? = null,
    val textContent: String? = null
)

@Serializable
data class CreateBookmarkRequestDTO(
    val url: String,
    val title: String? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val folders: List<Int> = emptyList()
)

@Serializable
data class UpdateBookmarkRequestDTO(
    val url: String? = null,
    val title: String? = null,
    val description: String? = null,
    val tags: List<String>? = null,
    val folders: List<Int>? = null
)

@Serializable
data class BookmarkResponseDTO(
    val status: String,
    val item: BookmarkDTO? = null,
    val data: List<BookmarkDTO>? = null
)

@Serializable
data class BookmarkClickRequestDTO(
    val url: String
)

@Serializable
data class SimpleResponseDTO(
    val status: String
)
