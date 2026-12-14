package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes WHERE accountId = :accountId ORDER BY modified DESC")
    fun observeAllNotes(accountId: String): Flow<List<NoteEntity>>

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

    @Query("DELETE FROM notes WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    /**
     * Ids of the SYNCED notes of an account: the only ones that can be pruned.
     *
     * Those with a pending local mutation (or an unresolved conflict) are never candidates: pruning
     * them would destroy user work that has not reached the server yet.
     */
    @Query("SELECT id FROM notes WHERE accountId = :accountId AND syncStatus = 'SYNCED'")
    suspend fun getSyncedNoteIds(accountId: String): List<Int>

    /** Deletes the given notes of an account (pruning what no longer exists on the server). */
    @Query("DELETE FROM notes WHERE accountId = :accountId AND id IN (:ids)")
    suspend fun deleteNotesByIds(accountId: String, ids: List<Int>)

    // ── Offline-first sync ──

    /** All notes with a pending mutation queued for the sync drain (excludes CONFLICT). */
    @Query(
        "SELECT * FROM notes WHERE accountId = :accountId AND " +
            "syncStatus IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
    )
    suspend fun getPendingNotes(accountId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE accountId = :accountId AND syncStatus = :status")
    suspend fun getNotesBySyncStatus(accountId: String, status: NotesSyncStatus): List<NoteEntity>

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

    @Query("SELECT COUNT(*) FROM notes WHERE accountId = :accountId AND syncStatus = 'CONFLICT'")
    fun observeConflictCount(accountId: String): Flow<Int>

    /**
     * Reconcile a note created offline: drop the temporary-id row and insert the real one.
     * A plain upsert can't do this — the PK differs, so the temp row would linger.
     */
    @Transaction
    suspend fun replacePendingNote(tempId: Int, accountId: String, newNote: NoteEntity) {
        deleteNote(tempId, accountId)
        upsertNote(newNote)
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
     * After resending ours on top of someone else's etag, the row keeps what the server returns —
     * which already carries theirs and ours — unless another edit is behind it (same guard as
     * [markNoteAsSynced]: that one is uploaded on the next pass).
     */
    @Transaction
    suspend fun adoptAfterResend(accountId: String, server: NoteEntity, pushedLocalModified: Long) {
        val row = getNoteById(server.id, accountId) ?: return
        if (row.localModified > pushedLocalModified) return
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
     * The note turns out to be **read-only** (shared without write permission): it is left with the
     * server content and `SYNCED`, so it is not retried forever, and with the flag set so the UI does
     * not offer to edit it again.
     */
    @Query(
        "UPDATE notes SET readonly = 1, content = :remoteContent, etag = :remoteEtag, " +
            "baseEtag = :remoteEtag, syncStatus = 'SYNCED', pendingFields = NULL, conflictRemoteContent = NULL, " +
            "conflictRemoteEtag = NULL WHERE id = :noteId AND accountId = :accountId"
    )
    suspend fun markNoteReadonly(noteId: Int, accountId: String, remoteContent: String, remoteEtag: String)
}
