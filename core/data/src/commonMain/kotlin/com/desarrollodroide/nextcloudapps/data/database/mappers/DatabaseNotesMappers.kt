package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

fun NoteEntity.toDomain(): Note = Note(
    id = id,
    title = title,
    content = content,
    category = category,
    favorite = favorite,
    modified = modified,
    readonly = readonly,
    etag = etag
)

@OptIn(ExperimentalTime::class)
fun Note.toEntity(accountId: String): NoteEntity = NoteEntity(
    id = id,
    title = title,
    content = content,
    category = category,
    favorite = favorite,
    modified = modified,
    readonly = readonly,
    etag = etag,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)
