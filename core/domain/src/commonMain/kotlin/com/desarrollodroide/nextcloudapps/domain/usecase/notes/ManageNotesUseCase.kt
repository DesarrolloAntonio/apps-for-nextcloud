package com.desarrollodroide.nextcloudapps.domain.usecase.notes

import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note

class ManageNotesUseCase(
    private val notesRepository: NotesRepository
) {
    suspend fun createNote(
        account: NextcloudAccount,
        title: String = "",
        content: String = "",
        category: String = "",
        favorite: Boolean = false
    ): Result<Note> {
        if (title.isBlank() && content.isBlank()) {
            return Result.failure(IllegalArgumentException("Note must have a title or content"))
        }

        return notesRepository.createNote(
            account = account,
            title = title,
            content = content,
            category = category,
            favorite = favorite
        )
    }

    suspend fun updateNote(
        account: NextcloudAccount,
        noteId: Int,
        title: String? = null,
        content: String? = null,
        category: String? = null,
        favorite: Boolean? = null
    ): Result<Note> {
        return notesRepository.updateNote(
            account = account,
            noteId = noteId,
            title = title,
            content = content,
            category = category,
            favorite = favorite
        )
    }

    suspend fun deleteNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Unit> {
        return notesRepository.deleteNote(account, noteId)
    }

    suspend fun toggleFavorite(
        account: NextcloudAccount,
        note: Note
    ): Result<Note> {
        return notesRepository.updateNote(
            account = account,
            noteId = note.id,
            favorite = !note.favorite
        )
    }
}
