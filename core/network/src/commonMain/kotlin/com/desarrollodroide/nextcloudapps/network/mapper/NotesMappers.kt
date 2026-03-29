package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSettings
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NotesSettingsDTO

fun NoteDTO.toDomain(): Note = Note(
    id = id,
    title = title,
    content = content,
    category = category,
    favorite = favorite,
    modified = modified,
    readonly = readonly,
    etag = etag
)

fun NotesSettingsDTO.toDomain(): NotesSettings = NotesSettings(
    notesPath = notesPath,
    fileSuffix = fileSuffix,
    noteMode = noteMode
)
