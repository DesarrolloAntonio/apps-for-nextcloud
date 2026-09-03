package com.desarrollodroide.nextcloudapps.domain.usecase.notes

import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import kotlinx.coroutines.flow.Flow

/**
 * Resolve a deferred 412 conflict on a note (plan §5). The note stays parked in CONFLICT — its
 * local edit preserved, the server's version stashed — until the user picks a [NoteConflictResolution].
 */
class ResolveNoteConflictUseCase(
    private val notesRepository: NotesRepository
) {
    /** Las notas en conflicto, **con las dos versiones**, para la bandeja de resolución. */
    fun observeConflicts(account: NextcloudAccount): Flow<List<NoteConflict>> =
        notesRepository.observeConflicts(account)

    suspend operator fun invoke(
        account: NextcloudAccount,
        noteId: Int,
        resolution: NoteConflictResolution
    ): Result<Unit> = notesRepository.resolveConflict(account, noteId, resolution)
}
