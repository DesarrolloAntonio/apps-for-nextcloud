package com.desarrollodroide.nextcloudapps.data.database.dao

import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.data.repository.notes.NoteFields
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    /**
     * Notes visible in the UI: everything except those soft-deleted offline (PENDING_DELETE),
     * which must vanish from the list immediately while the row survives until the server confirms.
     */
    @Query(
        "SELECT * FROM notes WHERE accountId = :accountId AND syncStatus != 'PENDING_DELETE' " +
            "ORDER BY modified DESC"
    )
    fun observeVisibleNotes(accountId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE accountId = :accountId ORDER BY modified DESC")
    suspend fun getAllNotes(accountId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :noteId AND accountId = :accountId")
    suspend fun getNoteById(noteId: Int, accountId: String): NoteEntity?

    @Upsert
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Upsert
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :noteId AND accountId = :accountId")
    suspend fun deleteNote(noteId: Int, accountId: String)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    /** Deletes the given notes of an account (pruning what no longer exists on the server). */
    @Query("DELETE FROM notes WHERE accountId = :accountId AND id IN (:ids)")
    suspend fun deleteNotesByIds(accountId: String, ids: List<Int>)

    /**
     * Stores what the server answered to a request that was made when the rows were [before].
     *
     * Only the rows that are still the same are touched: what was written, uploaded or deleted on the device while the
     * answer was on its way is newer than it. The ones that are not uploaded (or in conflict) are never touched.
     *
     * @param complete [server] is the whole list, so the notes that are not in it are deleted.
     * @return whether everything could be stored.
     */
    @Transaction
    suspend fun storeFromServer(
        accountId: String,
        before: List<NoteEntity>,
        server: List<NoteEntity>,
        complete: Boolean
    ): Boolean {
        val rows = getAllNotes(accountId).associateBy { it.id }
        val known = before.associateBy { it.id }
        val untouchable = (rows.keys + known.keys).filter { id ->
            rows[id] != known[id] || rows[id]?.syncStatus != NotesSyncStatus.SYNCED
        }.toSet()
        upsertNotes(
            server.filter { it.id !in untouchable }.map {
                // The list says `readonly = false` even for the notes that cannot be written; only the detail is right.
                if (complete && rows[it.id]?.readonly == true) it.copy(readonly = true) else it
            }
        )
        if (complete) {
            val serverIds = server.map { it.id }.toSet()
            deleteNotesByIds(accountId, rows.keys.filter { it !in serverIds && it !in untouchable })
        }
        return untouchable.isEmpty()
    }

    // ── Offline-first sync ──

    /** All notes with a pending mutation queued for the sync drain (excludes CONFLICT). */
    @Query(
        "SELECT * FROM notes WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    suspend fun getPendingNotes(accountId: String): List<NoteEntity>

    @Query(
        "SELECT COUNT(*) FROM notes WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    fun observePendingSyncCount(accountId: String): Flow<Int>

    /** Ids of the visible notes still waiting to upload (a PENDING_DELETE row is already hidden). */
    @Query(
        "SELECT id FROM notes WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE')"
    )
    fun observePendingNoteIds(accountId: String): Flow<List<Int>>

    @Query("SELECT * FROM notes WHERE accountId = :accountId AND syncStatus = 'CONFLICT' ORDER BY modified DESC")
    fun observeConflicts(accountId: String): Flow<List<NoteEntity>>

    /** The POST of a note created offline goes out with [content]: from here on the server may already have it. */
    @Query(
        "UPDATE notes SET postAttempted = 1, sentContent = :content WHERE id = :noteId AND accountId = :accountId"
    )
    suspend fun markPostSent(noteId: Int, accountId: String, content: String)

    /** It did not even leave the device. */
    @Query(
        "UPDATE notes SET postAttempted = 0, sentContent = NULL WHERE id = :noteId AND accountId = :accountId"
    )
    suspend fun markPostNotSent(noteId: Int, accountId: String)

    /**
     * Reconcile a note created offline: drop the temporary-id row and insert the real one.
     * A plain upsert can't do this — the PK differs, so the temp row would linger.
     *
     * What happens to the row while [newNote] is being uploaded is kept: if it is edited after
     * [sentLocalModified], the newer text stays queued, and if it is deleted, the delete is queued.
     */
    @Transaction
    suspend fun replacePendingNote(
        tempId: Int,
        accountId: String,
        newNote: NoteEntity,
        sentLocalModified: Long
    ) {
        val row = getNoteById(tempId, accountId)
        deleteNote(tempId, accountId)
        upsertNote(
            when {
                row == null || row.syncStatus == NotesSyncStatus.PENDING_DELETE ->
                    newNote.copy(syncStatus = NotesSyncStatus.PENDING_DELETE)
                row.localModified > sentLocalModified -> row.copy(
                    id = newNote.id,
                    etag = newNote.etag,
                    baseEtag = newNote.etag,
                    syncStatus = NotesSyncStatus.PENDING_UPDATE,
                    pendingFields = null, // all of them: it is not known which ones changed
                    sentContent = null
                )
                else -> newNote
            }
        )
    }

    /**
     * Mark a pushed note SYNCED, adopting the server's fresh etag/modified and clearing conflict.
     *
     * Guarded by [pushedLocalModified]: if a newer offline edit advanced `localModified` while this
     * push was in flight, the row is left PENDING_UPDATE so the newer edit is re-pushed instead of
     * being silently swallowed (and a CONFLICT row is not flipped back to SYNCED).
     */
    @Query(
        "UPDATE notes SET syncStatus = 'SYNCED', etag = :etag, baseEtag = :etag, " +
            "modified = :modified, localModified = 0, pendingFields = NULL, " +
            "conflictRemoteContent = NULL, conflictRemoteEtag = NULL " +
            "WHERE id = :noteId AND accountId = :accountId AND localModified <= :pushedLocalModified"
    )
    suspend fun markNoteAsSynced(
        noteId: Int,
        accountId: String,
        etag: String,
        modified: Long,
        pushedLocalModified: Long
    )

    /**
     * The note was edited again while [pushedLocalModified] was going up: the new edit starts from what we
     * uploaded.
     */
    @Query(
        "UPDATE notes SET etag = :etag, baseEtag = :etag WHERE id = :noteId AND accountId = :accountId " +
            "AND syncStatus = 'PENDING_UPDATE' AND localModified > :pushedLocalModified"
    )
    suspend fun rebaseNewerEdit(noteId: Int, accountId: String, etag: String, pushedLocalModified: Long)

    /** [sent] reached the server, which answered [server]. */
    @Transaction
    suspend fun markUploaded(sent: NoteEntity, server: Note) {
        markNoteAsSynced(sent.id, sent.accountId, server.etag, server.modified, sent.localModified)
        // With the old etag, the next upload would be a conflict with ourselves.
        rebaseNewerEdit(sent.id, sent.accountId, server.etag, sent.localModified)
    }

    /**
     * After resending ours on top of someone else's etag, the row keeps what the server returns —
     * which already carries theirs and ours — unless another edit is behind it (same guard as
     * [markNoteAsSynced]: that one is uploaded on the next pass).
     */
    @Transaction
    suspend fun adoptAfterResend(accountId: String, server: NoteEntity, pushedLocalModified: Long) {
        val row = getNoteById(server.id, accountId) ?: return
        if (row.localModified > pushedLocalModified) {
            rebaseNewerEdit(server.id, accountId, server.etag, pushedLocalModified)
            return
        }
        upsertNote(server.copy(readonly = row.readonly || server.readonly))
    }

    /** Park a note in CONFLICT, stashing the server's version for the user to resolve. */
    @Query(
        "UPDATE notes SET syncStatus = 'CONFLICT', " +
            "conflictRemoteContent = :remoteContent, conflictRemoteEtag = :remoteEtag " +
            "WHERE id = :noteId AND accountId = :accountId"
    )
    suspend fun markNoteConflict(noteId: Int, accountId: String, remoteContent: String?, remoteEtag: String?)

    /**
     * The note turns out to be **read-only** (shared without write permission): it takes the server's version, so it
     * is not retried forever, with the flag set so the UI does not offer to edit it again.
     *
     * @param copyId the id for a new note with the text that was written here and cannot be saved in this one.
     * @return that copy, if there was such a text.
     */
    @Transaction
    suspend fun settleReadOnly(noteId: Int, accountId: String, server: NoteEntity, copyId: Int): NoteEntity? {
        val row = getNoteById(noteId, accountId) ?: return null
        val touched = NoteFields.parse(row.pendingFields)
        val textRefused = (touched == null || NoteFields.CONTENT in touched) &&
            row.content.isNotBlank() && row.content != server.content
        val copy = if (!textRefused) null else row.copy(
            id = copyId,
            title = row.title + " (copy)",
            readonly = false,
            etag = "",
            baseEtag = "",
            syncStatus = NotesSyncStatus.PENDING_CREATE,
            postAttempted = false,
            sentContent = null,
            pendingFields = null,
            conflictRemoteContent = null,
            conflictRemoteEtag = null
        )
        copy?.let { upsertNote(it) }
        upsertNote(server.copy(readonly = true))
        return copy
    }
}
