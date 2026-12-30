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
    // ── Offline-first ──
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
    /**
     * The text that the server had the last time that it was seen, while the row has another one: in PENDING_UPDATE,
     * the one that was edited here (see [serverContent]); in CONFLICT, the one that the user has to compare.
     */
    val conflictRemoteContent: String? = null,
    val conflictRemoteEtag: String? = null,
    /**
     * Whether the POST of this note was actually sent to the server.
     *
     * Only then can the note be on the server already (the POST arrived and the response got lost). If the POST
     * never went out, one like it belongs to someone else, and adopting it would overwrite its text.
     */
    @ColumnInfo(defaultValue = "1")
    val postAttempted: Boolean = true,
    /**
     * The text that went out in a request that has had no answer, so the server may have it.
     *
     * With that POST, it is how the note is recognised on the server: the draft may have changed since then, and the
     * title is not enough (the server changes it if it is taken). With a PUT, it tells what we wrote from what somebody
     * else did.
     *
     * `null` if it is not known; then the current text is all there is to compare.
     */
    val sentContent: String? = null,
    /**
     * The fields the user has changed and that have not been uploaded yet (`title`, `content`, `category`,
     * `favorite`), separated by commas. See `NoteFields`.
     *
     * `null` is a queued row that does not record them: it is uploaded in full, and a 412 is judged by its
     * content alone. In a new note, they are the ones changed since its POST went out.
     */
    val pendingFields: String? = null
)
