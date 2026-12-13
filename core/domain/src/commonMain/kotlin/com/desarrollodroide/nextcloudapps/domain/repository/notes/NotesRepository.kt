package com.desarrollodroide.nextcloudapps.domain.repository.notes

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NotesSettings
import kotlinx.coroutines.flow.Flow

interface NotesRepository {

    // Offline / cache
    fun observeNotes(account: NextcloudAccount): Flow<List<Note>>
    suspend fun getCachedNotes(account: NextcloudAccount): Result<List<Note>>
    suspend fun performInitialSync(account: NextcloudAccount): Result<Unit>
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

    suspend fun deleteNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Unit>

    suspend fun getSettings(
        account: NextcloudAccount
    ): Result<NotesSettings>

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
