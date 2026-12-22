package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class NotesRepositoryImpl(
    private val notesApi: NotesApi,
    private val noteDao: NoteDao
) : NotesRepository {

    private val logger = Logger.withTag("NotesRepository")

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    /**
     * The ETag of GET /notes, one per account. The API exposes a single global `lastNotesEtag`: reusing it
     * would send account A's ETag as account B's If-None-Match, and the 304 would leave B with stale notes.
     */
    private val notesEtagByAccount = mutableMapOf<String, String?>()

    // region Offline / Cache

    override fun observeNotes(account: NextcloudAccount): Flow<List<Note>> {
        // Visible = everything except notes soft-deleted offline (PENDING_DELETE).
        return noteDao.observeVisibleNotes(accountId(account)).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    /**
     * Forgets the ETag of this account's LIST.
     *
     * The ETag of `GET /notes` is a hash of the content, so it **goes back to an earlier value** when the
     * server goes back to an earlier state (creating a note changes it and deleting that note returns it
     * exactly to the previous one). If the app changes the list by itself —creating, deleting, resolving a
     * conflict with "Keep both"— and keeps the old ETag, the next load gets a **304** and neither refreshes nor
     * prunes: a note deleted from another device would stay visible.
     */
    private fun forgetListEtag(accountId: String) {
        notesEtagByAccount.remove(accountId)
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
            val before = noteDao.getAllNotes(id)
            // Only send the conditional ETag for the full (uncategorized)
            // query. Use this account's ETag, never a global one shared across accounts.
            val conditionalEtag = if (category == null) notesEtagByAccount[id] else null

            val notes = notesApi.getNotes(
                category = category,
                ifNoneMatch = conditionalEtag
            ).map { it.toDomain() }
            val etag = notesApi.lastNotesEtag

            val storedAll = try {
                noteDao.storeFromServer(id, before, notes.map { it.toEntity(id) }, complete = category == null)
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache notes" }
                false
            }
            // With something left out, the next request has to bring the list again instead of a 304.
            if (category == null) notesEtagByAccount[id] = etag.takeIf { storedAll }

            Result.success(notes)
        } catch (e: NotModifiedException) {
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
        val id = accountId(account)
        return try {
            val before = noteDao.getAllNotes(id)
            val note = notesApi.getNote(noteId).toDomain()
            noteDao.storeFromServer(id, before, listOf(note.toEntity(id)), complete = false)
            // With changes that have not been uploaded, the note is the one on the device.
            Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: note)
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch note $noteId" }
            Result.failure(e)
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun createNote(
        account: NextcloudAccount,
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): Result<Note> {
        val id = accountId(account)
        // Optimistic: insert a placeholder with a temporary negative id so it shows up at once.
        val optimistic = newPendingNote(id, title, content, category, favorite)
        val tempId = optimistic.id
        // The mark is set BEFORE inserting the row and kept until it has its real id: in that gap the
        // queue drain would take it for pending and upload it again (see InFlightUploads).
        return InFlightUploads.track(InFlightUploads.NOTES, tempId) {
            createNoteOnline(id, tempId, optimistic)
        }
    }

    @OptIn(ExperimentalTime::class)
    private fun newPendingNote(
        accountId: String,
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): NoteEntity {
        val now = Clock.System.now().epochSeconds
        return NoteEntity(
            id = TempIds.next(),
            title = title,
            content = content,
            category = category,
            favorite = favorite,
            modified = now,
            readonly = false,
            etag = "",
            accountId = accountId,
            syncStatus = NotesSyncStatus.PENDING_CREATE,
            baseEtag = "",
            localModified = now,
            postAttempted = false
        )
    }

    private suspend fun createNoteOnline(
        id: String,
        tempId: Int,
        optimistic: NoteEntity
    ): Result<Note> {
        val title = optimistic.title
        val content = optimistic.content
        val category = optimistic.category
        val favorite = optimistic.favorite
        // Its POST goes out right now.
        noteDao.upsertNote(optimistic.copy(postAttempted = true, sentContent = content))
        // The list no longer corresponds to the stored ETag.
        forgetListEtag(id)
        logger.d { "📝 Optimistic note created locally: $tempId ($title)" }

        return try {
            val real = notesApi.createNote(
                title = title,
                content = content,
                category = category,
                favorite = favorite
            ).toDomain()
            // Reconcile temp → real id (a plain upsert can't, the PK differs).
            UploadedIds.record(UploadedIds.NOTES, tempId, real.id)
            noteDao.replacePendingNote(tempId, id, real.toEntity(id), optimistic.localModified)
            logger.d { "✅ Note synced: $tempId → ${real.id}" }
            Result.success(real)
        } catch (e: Exception) {
            logger.w(e) { "Failed to create note online, keeping local optimistic note as pending" }
            if (e.neverReachedTheServer()) noteDao.markPostNotSent(tempId, id)
            Result.success(optimistic.toDomain())
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun updateNote(
        account: NextcloudAccount,
        noteId: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): Result<Note> {
        val id = accountId(account)
        val existing = noteDao.getNoteById(noteId, id)
            ?: return Result.failure(NoSuchElementException("Note $noteId not found"))
        existing.reasonNotToEdit()?.let { return Result.failure(it) }

        val updated = writeLocally(existing, title, content, category, favorite)
        val touched = NoteFields.parse(updated.pendingFields)

        // Not on the server yet, or waiting for the user to choose a version: nothing to update online.
        if (updated.syncStatus != NotesSyncStatus.PENDING_UPDATE || noteId < 0) {
            return Result.success(updated.toDomain())
        }

        return try {
            // Everything pending, not only what is happening now: if the row carries an offline edit that the
            // queue has not uploaded yet, sending only the new field and counting the row as uploaded would
            // lose the other one.
            //
            // Once the PUT goes out, it finishes even if whoever requested it is cancelled: pressing "save"
            // cancels the autosave, and a PUT cut halfway would leave the row pending until another sync.
            val server = withContext(NonCancellable) {
                val sent = retryIfLocked {
                    notesApi.updateTouchedFields(updated, touched, ifMatch = existing.baseEtag.takeIf { it.isNotBlank() })
                }.toDomain()
                noteDao.markUploaded(updated, sent)
                sent
            }
            Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: server)
        } catch (e: HttpException) {
            if (e.statusCode == 412) {
                // Deferred 412: the note changed elsewhere. Don't fail the save — stash the remote
                // version and mark CONFLICT for the user to resolve from the conflict tray.
                logger.w { "Update conflict (412) for note $noteId — marked CONFLICT" }
                if (stashConflict(id, existing, updated, touched)) {
                    // The server answers 412, not 403, to a PUT on a note shared read-only. The edit is already
                    // undone, so the user has to know that it is not saved.
                    Result.failure(readOnlyNote())
                } else {
                    Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: updated.toDomain())
                }
            } else if (e.isAuthorizationFailure()) {
                // A 403 is NOT being offline: on a note shared read-only the server will always say no, so it
                // is not queued. The `existing.readonly` guard above does not catch it because the LIST returns
                // `readonly: false` even for notes the server will not let you write. The row goes back to what
                // it had, now marked read-only.
                // A 401 does NOT come in here: it is the session, and the edit waits in the queue.
                logger.w(e) { "Server refused note $noteId (${e.statusCode}); it is read-only" }
                noteDao.upsertNote(existing.copy(readonly = true))
                Result.failure(e)
            } else {
                logger.w(e) { "Failed to update note $noteId online (${e.statusCode}), kept PENDING_UPDATE" }
                Result.success(updated.toDomain())
            }
        } catch (e: Exception) {
            logger.w(e) { "Failed to update note $noteId online, kept PENDING_UPDATE" }
            Result.success(updated.toDomain())
        }
    }

    override suspend fun saveDraft(
        account: NextcloudAccount,
        noteId: Int?,
        draft: NoteDraft,
        opened: NoteDraft?
    ): Result<Note> {
        val id = accountId(account)
        val existing = noteId?.let { findRow(it, id) }
        if (existing == null) {
            forgetListEtag(id)
            val note = newPendingNote(id, draft.title, draft.content, draft.category, favorite = false)
            noteDao.upsertNote(note)
            return Result.success(note.toDomain())
        }
        existing.reasonNotToEdit()?.let { return Result.failure(it) }

        val updated = writeLocally(
            existing,
            title = draft.title.takeIf { it != opened?.title },
            content = draft.content.takeIf { it != opened?.content },
            category = draft.category.takeIf { it != opened?.category },
            favorite = null
        )
        // The note has another text since the editor was opened: neither of the two may win silently.
        val changedMeanwhile = opened != null && draft.content != opened.content &&
            existing.content != opened.content && existing.content != draft.content
        if (changedMeanwhile && updated.syncStatus == NotesSyncStatus.PENDING_UPDATE) {
            noteDao.markNoteConflict(existing.id, id, existing.content, existing.etag)
        }
        return Result.success(updated.toDomain())
    }

    override suspend fun changeLocally(
        account: NextcloudAccount,
        noteId: Int,
        category: String?,
        favorite: Boolean?
    ): Result<Note> {
        val existing = findRow(noteId, accountId(account))
            ?: return Result.failure(NoSuchElementException("Note $noteId not found"))
        existing.reasonNotToEdit()?.let { return Result.failure(it) }
        return Result.success(writeLocally(existing, null, null, category, favorite).toDomain())
    }

    /** The row of a note, also if it has been uploaded since [noteId] was read and has another id. */
    private suspend fun findRow(noteId: Int, accountId: String): NoteEntity? =
        uploadedNoteId(noteId)?.let { noteDao.getNoteById(it, accountId) } ?: noteDao.getNoteById(noteId, accountId)

    override fun uploadedNoteId(tempId: Int): Int? = UploadedIds.of(UploadedIds.NOTES, tempId)

    private fun NoteEntity.reasonNotToEdit(): Exception? = when {
        readonly -> readOnlyNote()
        // Don't resurrect a note already queued for deletion via a stale reference.
        syncStatus == NotesSyncStatus.PENDING_DELETE -> NotPossibleException(UiMessage.REASON_BEING_DELETED)
        else -> null
    }

    /** Writes the edit in the row and leaves it queued. The fields that are null stay as they are. */
    @OptIn(ExperimentalTime::class)
    private suspend fun writeLocally(
        existing: NoteEntity,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): NoteEntity {
        val now = Clock.System.now().epochSeconds
        val updated = existing.copy(
            title = title ?: existing.title,
            content = content ?: existing.content,
            category = category ?: existing.category,
            favorite = favorite ?: existing.favorite,
            modified = now,
            // It always goes forward: with two edits in the same second, uploading the first one would count the
            // second one as uploaded.
            localModified = maxOf(now, existing.localModified + 1),
            syncStatus = when (existing.syncStatus) {
                // It never reached the server.
                NotesSyncStatus.PENDING_CREATE -> NotesSyncStatus.PENDING_CREATE
                // Until the user chooses a version, nothing is uploaded.
                NotesSyncStatus.CONFLICT -> NotesSyncStatus.CONFLICT
                else -> NotesSyncStatus.PENDING_UPDATE
            },
            // WHAT the user changed, to be able to read a 412 (see `NoteFields`).
            pendingFields = NoteFields.touched(existing, title, content, category, favorite)?.joinToString(",")
        )
        noteDao.upsertNote(updated)
        return updated
    }

    /**
     * Retries a write that the server rejects with **423 Locked**.
     *
     * In Nextcloud a 423 is a **transient** lock on the note's file: someone —or the app itself, if two saves
     * of the same note overlap— holds it for an instant. It is not a user error, so it should not reach them as
     * one.
     *
     * Four attempts with growing waits (~6 s): a safety net for an occasional clash. Overlapping writes of the
     * same note are avoided by the shared lock in `NotesViewModel.resolveConflict`.
     * If it is still locked, the error goes up and the caller decides (in `updateNote` that means staying in
     * `PENDING_UPDATE` and retrying later).
     */
    private suspend fun <T> retryIfLocked(
        attempts: Int = 4,
        block: suspend () -> T
    ): T {
        var delayMs = 400L
        repeat(attempts) { attempt ->
            try {
                return block()
            } catch (e: HttpException) {
                if (e.statusCode != 423 || attempt == attempts - 1) throw e
                logger.d { "Note locked on the server (423); retrying in ${delayMs}ms" }
                delay(delayMs)
                delayMs *= 2
            }
        }
        error("unreachable")
    }

    /** The same text for the three ways of finding out: the local guard, a 403 and a 412. */
    private fun readOnlyNote() = NotPossibleException(UiMessage.NOTE_READ_ONLY)

    /**
     * Decides what to do with an edit the server answered with 412, which is **not** always a conflict.
     *
     * The Notes server changes the `etag` on every PUT and answers 412 to anyone arriving with an old
     * one. That includes the app itself: with two overlapping saves of the same note (autosave and the
     * save on exit, for example) the second one carries the etag the first has just invalidated. So the
     * server content is looked at first, and only if it really differs is there a conflict to show.
     *
     * @return `true` if the note turns out to be read-only.
     */
    private suspend fun stashConflict(
        accId: String,
        before: NoteEntity,
        local: NoteEntity,
        touched: Set<String>?
    ): Boolean {
        val noteId = local.id
        val remote = try {
            notesApi.getNote(noteId).toDomain()
        } catch (e: Exception) {
            logger.w(e) { "Couldn't fetch remote for conflicted note $noteId" }
            null
        }
        when (val outcome = resolve412(local, remote, touched)) {
            is PreconditionOutcome.AlreadyApplied -> {
                logger.d { "412 on note $noteId but the server has ours: not a conflict" }
                noteDao.markUploaded(local, outcome.remote)
            }
            // Someone else changed a field that is not ours (marking it favorite from the web, for example).
            // Ours is resent on top of their etag and theirs stays. If that does not work either, the row
            // stays PENDING_UPDATE and the queue tries it.
            is PreconditionOutcome.Resend -> try {
                val merged = notesApi.updateTouchedFields(local, touched, outcome.remote.etag).toDomain()
                noteDao.adoptAfterResend(accId, merged.toEntity(accId), local.localModified)
            } catch (e: Exception) {
                logger.w(e) { "Could not resend note $noteId; it stays pending" }
            }
            // A note shared WITHOUT write permission answers 412 just like a real conflict, but its "Keep mine"
            // could never work. The server tells them apart with `readonly`, which can take a little while to
            // turn `true` after the share is created.
            // Trying to write does NOT work to tell them apart: a `PUT` that changes nothing returns 200 even
            // with no permission.
            is PreconditionOutcome.ReadOnly -> {
                logger.w { "Note $noteId is read-only: the server does not let it be written" }
                noteDao.upsertNote(
                    if (before.syncStatus == NotesSyncStatus.SYNCED) outcome.remote.toEntity(accId).copy(readonly = true)
                    // It had an edit waiting: the queue knows what to do with its text.
                    else before
                )
                return true
            }
            is PreconditionOutcome.Conflict ->
                noteDao.markNoteConflict(noteId, accId, outcome.remote.content, outcome.remote.etag)
            // The row is already PENDING_UPDATE: the queue retries it and then it is decided with data.
            PreconditionOutcome.RemoteUnavailable ->
                logger.w { "412 on note $noteId and the server could not be read; it stays pending" }
        }
        return false
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun deleteNote(
        account: NextcloudAccount,
        noteId: Int
    ): Result<Unit> {
        val id = accountId(account)
        val existing = findRow(noteId, id) ?: return Result.success(Unit)
        if (existing.id < 0) {
            if (existing.postAttempted) {
                // Its POST went out, so the server may have it and would bring it back: the queue looks for it.
                noteDao.upsertNote(existing.copy(syncStatus = NotesSyncStatus.PENDING_DELETE))
            } else {
                // Nothing to tell the server.
                noteDao.deleteNote(existing.id, id)
            }
            return Result.success(Unit)
        }

        // Without write permission the server answers 403 to the DELETE: it is not queued, the user is told.
        if (existing.readonly) {
            return Result.failure(readOnlyNote())
        }

        // Same here — the old ETag describes a list that is no longer ours.
        forgetListEtag(id)

        // Soft-delete: hidden from the list immediately, row survives until the server confirms.
        noteDao.upsertNote(
            existing.copy(
                syncStatus = NotesSyncStatus.PENDING_DELETE,
                localModified = Clock.System.now().epochSeconds
            )
        )

        return try {
            notesApi.deleteNote(existing.id)
            noteDao.deleteNote(existing.id, id)
            Result.success(Unit)
        } catch (e: HttpException) {
            if (e.statusCode == 404) {
                noteDao.deleteNote(existing.id, id) // already gone on the server
                Result.success(Unit)
            } else if (e.isServerRejection()) {
                // The safety net of the guard above, which does not fire when the API LIST says
                // `readonly=false` (a server quirk). A rejection is not "offline": the note goes back to the
                // list and the user is told.
                logger.w(e) { "The server rejected deleting note $noteId (${e.statusCode}); not queued" }
                noteDao.upsertNote(existing)
                Result.failure(e)
            } else {
                logger.w(e) { "Failed to delete note $noteId online (${e.statusCode}), kept PENDING_DELETE" }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            logger.w(e) { "Failed to delete note $noteId online, kept PENDING_DELETE" }
            Result.success(Unit)
        }
    }

    // endregion

    // region Conflict resolution

    override fun observeConflicts(account: NextcloudAccount): Flow<List<NoteConflict>> {
        return noteDao.observeConflicts(accountId(account)).map { entities ->
            entities.map { entity ->
                // The remote body was saved when the 412 was detected; the tray needs it to be able to
                // show both versions instead of asking you to choose blindly.
                NoteConflict(
                    note = entity.toDomain(),
                    remoteContent = entity.conflictRemoteContent.orEmpty()
                )
            }
        }
    }

    /** `true` only if the server answers 404 for that note; any other failure is propagated. */
    private suspend fun isNoteDeletedOnServer(noteId: Int): Boolean = try {
        notesApi.getNote(noteId)
        false
    } catch (e: HttpException) {
        if (e.statusCode == 404) true else throw e
    }

    override suspend fun resolveConflict(
        account: NextcloudAccount,
        noteId: Int,
        resolution: NoteConflictResolution
    ): Result<Unit> {
        val id = accountId(account)
        val note = noteDao.getNoteById(noteId, id)
            ?: return Result.failure(NoSuchElementException("Note $noteId not found"))
        // "Keep both" creates a new note and the other two branches change content; in all cases the
        // stored ETag no longer describes what we have.
        forgetListEtag(id)
        return try {
            // The conflicted note may have been DELETED on the server in the meantime, and the three branches
            // below start by requesting it. With no remote version, "the server's" means it does not exist, and
            // "mine" or "both" means creating it again with what I have.
            if (isNoteDeletedOnServer(noteId)) {
                when (resolution) {
                    NoteConflictResolution.KEEP_REMOTE -> noteDao.deleteNote(noteId, id)
                    NoteConflictResolution.KEEP_LOCAL, NoteConflictResolution.KEEP_BOTH -> {
                        val recreated = notesApi.createNote(
                            title = note.title,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite
                        ).toDomain()
                        UploadedIds.record(UploadedIds.NOTES, noteId, recreated.id)
                        noteDao.replacePendingNote(noteId, id, recreated.toEntity(id), note.localModified)
                    }
                }
                return Result.success(Unit)
            }
            when (resolution) {
                NoteConflictResolution.KEEP_REMOTE -> {
                    // Discard the local edit, adopt the server's current version as SYNCED.
                    val remote = notesApi.getNote(noteId).toDomain()
                    noteDao.upsertNote(remote.toEntity(id))
                }
                NoteConflictResolution.KEEP_LOCAL -> {
                    // Overwrite the server with the local content using its CURRENT etag.
                    val freshEtag = notesApi.getNote(noteId).etag
                    val server = retryIfLocked {
                        notesApi.updateNote(
                            id = noteId,
                            title = note.title,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite,
                            ifMatch = freshEtag.takeIf { it.isNotBlank() }
                        )
                    }.toDomain()
                    noteDao.markNoteAsSynced(noteId, id, server.etag, server.modified, note.localModified)
                }
                NoteConflictResolution.KEEP_BOTH -> {
                    val remote = notesApi.getNote(noteId).toDomain()
                    // Mine becomes a new note in the queue before the row takes the server's text: there is no moment
                    // in which it is nowhere, and nothing to duplicate if the network fails.
                    noteDao.upsertNote(
                        newPendingNote(id, note.title + " (conflict)", note.content, note.category, note.favorite)
                    )
                    noteDao.upsertNote(remote.toEntity(id))
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to resolve conflict for note $noteId ($resolution)" }
            Result.failure(e)
        }
    }

    // endregion
}
