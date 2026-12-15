package com.desarrollodroide.nextcloudapps.domain.repository.notes

import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import kotlinx.coroutines.flow.Flow

interface NotesRepository {

    // Offline / cache
    fun observeNotes(account: NextcloudAccount): Flow<List<Note>>

    suspend fun clearLocalCache()

    suspend fun getNotes(
        account: NextcloudAccount,
        category: String? = null
    ): Result<List<Note>>

    suspend fun getNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Note>

    suspend fun createNote(
        account: NextcloudAccount,
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): Result<Note>

    suspend fun updateNote(
        account: NextcloudAccount,
        noteId: Int,
        title: String? = null,
        content: String? = null,
        category: String? = null,
        favorite: Boolean? = null
    ): Result<Note>

    /**
     * Saves what the editor has on the device and leaves it queued, so that typing never waits for the network.
     *
     * @param noteId null for a new note. One that has been uploaded meanwhile is followed to its new id, and one that
     * is gone is created again.
     * @param opened what the editor started from. Only what differs from it is written, so that what changed elsewhere
     * stays. If the text changed on both sides, the note is left in conflict with the two versions.
     */
    suspend fun saveDraft(
        account: NextcloudAccount,
        noteId: Int?,
        draft: NoteDraft,
        opened: NoteDraft?
    ): Result<Note>

    /** Like [saveDraft], for what is changed from the list. The fields that are null stay as they are. */
    suspend fun changeLocally(
        account: NextcloudAccount,
        noteId: Int,
        category: String? = null,
        favorite: Boolean? = null
    ): Result<Note>

    /** The id the server gave to a note created offline, if it has been uploaded in this run. */
    fun uploadedNoteId(tempId: Int): Int?

    suspend fun deleteNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Unit>

    // ── Offline-first conflict resolution (F2) ──

    /** Notes parked in CONFLICT (deferred 412), exposing the local content for a resolution tray. */
    fun observeConflicts(account: NextcloudAccount): Flow<List<NoteConflict>>

    /** Resolve a single conflicted note with the user's chosen [resolution]. Online operation. */
    suspend fun resolveConflict(
        account: NextcloudAccount,
        noteId: Int,
        resolution: NoteConflictResolution
    ): Result<Unit>
}
