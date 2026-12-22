package com.desarrollodroide.nextcloudapps.domain.usecase.notes

import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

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
            return Result.failure(InvalidInputException(UiMessage.NOTE_EMPTY))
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

    /** Saves what the editor has, on the device only. See [NotesRepository.saveDraft]. */
    suspend fun saveDraft(
        account: NextcloudAccount,
        noteId: Int?,
        draft: NoteDraft,
        opened: NoteDraft?
    ): Result<Note> {
        if (noteId == null && draft.title.isBlank() && draft.content.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.NOTE_EMPTY))
        }
        return notesRepository.saveDraft(account, noteId, draft, opened)
    }

    fun uploadedNoteId(tempId: Int): Int? = notesRepository.uploadedNoteId(tempId)

    /** On the device only: whoever calls it uploads it afterwards. */
    suspend fun toggleFavorite(account: NextcloudAccount, note: Note): Result<Note> =
        notesRepository.changeLocally(account, note.id, favorite = !note.favorite)

    /** On the device only: whoever calls it uploads it afterwards. */
    suspend fun setCategory(account: NextcloudAccount, noteId: Int, category: String): Result<Note> =
        notesRepository.changeLocally(account, noteId, category = category)
}
