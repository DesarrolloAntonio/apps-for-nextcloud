package com.desarrollodroide.nextcloudapps.model.bookmarks

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Bookmark(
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
data class CreateBookmarkRequest(
    val url: String,
    val title: String? = null,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val folders: List<Int> = emptyList()
)

@Serializable
data class UpdateBookmarkRequest(
    val url: String? = null,
    val title: String? = null,
    val description: String? = null,
    val tags: List<String>? = null,
    val folders: List<Int>? = null
)

@Serializable
data class BookmarkResponse(
    val status: String,
    val item: Bookmark? = null,
    val data: List<Bookmark>? = null
)

@Serializable
data class BookmarkClickRequest(
    val url: String
)
