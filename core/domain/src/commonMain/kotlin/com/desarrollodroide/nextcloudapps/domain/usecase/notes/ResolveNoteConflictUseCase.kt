package com.desarrollodroide.nextcloudapps.domain.usecase.notes

import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import kotlinx.coroutines.flow.Flow

/**
 * Resolve a deferred 412 conflict on a note (plan §5). The note stays parked in CONFLICT — its
 * local edit preserved, the server's version stashed — until the user picks a [NoteConflictResolution].
 */
class ResolveNoteConflictUseCase(
    private val notesRepository: NotesRepository
) {
    /** The notes currently in conflict (local content), for a resolution tray. */
    fun observeConflicts(account: NextcloudAccount): Flow<List<Note>> =
        notesRepository.observeConflicts(account)

    suspend operator fun invoke(
        account: NextcloudAccount,
        noteId: Int,
        resolution: NoteConflictResolution
    ): Result<Unit> = notesRepository.resolveConflict(account, noteId, resolution)
}
