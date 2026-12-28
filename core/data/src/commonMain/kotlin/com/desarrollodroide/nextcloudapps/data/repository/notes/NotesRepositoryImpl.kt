package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.model.notes.NoteDraft
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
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
import kotlinx.coroutines.CancellationException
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
    private val noteDao: NoteDao,
    private val signOutGuard: SignOutGuard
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
     * exactly to the previous one; the same goes for a star). If a row changes by any other way —creating, editing,
     * deleting, opening the note— and the old ETag is kept, the next load gets a **304** and neither refreshes nor
     * prunes: a note deleted from another device would stay visible.
     */
    private fun forgetListEtag(accountId: String) {
        notesEtagByAccount.remove(accountId)
    }

    override suspend fun clearLocalCache() = signOutGuard.clear {
        noteDao.deleteAll()
        // Conditional-request state must die with the cache: a surviving ETag
        // would 304 the next full fetch and leave the wiped list empty.
        notesEtagByAccount.clear()
        UploadedIds.forget(UploadedIds.NOTES)
    }

    // endregion

    // region Network + Cache

    override suspend fun getNotes(
        account: NextcloudAccount,
        category: String?
    ): Result<List<Note>> {
        val id = accountId(account)
        val session = signOutGuard.begin()
        return try {
            val before = noteDao.getAllNotes(id)
            // Only send the conditional ETag for the full (uncategorized)
            // query. Use this account's ETag, never a global one shared across accounts.
            val conditionalEtag = if (category == null) notesEtagByAccount[id] else null

            val (unreadable, readable) = notesApi.getNotes(
                category = category,
                ifNoneMatch = conditionalEtag
            ).partition { it.error }
            val etag = notesApi.lastNotesEtag
            val notes = readable.map { it.toDomain() }

            session.save {
                val storedAll = try {
                    noteDao.storeFromServer(
                        id, before, notes.map { it.toEntity(id) },
                        complete = category == null,
                        unreadable = unreadable.map { it.id }.toSet()
                    )
                } catch (e: Exception) {
                    logger.w(e) { "Failed to cache notes" }
                    false
                }
                // With something left out, the next request has to bring the list again instead of a 304.
                if (category == null) notesEtagByAccount[id] = etag.takeIf { storedAll }
            }

            Result.success(notes)
        } catch (e: NotModifiedException) {
            logger.d { "Notes not modified, using cache" }
            val cachedEntities = noteDao.getAllNotes(id)
            val cached = (if (category != null) cachedEntities.filter { it.category == category } else cachedEntities)
                .map { it.toDomain() }
            Result.success(cached)
        } catch (e: CancellationException) {
            throw e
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
        val session = signOutGuard.begin()
        return suspendRunCatching {
            val before = noteDao.getAllNotes(id)
            val note = notesApi.getNote(noteId).orUnreadable().toDomain()
            // The row no longer comes from the list.
            if (before.none { it.id == noteId && it.etag == note.etag }) forgetListEtag(id)
            session.save { noteDao.storeFromServer(id, before, listOf(note.toEntity(id)), complete = false) }
            // With changes that have not been uploaded, the note is the one on the device.
            noteDao.getNoteById(noteId, id)?.toDomain() ?: note
        }.onFailure { e -> logger.w(e) { "Failed to fetch note $noteId" } }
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
        noteDao.upsertNote(optimistic.copy(postAttempted = true, sentContent = content, pendingFields = ""))
        // The list no longer corresponds to the stored ETag.
        forgetListEtag(id)
        logger.d { "📝 Optimistic note created locally: $tempId ($title)" }

        val session = signOutGuard.begin()
        return try {
            val real = notesApi.createNote(
                title = title,
                content = content,
                category = category,
                favorite = favorite
            ).orUnreadable().toDomain()
            // Reconcile temp → real id (a plain upsert can't, the PK differs).
            session.save {
                UploadedIds.record(UploadedIds.NOTES, tempId, real.id)
                noteDao.replacePendingNote(tempId, id, real.toEntity(id))
            }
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
        val (existing, updated) = writeLocally(noteId, id, title, content, category, favorite)
            ?: return Result.failure(NoSuchElementException("Note $noteId not found"))
        existing.reasonNotToEdit()?.let { return Result.failure(it) }
        val touched = NoteFields.parse(updated.pendingFields)

        // Not on the server yet, or waiting for the user to choose a version: nothing to update online.
        // Nor with an earlier text whose answer got lost: the queue looks first whether the server has it.
        if (updated.syncStatus != NotesSyncStatus.PENDING_UPDATE || updated.id < 0 || updated.sentContent != null) {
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
                if (NoteFields.sendsText(touched)) noteDao.markTextSent(updated.id, id, updated.content)
                val answer = retryIfLocked {
                    notesApi.updateTouchedFields(updated, touched, ifMatch = existing.baseEtag.takeIf { it.isNotBlank() })
                }.orUnreadable().toDomain()
                noteDao.markUploaded(updated, answer.toEntity(id))
                answer
            }
            Result.success(noteDao.getNoteById(updated.id, id)?.toDomain() ?: server)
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
                    Result.success(noteDao.getNoteById(updated.id, id)?.toDomain() ?: updated.toDomain())
                }
            } else if (e.isAuthorizationFailure()) {
                // A 403 is NOT being offline: on a note shared read-only the server will always say no, so it
                // is not queued. The `existing.readonly` guard above does not catch it because the LIST returns
                // `readonly: false` even for notes the server will not let you write. The row goes back to what
                // it had, now marked read-only.
                // A 401 does NOT come in here: it is the session, and the edit waits in the queue.
                logger.w(e) { "Server refused note $noteId (${e.statusCode}); it is read-only" }
                noteDao.replaceUnlessEdited(updated, existing.copy(readonly = true))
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
        if (existing == null) return Result.success(createLocally(id, draft))

        val (before, updated) = writeLocally(
            existing.id, id,
            title = draft.title.takeIf { it != opened?.title },
            content = draft.content.takeIf { it != opened?.content },
            category = draft.category.takeIf { it != opened?.category },
            favorite = null
        ) ?: return Result.success(createLocally(id, draft))
        before.reasonNotToEdit()?.let { return Result.failure(it) }
        // The note has another text since the editor was opened: neither of the two may win silently.
        val changedMeanwhile = opened != null && draft.content != opened.content &&
            before.content != opened.content && before.content != draft.content
        if (changedMeanwhile && before.textIsOnlyHere()) {
            noteDao.upsertNote(
                newPendingNote(id, before.title + CONFLICT, before.content, before.category, before.favorite)
            )
        } else if (changedMeanwhile) {
            noteDao.markNoteConflict(updated.id, id, before.content, before.etag)
        }
        return Result.success(updated.toDomain())
    }

    override suspend fun changeLocally(
        account: NextcloudAccount,
        noteId: Int,
        category: String?,
        favorite: Boolean?
    ): Result<Note> {
        val id = accountId(account)
        val (before, updated) = writeLocally(noteId, id, null, null, category, favorite)
            ?: return Result.failure(NoSuchElementException("Note $noteId not found"))
        before.reasonNotToEdit()?.let { return Result.failure(it) }
        return Result.success(updated.toDomain())
    }

    private suspend fun createLocally(accountId: String, draft: NoteDraft): Note {
        forgetListEtag(accountId)
        val note = newPendingNote(accountId, draft.title, draft.content, draft.category, favorite = false)
        noteDao.upsertNote(note)
        return note.toDomain()
    }

    /** The server does not have this text, so it cannot be one side of a conflict: the other one comes from there. */
    private fun NoteEntity.textIsOnlyHere(): Boolean = when (syncStatus) {
        NotesSyncStatus.PENDING_UPDATE -> NoteFields.sendsText(NoteFields.parse(pendingFields))
        else -> syncStatus != NotesSyncStatus.SYNCED
    }

    /** The row of a note, also if it has been uploaded since [noteId] was read and has another id. */
    private suspend fun findRow(noteId: Int, accountId: String): NoteEntity? =
        noteDao.getNoteById(noteId, accountId) ?: uploadedNoteId(noteId)?.let { noteDao.getNoteById(it, accountId) }

    /** See [NoteDao.edit], which here follows the note as [findRow]. */
    private suspend fun editRow(
        noteId: Int,
        accountId: String,
        change: (NoteEntity) -> NoteEntity?
    ): Pair<NoteEntity, NoteEntity?>? =
        noteDao.edit(noteId, accountId, change) ?: uploadedNoteId(noteId)?.let { noteDao.edit(it, accountId, change) }

    /** A note that is created again because it was deleted on the server changes its id twice. */
    override fun uploadedNoteId(tempId: Int): Int? =
        generateSequence(UploadedIds.of(UploadedIds.NOTES, tempId)) { UploadedIds.of(UploadedIds.NOTES, it) }
            .lastOrNull()

    private fun NoteEntity.reasonNotToEdit(): Exception? = when {
        readonly -> readOnlyNote()
        // Don't resurrect a note already queued for deletion via a stale reference.
        syncStatus == NotesSyncStatus.PENDING_DELETE -> NotPossibleException(UiMessage.REASON_BEING_DELETED)
        else -> null
    }

    /**
     * Writes the edit in the row and leaves it queued. The fields that are null stay as they are.
     *
     * @return the row before and after, or `null` if there is none. It is the same one if there is a [reasonNotToEdit].
     */
    private suspend fun writeLocally(
        noteId: Int,
        accountId: String,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): Pair<NoteEntity, NoteEntity>? {
        forgetListEtag(accountId)
        val (before, after) = editRow(noteId, accountId) { row ->
            if (row.reasonNotToEdit() != null) row else row.edited(title, content, category, favorite)
        } ?: return null
        return before to (after ?: before)
    }

    @OptIn(ExperimentalTime::class)
    private fun NoteEntity.edited(title: String?, content: String?, category: String?, favorite: Boolean?): NoteEntity {
        val now = Clock.System.now().epochSeconds
        val fromServer = syncStatus == NotesSyncStatus.SYNCED
        return copy(
            title = title ?: this.title,
            content = content ?: this.content,
            category = category ?: this.category,
            favorite = favorite ?: this.favorite,
            modified = now,
            // It always goes forward: with two edits in the same second, uploading the first one would count the
            // second one as uploaded.
            localModified = maxOf(now, localModified + 1),
            syncStatus = when (syncStatus) {
                // It never reached the server.
                NotesSyncStatus.PENDING_CREATE -> NotesSyncStatus.PENDING_CREATE
                // Until the user chooses a version, nothing is uploaded.
                NotesSyncStatus.CONFLICT -> NotesSyncStatus.CONFLICT
                else -> NotesSyncStatus.PENDING_UPDATE
            },
            // WHAT the user changed, to be able to read a 412 (see `NoteFields`).
            pendingFields = NoteFields.touched(this, title, content, category, favorite)?.joinToString(","),
            conflictRemoteContent = if (fromServer) this.content else conflictRemoteContent,
            conflictRemoteEtag = if (fromServer) baseEtag else conflictRemoteEtag,
            sentContent = if (fromServer) null else sentContent
        )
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
            notesApi.getNote(noteId).orUnreadable().toDomain().toEntity(accId)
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
                val merged = notesApi.updateTouchedFields(local, touched, outcome.remote.etag).orUnreadable().toDomain()
                noteDao.markUploaded(local, merged.toEntity(accId))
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
                noteDao.replaceUnlessEdited(
                    local,
                    if (before.syncStatus == NotesSyncStatus.SYNCED) outcome.remote.copy(readonly = true)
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
        val found = findRow(noteId, id) ?: return Result.success(Unit)
        // Without write permission the server answers 403 to the DELETE: it is not queued, the user is told.
        if (found.id > 0 && found.readonly) {
            return Result.failure(readOnlyNote())
        }

        // The old ETag describes a list that is no longer ours.
        forgetListEtag(id)

        // Soft-delete: hidden from the list immediately, row survives until the server confirms. Also a new note whose
        // POST went out: the server may have it and would bring it back, so the queue looks for it. If it did not,
        // there is nothing to tell the server.
        val (existing, _) = editRow(found.id, id) { row ->
            if (row.id < 0 && !row.postAttempted) null
            else row.copy(
                syncStatus = NotesSyncStatus.PENDING_DELETE,
                localModified = maxOf(Clock.System.now().epochSeconds, row.localModified + 1)
            )
        } ?: return Result.success(Unit)
        if (existing.id < 0) return Result.success(Unit)

        val session = signOutGuard.begin()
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
                session.save { noteDao.upsertNote(existing) }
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

    /** `null` only if the server answers 404 for that note; any other failure is propagated. */
    private suspend fun noteOnServer(noteId: Int, accountId: String): NoteEntity? = try {
        notesApi.getNote(noteId).orUnreadable().toDomain().toEntity(accountId)
    } catch (e: HttpException) {
        if (e.statusCode == 404) null else throw e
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
        val session = signOutGuard.begin()
        return try {
            val remote = noteOnServer(noteId, id)
            when {
                // It has been DELETED on the server in the meantime. With no remote version, "the server's" means that
                // it does not exist, and "mine" or "both" means creating it again with what I have, which the queue
                // does.
                remote == null && resolution == NoteConflictResolution.KEEP_REMOTE ->
                    noteDao.replaceUnlessEdited(note, null)
                remote == null -> session.save {
                    val newId = TempIds.next()
                    UploadedIds.record(UploadedIds.NOTES, noteId, newId)
                    noteDao.turnIntoNewNote(noteId, id, newId)
                }
                // Discard the local edit, adopt the server's current version as SYNCED.
                resolution == NoteConflictResolution.KEEP_REMOTE -> noteDao.replaceUnlessEdited(note, remote)
                // The server has my text by now, so what is left to send is the rest.
                remote.content == note.content -> uploadMine(note, remote)
                // Mine becomes a new note in the queue at once with the row taking the server's text: there is no
                // moment in which it is nowhere or twice, and nothing to duplicate if the network fails.
                resolution == NoteConflictResolution.KEEP_BOTH ->
                    noteDao.keepBoth(id, remote, copyId = TempIds.next(), copySuffix = CONFLICT)
                // Somebody has gone on writing since the user compared both: "mine" was not an answer to this text.
                note.serverContent != null && remote.content != note.serverContent -> {
                    noteDao.markNoteConflict(noteId, id, remote.content, remote.etag)
                    return Result.failure(HttpException(412, "Note $noteId changed again on the server"))
                }
                else -> uploadMine(note, remote)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to resolve conflict for note $noteId ($resolution)" }
            Result.failure(e)
        }
    }

    /** Overwrites the server with what was changed here, using its CURRENT etag. */
    private suspend fun uploadMine(note: NoteEntity, remote: NoteEntity) {
        val server = retryIfLocked {
            notesApi.updateTouchedFields(note, NoteFields.parse(note.pendingFields), ifMatch = remote.etag)
        }.orUnreadable().toDomain()
        noteDao.markUploaded(note, server.toEntity(note.accountId))
    }

    // endregion

    private companion object {
        /** What tells apart the two notes that are left when both versions stay. */
        const val CONFLICT = " (conflict)"
    }
}
