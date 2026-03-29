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

@Serializable
data class CreateNoteRequest(
    val title: String = "",
    val content: String = "",
    val category: String = "",
    val favorite: Boolean = false
)

@Serializable
data class UpdateNoteRequest(
    val title: String? = null,
    val content: String? = null,
    val category: String? = null,
    val favorite: Boolean? = null
)

@Serializable
data class NotesSettings(
    val notesPath: String = "Notes",
    val fileSuffix: String = ".md",
    val noteMode: String = "rich"
)
