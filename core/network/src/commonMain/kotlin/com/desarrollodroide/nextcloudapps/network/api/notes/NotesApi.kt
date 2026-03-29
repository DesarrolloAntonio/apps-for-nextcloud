package com.desarrollodroide.nextcloudapps.network.api.notes

import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NotesSettingsDTO

interface NotesApi {

    suspend fun getNotes(
        category: String? = null,
        exclude: String = "",
        pruneBefore: Long? = null,
        chunkSize: Int? = null,
        chunkCursor: String? = null
    ): List<NoteDTO>

    suspend fun getNote(id: Int, exclude: String = ""): NoteDTO

    suspend fun createNote(
        title: String = "",
        content: String = "",
        category: String = "",
        favorite: Boolean = false
    ): NoteDTO

    suspend fun updateNote(
        id: Int,
        title: String? = null,
        content: String? = null,
        category: String? = null,
        favorite: Boolean? = null,
        ifMatch: String? = null
    ): NoteDTO

    suspend fun deleteNote(id: Int)

    suspend fun getSettings(): NotesSettingsDTO

    suspend fun updateSettings(settings: NotesSettingsDTO): NotesSettingsDTO
}
