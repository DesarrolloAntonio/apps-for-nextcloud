package com.desarrollodroide.nextcloudapps.data.repository.notes

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSettings
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.ktor.ConflictException
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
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

    /**
     * C7 fix: cache the GET /notes ETag per account. The API exposes a single
     * global `lastNotesEtag`, so reusing it across accounts sent account A's
     * ETag as account B's If-None-Match → spurious 304 that returned the wrong
     * account's cached notes. Keyed by accountId so each account stays isolated.
     */
    private val notesEtagByAccount = mutableMapOf<String, String?>()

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
        // Conditional-request state must die with the cache: a surviving ETag
        // would 304 the next full fetch and leave the wiped list empty.
        notesEtagByAccount.clear()
    }

    // endregion

    // region Network + Cache

    override suspend fun getNotes(
        account: NextcloudAccount,
        category: String?
    ): Result<List<Note>> {
        val id = accountId(account)
        return try {
            // C5 fix: only send the conditional ETag for the full (uncategorized)
            // query. The cached ETag belongs to GET /notes with no filter; sending
            // it on a category request triggered a spurious 304 whose cache
            // fallback returned ALL notes, ignoring the category.
            // C7 fix: use this account's ETag, never a global one shared across accounts.
            val conditionalEtag = if (category == null) notesEtagByAccount[id] else null

            val notes = notesApi.getNotes(
                category = category,
                ifNoneMatch = conditionalEtag
            ).map { it.toDomain() }

            // Cache all notes
            try {
                noteDao.upsertNotes(notes.map { it.toEntity(id) })
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache notes" }
            }

            // Capture the fresh ETag for this account (only the full query carries one)
            if (category == null) {
                notesEtagByAccount[id] = notesApi.lastNotesEtag
            }

            Result.success(notes)
        } catch (e: NotModifiedException) {
            // 304 - data unchanged, return cached data. Only the uncategorized
            // query sends an ETag, so a 304 implies no category; still filter
            // defensively if a category was requested.
            logger.d { "Notes not modified, using cache" }
            val cachedEntities = noteDao.getAllNotes(id)
            val cached = (if (category != null) cachedEntities.filter { it.category == category } else cachedEntities)
                .map { it.toDomain() }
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
        val id = accountId(account)
        return try {
            // C6 fix: send If-Match with the cached note's ETag so the server
            // rejects a stale overwrite (412) instead of silently clobbering a
            // change made on another device/web (last-write-wins = data loss).
            val ifMatch = noteDao.getNoteById(noteId, id)?.etag?.takeIf { it.isNotBlank() }

            val note = notesApi.updateNote(
                id = noteId,
                title = title,
                content = content,
                category = category,
                favorite = favorite,
                ifMatch = ifMatch
            ).toDomain()
            // Cache the updated note
            try {
                noteDao.upsertNote(note.toEntity(id))
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache updated note" }
            }
            Result.success(note)
        } catch (e: HttpException) {
            if (e.statusCode == 412) {
                // Precondition Failed: the note changed on the server since our
                // last sync. Surface a clear conflict instead of losing data.
                logger.w(e) { "Update conflict (412) for note $noteId" }
                Result.failure(
                    ConflictException("This note was changed elsewhere. Reload it before saving again.")
                )
            } else {
                logger.w(e) { "Failed to update note $noteId" }
                Result.failure(e)
            }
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
