package com.desarrollodroide.nextcloudapps.data.database.dao

import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.data.repository.notes.NoteFields
import com.desarrollodroide.nextcloudapps.data.repository.notes.asNewNote
import com.desarrollodroide.nextcloudapps.data.repository.notes.mayBeOnServer
import com.desarrollodroide.nextcloudapps.data.repository.notes.startingFrom
import com.desarrollodroide.nextcloudapps.data.repository.notes.wentOutAs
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

    /**
     * Changes the row as it is at this moment, or deletes it if [change] gives nothing. Read before and written after,
     * the row of a new note that has just got its id would be there again with the temporary one.
     *
     * @return the row before and after, or `null` if there is none.
     */
    @Transaction
    suspend fun edit(
        noteId: Int,
        accountId: String,
        change: (NoteEntity) -> NoteEntity?
    ): Pair<NoteEntity, NoteEntity?>? {
        val before = getNoteById(noteId, accountId) ?: return null
        val after = change(before)
        if (after == null) deleteNote(noteId, accountId) else upsertNote(after)
        return before to after
    }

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
     * @param unreadable the ones that the server has and could not read: they stay as they are.
     * @return whether everything could be stored. The unreadable ones do not count: when they can be read, the list is
     * another one.
     */
    @Transaction
    suspend fun storeFromServer(
        accountId: String,
        before: List<NoteEntity>,
        server: List<NoteEntity>,
        complete: Boolean,
        unreadable: Set<Int> = emptySet()
    ): Boolean {
        val rows = getAllNotes(accountId).associateBy { it.id }
        val known = before.associateBy { it.id }
        val changedHere = (rows.keys + known.keys).filter { id ->
            rows[id] != known[id] || rows[id]?.syncStatus != NotesSyncStatus.SYNCED
        }.toSet()
        val untouchable = changedHere + unreadable
        // A new note of ours whose answer got lost is left for the queue, which gives its row the id it has there.
        // Stored as one more, it would be twice here, and the queue would no longer find it and would create it again.
        val waiting = rows.values.filter { it.mayBeOnServer() }
        val (ours, others) = server.filter { it.id !in untouchable }
            .partition { note -> note.id !in rows && waiting.any { it.wentOutAs(note) } }
        upsertNotes(
            others.map {
                // The list says `readonly = false` even for the notes that cannot be written; only the detail is right.
                if (complete && rows[it.id]?.readonly == true) it.copy(readonly = true) else it
            }
        )
        if (complete) {
            val serverIds = server.map { it.id }.toSet()
            deleteNotesByIds(accountId, rows.keys.filter { it !in serverIds && it !in untouchable })
        }
        return changedHere.isEmpty() && ours.isEmpty()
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

    /**
     * The POST of a note created offline is about to go out: from here on the server may already have it, and what is
     * changed is one more edit.
     *
     * @return the note as it has to go out, or `null` if it has been deleted here in the meantime.
     */
    @Transaction
    suspend fun markPostSent(noteId: Int, accountId: String): NoteEntity? {
        val row = getNoteById(noteId, accountId)?.takeIf { it.syncStatus == NotesSyncStatus.PENDING_CREATE }
        return row?.copy(postAttempted = true, sentContent = row.content, pendingFields = "")?.also { upsertNote(it) }
    }

    /** It did not even leave the device. */
    @Query(
        "UPDATE notes SET postAttempted = 0, sentContent = NULL WHERE id = :noteId AND accountId = :accountId"
    )
    suspend fun markPostNotSent(noteId: Int, accountId: String)

    /**
     * The PUT of an edit goes out with [content]. Only an answer clears it: a PUT is tried several times, so the last
     * failure does not say whether an earlier attempt arrived.
     */
    @Query("UPDATE notes SET sentContent = :content WHERE id = :noteId AND accountId = :accountId")
    suspend fun markTextSent(noteId: Int, accountId: String, content: String)

    /**
     * Reconcile a note created offline: drop the temporary-id row and insert the real one.
     * A plain upsert can't do this — the PK differs, so the temp row would linger.
     *
     * What happens to the row since [newNote] went out is kept: what is edited stays queued, and if it is deleted, the
     * delete is queued. Without the row there is nothing to do: the user has signed out.
     */
    @Transaction
    suspend fun replacePendingNote(tempId: Int, accountId: String, newNote: NoteEntity) {
        val row = getNoteById(tempId, accountId) ?: return
        deleteNote(tempId, accountId)
        if (row.syncStatus == NotesSyncStatus.PENDING_DELETE) {
            upsertNote(newNote.copy(syncStatus = NotesSyncStatus.PENDING_DELETE))
            return
        }
        val changed = (NoteFields.parse(row.pendingFields) ?: NoteFields.different(row, newNote)) +
            setOfNotNull(NoteFields.CONTENT.takeIf { row.content != newNote.content })
        upsertNote(
            if (changed.isEmpty()) newNote
            else newNote.copy(
                title = if (NoteFields.TITLE in changed) row.title else newNote.title,
                content = if (NoteFields.CONTENT in changed) row.content else newNote.content,
                category = if (NoteFields.CATEGORY in changed) row.category else newNote.category,
                favorite = if (NoteFields.FAVORITE in changed) row.favorite else newNote.favorite,
                modified = row.modified,
                localModified = row.localModified,
                syncStatus = NotesSyncStatus.PENDING_UPDATE,
                pendingFields = changed.joinToString(","),
                conflictRemoteContent = newNote.content,
                conflictRemoteEtag = newNote.etag
            )
        )
    }

    /**
     * The note no longer exists on the server and what was written here has to be created again. It goes back to the
     * queue as a new one, so that if the answer gets lost it is looked for like any other.
     *
     * @return the new note, or `null` if it has been deleted here in the meantime.
     */
    @Transaction
    suspend fun turnIntoNewNote(noteId: Int, accountId: String, newId: Int): NoteEntity? {
        val row = getNoteById(noteId, accountId) ?: return null
        deleteNote(noteId, accountId)
        if (row.syncStatus == NotesSyncStatus.PENDING_DELETE) return null
        return row.asNewNote(newId).also { upsertNote(it) }
    }

    /**
     * [sent] is on the server, which has [server]: also what somebody else changed in the note, and the title that it
     * gives it.
     *
     * If the note has been edited again since then, the newer edit stays queued and starts from here. Unless the text
     * of the server is not the one that was being edited: with this etag it would be replaced without anybody having
     * seen it, and with the old one the next upload finds out.
     */
    @Transaction
    suspend fun markUploaded(sent: NoteEntity, server: NoteEntity) {
        val row = getNoteById(sent.id, sent.accountId) ?: return
        when {
            row.syncStatus == NotesSyncStatus.PENDING_DELETE -> Unit
            row.localModified <= sent.localModified -> upsertNote(server)
            // The user had chosen mine, so the conflict is over also for what has been written since then.
            server.content == sent.content && (row.syncStatus == NotesSyncStatus.PENDING_UPDATE ||
                row.syncStatus == NotesSyncStatus.CONFLICT && sent.syncStatus == NotesSyncStatus.CONFLICT) ->
                upsertNote(row.startingFrom(server.content, server.etag))
        }
    }

    /**
     * The row [seen] becomes [other], or is deleted if it is null: the server refuses the edit, the user prefers the
     * other version, the note is gone. If it has been edited again since it was seen, that is newer than the decision
     * and it stays as it is, with all the text.
     */
    @Transaction
    suspend fun replaceUnlessEdited(seen: NoteEntity, other: NoteEntity?) {
        val row = getNoteById(seen.id, seen.accountId) ?: return
        if (row.localModified > seen.localModified) return
        if (other == null) deleteNote(seen.id, seen.accountId) else upsertNote(other)
    }

    /** The edit that is waiting starts from what the server has now. */
    @Transaction
    suspend fun startFrom(noteId: Int, accountId: String, content: String, etag: String) {
        getNoteById(noteId, accountId)
            ?.takeIf { it.syncStatus == NotesSyncStatus.PENDING_UPDATE }
            ?.let { upsertNote(it.startingFrom(content, etag)) }
    }

    /**
     * Park a note in CONFLICT, stashing the server's version for the user to resolve. Not if it has been deleted.
     *
     * No note of the server has that ETag, so if the row goes back to the queue without an answer, it is a conflict
     * again.
     */
    @Query(
        "UPDATE notes SET syncStatus = 'CONFLICT', baseEtag = 'conflict', " +
            "conflictRemoteContent = :remoteContent, conflictRemoteEtag = :remoteEtag " +
            "WHERE id = :noteId AND accountId = :accountId AND syncStatus != 'PENDING_DELETE'"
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
        val copy = if (!textRefused) null else row.asNewNote(copyId).copy(title = row.title + " (copy)")
        copy?.let { upsertNote(it) }
        upsertNote(server.copy(readonly = true))
        return copy
    }

    /** Both versions of a conflict stay: mine as a new note, and the row with the one of the [server]. */
    @Transaction
    suspend fun keepBoth(accountId: String, server: NoteEntity, copyId: Int, copySuffix: String) {
        val mine = getNoteById(server.id, accountId) ?: return
        upsertNote(mine.asNewNote(copyId).copy(title = mine.title + copySuffix))
        upsertNote(server)
    }
}
