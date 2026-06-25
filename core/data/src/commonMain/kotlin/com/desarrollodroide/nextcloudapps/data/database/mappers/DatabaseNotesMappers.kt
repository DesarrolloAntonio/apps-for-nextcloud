package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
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

/**
 * Map a server-sourced domain note to a SYNCED entity: the confirmed [etag] becomes the
 * [NoteEntity.baseEtag] used as the If-Match of the next deferred update. Optimistic local
 * writes build their entities directly (with a PENDING_* status), not through this mapper.
 */
@OptIn(ExperimentalTime::class)
fun Note.toEntity(
    accountId: String,
    syncStatus: NotesSyncStatus = NotesSyncStatus.SYNCED
): NoteEntity = NoteEntity(
    id = id,
    title = title,
    content = content,
    category = category,
    favorite = favorite,
    modified = modified,
    readonly = readonly,
    etag = etag,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds(),
    syncStatus = syncStatus,
    baseEtag = etag,
    localModified = 0
)
