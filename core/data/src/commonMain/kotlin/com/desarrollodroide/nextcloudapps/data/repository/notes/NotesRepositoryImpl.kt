package com.desarrollodroide.nextcloudapps.data.repository.notes

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSettings
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

class NotesRepositoryImpl(
    private val notesApi: NotesApi
) : NotesRepository {

    private val logger = Logger.withTag("NotesRepository")

    override suspend fun getNotes(
        account: NextcloudAccount,
        category: String?
    ): Result<List<Note>> {
        return try {
            val notes = notesApi.getNotes(category = category)
                .map { it.toDomain() }
            Result.success(notes)
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch notes" }
            Result.failure(e)
        }
    }

    override suspend fun getNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Note> {
        return try {
            val note = notesApi.getNote(noteId).toDomain()
            Result.success(note)
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch note $noteId" }
            Result.failure(e)
        }
    }

    override suspend fun createNote(
        account: NextcloudAccount,
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): Result<Note> {
        return try {
            val note = notesApi.createNote(
                title = title,
                content = content,
                category = category,
                favorite = favorite
            ).toDomain()
            Result.success(note)
        } catch (e: Exception) {
            logger.w(e) { "Failed to create note" }
            Result.failure(e)
        }
    }

    override suspend fun updateNote(
        account: NextcloudAccount,
        noteId: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): Result<Note> {
        return try {
            val note = notesApi.updateNote(
                id = noteId,
                title = title,
                content = content,
                category = category,
                favorite = favorite
            ).toDomain()
            Result.success(note)
        } catch (e: Exception) {
            logger.w(e) { "Failed to update note $noteId" }
            Result.failure(e)
        }
    }

    override suspend fun deleteNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Unit> {
        return try {
            notesApi.deleteNote(noteId)
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to delete note $noteId" }
            Result.failure(e)
        }
    }

    override suspend fun getSettings(
        account: NextcloudAccount
    ): Result<NotesSettings> {
        return try {
            val settings = notesApi.getSettings().toDomain()
            Result.success(settings)
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch notes settings" }
            Result.failure(e)
        }
    }
}
