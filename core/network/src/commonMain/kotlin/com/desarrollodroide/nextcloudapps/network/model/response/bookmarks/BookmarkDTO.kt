package com.desarrollodroide.nextcloudapps.network.model.response.bookmarks

import kotlinx.serialization.Serializable

/**
 * `htmlContent` and `textContent`, the text of the saved page, are left out on purpose: they are almost all of the answer
 * and nothing shows them.
 */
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
    val folders: List<Int> = emptyList()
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
