package com.desarrollodroide.nextcloudapps.domain.usecase.notes

import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.coroutines.flow.Flow

class GetNotesUseCase(
    private val notesRepository: NotesRepository
) {
    suspend operator fun invoke(
        account: NextcloudAccount,
        category: String? = null,
        searchQuery: String? = null
    ): Result<List<Note>> {
        return notesRepository.getNotes(account, category).map { notes ->
            if (searchQuery.isNullOrBlank()) {
                notes
            } else {
                val query = searchQuery.lowercase()
                notes.filter { note ->
                    note.title.lowercase().contains(query) ||
                        note.content.lowercase().contains(query) ||
                        note.category.lowercase().contains(query)
                }
            }
        }
    }

    suspend fun getNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Note> {
        return notesRepository.getNote(account, noteId)
    }

    fun observeNotes(account: NextcloudAccount): Flow<List<Note>> {
        return notesRepository.observeNotes(account)
    }

    suspend fun getCategories(
        account: NextcloudAccount
    ): Result<List<String>> {
        return notesRepository.getNotes(account).map { notes ->
            notes.map { it.category }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
        }
    }
}
