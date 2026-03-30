package com.desarrollodroide.nextcloudapps.data.repository.notes

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSettings
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.ktor.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NotesRepositoryImpl(
    private val notesApi: NotesApi,
    private val noteDao: NoteDao
) : NotesRepository {

    private val logger = Logger.withTag("NotesRepository")

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    // region Offline / Cache

    override fun observeNotes(account: NextcloudAccount): Flow<List<Note>> {
        return noteDao.observeAllNotes(accountId(account)).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getCachedNotes(account: NextcloudAccount): Result<List<Note>> {
        return try {
            val notes = noteDao.getAllNotes(accountId(account)).map { it.toDomain() }
            Result.success(notes)
        } catch (e: Exception) {
            logger.w(e) { "Failed to load cached notes" }
            Result.failure(e)
        }
    }

    override suspend fun performInitialSync(account: NextcloudAccount): Result<Unit> {
        val id = accountId(account)
        return try {
            logger.d { "Starting initial sync for $id" }
            val notes = notesApi.getNotes().map { it.toDomain() }
            noteDao.upsertNotes(notes.map { it.toEntity(id) })
            logger.d { "Initial sync complete: ${notes.size} notes" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Initial sync failed" }
            Result.failure(e)
        }
    }

    override suspend fun clearLocalCache() {
        noteDao.deleteAll()
    }

    // endregion

    // region Network + Cache

    override suspend fun getNotes(
        account: NextcloudAccount,
        category: String?
    ): Result<List<Note>> {
        return try {
            val notes = notesApi.getNotes(
                category = category,
                ifNoneMatch = notesApi.lastNotesEtag
            ).map { it.toDomain() }

            // Cache all notes
            try {
                val id = accountId(account)
                noteDao.upsertNotes(notes.map { it.toEntity(id) })
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache notes" }
            }

            Result.success(notes)
        } catch (e: NotModifiedException) {
            // 304 - data unchanged, return cached data
            logger.d { "Notes not modified, using cache" }
            val cached = noteDao.getAllNotes(accountId(account)).map { it.toDomain() }
            Result.success(cached)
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
            // Cache single note
            try {
                noteDao.upsertNote(note.toEntity(accountId(account)))
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache note $noteId" }
            }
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
            // Cache the new note
            try {
                noteDao.upsertNote(note.toEntity(accountId(account)))
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache created note" }
            }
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
            // Cache the updated note
            try {
                noteDao.upsertNote(note.toEntity(accountId(account)))
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache updated note" }
            }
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
            // Remove from cache
            try {
                noteDao.deleteNote(noteId, accountId(account))
            } catch (e: Exception) {
                logger.w(e) { "Failed to remove note from cache" }
            }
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

    // endregion
}
