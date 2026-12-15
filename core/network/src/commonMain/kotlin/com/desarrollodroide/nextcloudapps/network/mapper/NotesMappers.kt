package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO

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
