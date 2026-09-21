package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "notes",
    indices = [
        Index("accountId"),
        Index("modified")
    ]
)
data class NoteEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Int,
    val title: String,
    val content: String = "",
    val category: String = "",
    val favorite: Boolean = false,
    val modified: Long = 0,
    val readonly: Boolean = false,
    val etag: String = "",
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    // ── Offline-first (F2) ──
    // Sync state of this row. Defaults to SYNCED so rows pulled from the server are clean.
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: NotesSyncStatus = NotesSyncStatus.SYNCED,
    // The ETag the server last confirmed. A deferred update sends If-Match: baseEtag (NOT the
    // live etag), so a change made elsewhere is detected as a 412 instead of being clobbered.
    @ColumnInfo(defaultValue = "")
    val baseEtag: String = "",
    // Local timestamp of the last offline edit (for ordering / last-write-wins). Does not
    // overwrite `modified` (the server's value) until the push is confirmed.
    @ColumnInfo(defaultValue = "0")
    val localModified: Long = 0,
    // When syncStatus == CONFLICT, the server's version stashed for the user to resolve.
    val conflictRemoteContent: String? = null,
    val conflictRemoteEtag: String? = null,
    /**
     * QA17-07-03: si el POST de esta nota llegó a salir hacia el servidor.
     *
     * Sólo entonces puede una nota del servidor con el mismo título ser ésta (QA-A2-07: el POST llegó
     * y se perdió la respuesta). Si nunca salió —se escribió sin red— una nota igual de título es de
     * otro, y adoptarla le sobreescribía el texto.
     */
    @ColumnInfo(defaultValue = "1")
    val postAttempted: Boolean = true,
    /**
     * QA17-07b-01: los campos que el usuario ha cambiado y aún no han subido (`title`, `content`,
     * `category`, `favorite`), separados por comas. Ver `CamposNota`.
     *
     * `null` es una fila encolada por una versión anterior, que no los apuntaba: se sube entera y se
     * resuelve como entonces.
     */
    val pendingFields: String? = null
)
