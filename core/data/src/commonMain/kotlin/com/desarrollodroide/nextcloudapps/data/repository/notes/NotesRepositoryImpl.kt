package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.data.sync.InFlightCreates
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.network.api.NetworkError
import com.desarrollodroide.nextcloudapps.network.api.NetworkErrorClassifier
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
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
     * Cache the GET /notes ETag per account. The API exposes a single
     * global `lastNotesEtag`, so reusing it across accounts sent account A's
     * ETag as account B's If-None-Match → spurious 304 that returned the wrong
     * account's cached notes. Keyed by accountId so each account stays isolated.
     */
    private val notesEtagByAccount = mutableMapOf<String, String?>()

    /**
     * Anti-clobber (offline-first): never let a server fetch overwrite a row that has
     * unsynced local changes (PENDING_* / CONFLICT). Returns the ids to exclude from the cache write.
     */
    private suspend fun protectedIds(accountId: String): Set<Int> =
        noteDao.getAllNotes(accountId)
            .filter { it.syncStatus != NotesSyncStatus.SYNCED }
            .map { it.id }
            .toSet()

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
     * The ETag of `GET /notes` is a hash of the content, so it **goes back to an earlier value** when
     * the server goes back to an earlier state (creating a note changes it and deleting the
     * note returns it exactly to the previous one). If the app has changed the list by itself
     * —creating, deleting, resolving a conflict with "Keep both"— and does not forget the old ETag,
     * the next load gets a **304** and neither refreshes nor prunes: a note deleted from another
     * device stayed visible until the app was restarted.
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
            // Only send the conditional ETag for the full (uncategorized)
            // query. Use this account's ETag, never a global one shared across accounts.
            val conditionalEtag = if (category == null) notesEtagByAccount[id] else null

            val notes = notesApi.getNotes(
                category = category,
                ifNoneMatch = conditionalEtag
            ).map { it.toDomain() }

            // Cache server notes, but never clobber rows with unsynced local changes (anti-clobber).
            try {
                val protected = protectedIds(id)
                noteDao.upsertNotes(notes.filter { it.id !in protected }.map { it.toEntity(id) }.keepingReadOnly(id))

                // Prunes the notes deleted from the web or from another device.
                //
                // Only on the FULL query (category == null): a response filtered by category
                // says nothing about the notes of the others, and using it to prune would delete almost the
                // whole cache. It is not reached on a 304 either, which takes its own branch without touching
                // the database.
                if (category == null) {
                    val serverIds = notes.map { it.id }.toHashSet()
                    val stale = noteDao.getSyncedNoteIds(id).filterNot { it in serverIds }
                    if (stale.isNotEmpty()) {
                        noteDao.deleteNotesByIds(id, stale)
                        logger.d { "Pruned ${stale.size} note(s) that are no longer on the server: $stale" }
                    }
                }
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache notes" }
            }

            if (category == null) {
                notesEtagByAccount[id] = notesApi.lastNotesEtag
            }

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
            val note = notesApi.getNote(noteId).toDomain()
            try {
                // Don't overwrite a local note that has unsynced changes.
                val local = noteDao.getNoteById(noteId, id)
                if (local == null || local.syncStatus == NotesSyncStatus.SYNCED) {
                    noteDao.upsertNote(note.toEntity(id))
                }
            } catch (e: Exception) {
                logger.w(e) { "Failed to cache note $noteId" }
            }
            Result.success(note)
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
        val now = Clock.System.now().epochSeconds
        val tempId = TempIds.next()
        val optimistic = NoteEntity(
            id = tempId,
            title = title,
            content = content,
            category = category,
            favorite = favorite,
            modified = now,
            readonly = false,
            etag = "",
            accountId = id,
            syncStatus = NotesSyncStatus.PENDING_CREATE,
            baseEtag = "",
            localModified = now
        )
        // The mark is set BEFORE inserting the row and kept until it has its real id: in that gap the
        // queue drain would take it for pending and upload it again (see InFlightCreates).
        return InFlightCreates.track(InFlightCreates.NOTES, tempId) {
            createNoteOnline(id, tempId, optimistic)
        }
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
        noteDao.upsertNote(optimistic)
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
            noteDao.replacePendingNote(tempId, id, real.toEntity(id))
            logger.d { "✅ Note synced: $tempId → ${real.id}" }
            Result.success(real)
        } catch (e: Exception) {
            logger.w(e) { "Failed to create note online, keeping local optimistic note as pending" }
            // If the request never even reached the server, this note CANNOT be there, so the drain must not
            // adopt one with the same title: it would be someone else's and its text would be overwritten.
            // With a failure after it went out —a response timeout, a 5xx— it may have arrived,
            // and then adopting is the right thing.
            val neverSent = when (NetworkErrorClassifier.classify(e)) {
                is NetworkError.UnknownHost,
                is NetworkError.ConnectionTimeout,
                is NetworkError.TlsFailure -> true
                is NetworkError.Unknown -> e.message.orEmpty().contains("connect", ignoreCase = true) ||
                    e::class.simpleName.orEmpty().contains("Connect")
                else -> false
            }
            if (neverSent) {
                noteDao.upsertNote(optimistic.copy(postAttempted = false))
            }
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

        // Read-only notes can't be edited: don't queue, fail clearly.
        if (existing.readonly) {
            return Result.failure(readOnlyNote())
        }
        // Don't resurrect a note already queued for deletion via a stale reference.
        if (existing.syncStatus == NotesSyncStatus.PENDING_DELETE) {
            return Result.failure(IllegalStateException("This note is pending deletion"))
        }

        val now = Clock.System.now().epochSeconds
        // Keep PENDING_CREATE if the note never reached the server; otherwise PENDING_UPDATE.
        val newStatus = if (existing.syncStatus == NotesSyncStatus.PENDING_CREATE) {
            NotesSyncStatus.PENDING_CREATE
        } else {
            NotesSyncStatus.PENDING_UPDATE
        }
        // Record WHAT the user changed, to be able to read a 412 (see `NoteFields`).
        val touched = NoteFields.touched(existing, title, content, category, favorite)
        val updated = existing.copy(
            title = title ?: existing.title,
            content = content ?: existing.content,
            category = category ?: existing.category,
            favorite = favorite ?: existing.favorite,
            modified = now,
            localModified = now,
            syncStatus = newStatus,
            pendingFields = touched?.joinToString(",")
        )
        noteDao.upsertNote(updated)

        // Not on the server yet → the create push will carry this content; nothing to update online.
        if (newStatus == NotesSyncStatus.PENDING_CREATE || noteId < 0) {
            return Result.success(updated.toDomain())
        }

        return try {
            // Everything pending, not only what is happening now: if the row carried an offline edit that the
            // queue had not uploaded yet, sending only the new field and counting the row as uploaded lost
            // the other one.
            //
            // Once the PUT goes out, it finishes even if whoever requested it is cancelled: pressing "save"
            // cancels the autosave, and a PUT cut halfway would leave the row pending until another sync.
            val server = withContext(NonCancellable) {
                val sent = retryIfLocked {
                    notesApi.updateTouchedFields(updated, touched, ifMatch = existing.baseEtag.takeIf { it.isNotBlank() })
                }.toDomain()
                noteDao.markNoteAsSynced(noteId, id, sent.etag, sent.modified, updated.localModified)
                sent
            }
            Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: server)
        } catch (e: HttpException) {
            if (e.statusCode == 412) {
                // Deferred 412: the note changed elsewhere. Don't fail the save — stash the remote
                // version and mark CONFLICT for the user to resolve from the conflict tray.
                logger.w { "Update conflict (412) for note $noteId — marked CONFLICT" }
                if (stashConflict(id, updated, touched)) {
                    // The server answers 412, not 403, to a PUT on a note shared read-only. `stashConflict` has
                    // just reverted the row, so the user has to know that the edit was not saved.
                    Result.failure(readOnlyNote())
                } else {
                    Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: updated.toDomain())
                }
            } else if (e.isAuthorizationFailure()) {
                // A 403 is NOT being offline: on a note shared read-only the server will always say no, so it is
                // not queued. The `existing.readonly` guard above does not catch it because the LIST returns
                // `readonly: false` even for notes the server will not let you write. This is where it is
                // learned: the row goes back to how it was, marked read-only. A 401 does NOT come in here: it is the session, and the edit
                // waits in the queue.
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


    /**
     * Retries a write that the server rejects with **423 Locked**.
     *
     * In Nextcloud a 423 is a **transient** lock on the note's file: someone —or the app itself, if
     * two saves of the same note overlap— holds it for an instant. It is not a user error and it
     * should not reach them as *"Failed to update note 3413: 423 Locked"*, which is what they saw
     * when resolving a conflict.
     *
     * Four attempts with growing waits (~6 s): a safety net for an occasional clash. Overlapping writes of
     * the same note are avoided by the shared lock in `NotesViewModel.resolveConflict`.
     * If it is still locked, the error goes up and the caller decides (in `updateNote` that means
     * staying in `PENDING_UPDATE` and retrying later).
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
    private fun readOnlyNote() = IllegalStateException(
        "You don't have permission to edit this note — it's shared with you as read-only."
    )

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
                noteDao.markNoteAsSynced(
                    noteId, accId, outcome.remote.etag, outcome.remote.modified, local.localModified
                )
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
            // A note shared WITHOUT write permission answers 412 just like a real conflict, and the app left
            // it in CONFLICT: a phantom conflict whose "Keep mine" can never work. The answer comes from the
            // server itself in `readonly` (it takes a little while to reflect it after creating the share: a
            // minute later it already came as `true`).
            // Note: a `PUT` that changes nothing returns 200 even with no permission, so trying to write
            // does NOT work to tell them apart.
            is PreconditionOutcome.ReadOnly -> {
                logger.w { "Note $noteId is read-only: the server does not let it be written" }
                noteDao.markNoteReadonly(noteId, accId, outcome.remote.content, outcome.remote.etag)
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
        // Created offline and never synced → just drop it locally, nothing to tell the server.
        if (noteId < 0) {
            noteDao.deleteNote(noteId, id)
            return Result.success(Unit)
        }
        val existing = noteDao.getNoteById(noteId, id) ?: return Result.success(Unit)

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
            notesApi.deleteNote(noteId)
            noteDao.deleteNote(noteId, id)
            Result.success(Unit)
        } catch (e: HttpException) {
            if (e.statusCode == 404) {
                noteDao.deleteNote(noteId, id) // already gone on the server
                Result.success(Unit)
            } else if (e.statusCode in 400..499 && e.statusCode !in setOf(401, 408, 429)) {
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
            // below start by requesting it. With no remote version, "the
            // server's" means it does not exist, and "mine" or "both" means creating it again with what I have.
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
                        noteDao.deleteNote(noteId, id)
                        noteDao.upsertNote(recreated.toEntity(id))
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
                    // It has to be retryable without duplicating. The remote version is adopted first (if it
                    // fails, nothing has been created) and the copy goes LAST. It also checks whether the copy
                    // already exists, for the case where the creation arrived but its response was lost.
                    val remote = notesApi.getNote(noteId).toDomain()
                    noteDao.upsertNote(remote.toEntity(id))

                    val copyTitle = note.title + " (conflict)"
                    val alreadyCopied = noteDao.getAllNotes(id).any {
                        it.title == copyTitle && it.content == note.content
                    }
                    if (alreadyCopied) {
                        logger.d { "KEEP_BOTH: the copy of $noteId already exists, not duplicating" }
                    } else {
                        val copy = notesApi.createNote(
                            title = copyTitle,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite
                        ).toDomain()
                        noteDao.upsertNote(copy.toEntity(id))
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Failed to resolve conflict for note $noteId ($resolution)" }
            Result.failure(e)
        }
    }

    // endregion

    /**
     * The `readonly` of the API LIST lies: it returns `false` even for a note shared without write
     * permission, and only the detail (`GET /notes/{id}`) gets it right. So a note we
     * already know to be read-only cannot be marked editable again by a listing: if it did, the app
     * would offer to edit it again and end up trying to save what the server rejects.
     */
    private suspend fun List<NoteEntity>.keepingReadOnly(accId: String): List<NoteEntity> {
        val readOnlyIds = noteDao.getAllNotes(accId).filter { it.readonly }.map { it.id }.toSet()
        if (readOnlyIds.isEmpty()) return this
        return map { if (it.id in readOnlyIds) it.copy(readonly = true) else it }
    }

}
