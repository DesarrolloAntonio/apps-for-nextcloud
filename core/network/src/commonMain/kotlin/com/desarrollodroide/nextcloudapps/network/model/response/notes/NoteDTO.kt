package com.desarrollodroide.nextcloudapps.network.model.response.notes

import kotlinx.serialization.Serializable

@Serializable
data class NoteDTO(
    val id: Int,
    val title: String = "",
    val content: String = "",
    val category: String = "",
    val favorite: Boolean = false,
    val modified: Long = 0,
    val readonly: Boolean = false,
    val etag: String = "",
    val error: Boolean = false,
    val errorType: String = ""
)

@Serializable
data class NotesSettingsDTO(
    val notesPath: String = "Notes",
    val fileSuffix: String = ".md",
    val noteMode: String = "rich"
)
