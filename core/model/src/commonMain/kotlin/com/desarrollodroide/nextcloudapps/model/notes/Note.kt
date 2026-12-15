package com.desarrollodroide.nextcloudapps.model.notes

import kotlinx.serialization.Serializable

@Serializable
data class Note(
    val id: Int,
    val title: String,
    val content: String = "",
    val category: String = "",
    val favorite: Boolean = false,
    val modified: Long = 0,
    val readonly: Boolean = false,
    val etag: String = ""
)
