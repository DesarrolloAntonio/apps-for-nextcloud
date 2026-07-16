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
) {
    /**
     * Swift-safe alias for [description].
     *
     * On iOS this is a Kotlin `data class`, so Kotlin/Native exports its generated `toString()`
     * under the Obj-C `description` selector. That shadows the `description` PROPERTY: reading
     * `bookmark.description` from Swift returns the whole `Bookmark(...)` dump, not this field.
     * Swift must read [descriptionText] instead. (No-op on Android/Kotlin, which reads `description`.)
     */
    val descriptionText: String get() = description
}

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
