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
import com.desarrollodroide.nextcloudapps.model.notes.NotesSettings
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
     * Monotonic, always-negative temporary ids for optimistic creates. Seeded from the clock
     * (distinct across app sessions) and decremented per create (distinct within a session, even
     * for two creates in the same second), kept inside Int range so the `id < 0` "not on the
     * server" sentinel can never overflow into a positive value (the post-2038 `.toInt()` overflow).
     */
    @OptIn(ExperimentalTime::class)
    private var nextTempId: Int =
        TempIds.next()

    private fun allocateTempId(): Int {
        val id = nextTempId
        nextTempId = if (nextTempId <= Int.MIN_VALUE + 1) -1 else nextTempId - 1
        return id
    }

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
            val protected = protectedIds(id)
            noteDao.upsertNotes(notes.filter { it.id !in protected }.map { it.toEntity(id) }.conservandoSoloLectura(id))
            logger.d { "Initial sync complete: ${notes.size} notes" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.w(e) { "Initial sync failed" }
            Result.failure(e)
        }
    }

    /**
     * Forgets the ETag of this account's LIST.
     *
     * The ETag of `GET /notes` is a hash of the content, so it **goes back to an earlier value** when
     * the server goes back to an earlier state (measured: creating a note changes it and deleting the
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
                noteDao.upsertNotes(notes.filter { it.id !in protected }.map { it.toEntity(id) }.conservandoSoloLectura(id))

                // Notes were NEVER pruned. A note deleted from the web or from another device stayed in Room
                // forever: it kept appearing in the list, in search and in the category counters, and only
                // disappeared on logout.
                //
                // Pruning happens only on the FULL query (category == null): a response filtered by category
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
        val tempId = allocateTempId()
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
            // adopt one with the same title: it would be someone else's and its text would be overwritten
            // (measured). With a failure after it went out —a response timeout, a 5xx— it may have arrived,
            // and then adopting is the right thing.
            val nuncaSalio = when (NetworkErrorClassifier.classify(e)) {
                is NetworkError.UnknownHost,
                is NetworkError.ConnectionTimeout,
                is NetworkError.TlsFailure -> true
                is NetworkError.Unknown -> e.message.orEmpty().contains("connect", ignoreCase = true) ||
                    e::class.simpleName.orEmpty().contains("Connect")
                else -> false
            }
            if (nuncaSalio) {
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
            // Once the PUT goes out, it finishes even if whoever requested it is cancelled. Autosave is
            // cancelled when "save" is pressed; if the PUT was in flight it was cut halfway
            // (CancellationException), the row stayed PENDING_UPDATE and the save that came after saw nothing
            // new to send: the category stayed "Pending" for more than 30 s until another sync uploaded it
            // (measured on the emulator).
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
                    // The server answers **412** —not 403— to a PUT on a note shared read-only, and `stashConflict`
                    // has just reverted the row. But this still returned SUCCESS: the editor closed and the user
                    // read "Note updated" over an edit that the server had rejected and that no longer existed even
                    // locally (measured with a second account as the recipient).
                    Result.failure(readOnlyNote())
                } else {
                    Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: updated.toDomain())
                }
            } else if (e.isAuthorizationFailure()) {
                // A 403 is NOT being offline: the server said no, and on a note shared read-only it will always
                // say no. Before, it fell into the `else` below, that is: SUCCESS was returned, the editor
                // closed, the user read "Note updated" and the row stayed PENDING_UPDATE, retrying forever.
                //
                // The `existing.readonly` guard above does not catch it because **the listing lies**
                // (`GET /notes` gives `readonly: false` on a note the server will not let you write, measured).
                // This is where it is learned: the row is reverted to how it was and marked read-only, so the
                // screen stops offering Edit. A 401 does NOT come in here: it is the session, and the edit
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
     * Four attempts with growing waits (~6 s). It was once raised to six (~25 s) on the belief that
     * the lock was the server's, and it was the other way round: **the app itself caused it** by
     * overlapping two writes of the same note, so more retries only added more contention. With the
     * shared lock in `NotesViewModel.resolveConflict` this is now what it should always have been: a
     * safety net for an occasional clash, not the fix.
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

    /**
     * A 412 is **not** always a conflict.
     *
     * The Notes server changes the `etag` on every PUT and rejects with 412 anyone arriving with an
     * old one (checked against the server: PUT with the previous etag → 412). That includes the ones
     * the app itself trips over: two overlapping saves of the same note —autosave while you type and
     * the save on exit, or `updateNote` and the `SyncManager` pushing the same row— make the second
     * one arrive with the etag the first one has just invalidated.
     *
     * The user saw it like this: create a note, edit it, and a *"Sync conflicts"* notice appears for
     * a note that **nobody else had touched**.
     *
     * So before parking anything, the server content is looked at: if it is what we had just sent,
     * our own write won and only the `etag` needs refreshing. Only if it really differs is there a
     * conflict to show.
     */
    /**
     * The same text for the three ways of finding out: the local guard, the DELETE that returns 403
     * and the PUT that returns 412 on a note that turns out to be read-only. It is drawn by
     * `NotesViewModel.mensajeDeError`, which for anything that is not an `HttpException` uses `message`
     * as it is.
     */
    private fun readOnlyNote() = IllegalStateException(
        "You don't have permission to edit this note — it's shared with you as read-only."
    )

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
            // does NOT work to tell them apart (measured).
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

        // Without write permission the server answers 403 to the DELETE, and since the delete is
        // optimistic the note disappeared from the list with a "Note deleted" while still alive on the
        // server, with the row stuck in PENDING_DELETE **forever** (badge included). Same as in
        // `updateNote`: it is not queued, the user is told.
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
                // list and the user is told, instead of hiding and retrying forever against a server that will
                // always say no (measured).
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

    // region Conflict resolution

    override fun observeConflicts(account: NextcloudAccount): Flow<List<NoteConflict>> {
        return noteDao.observeConflicts(accountId(account)).map { entities ->
            entities.map { entidad ->
                // The remote body was saved when the 412 was detected; the tray needs it to be able to
                // show both versions instead of asking you to choose blindly.
                NoteConflict(
                    note = entidad.toDomain(),
                    remoteContent = entidad.conflictRemoteContent.orEmpty()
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
            // The conflicted note may have been DELETED on the server in the meantime. The three branches
            // below start by requesting it, the 404 took all three down and the conflict stayed forever: no
            // button made the notice go away (measured on Android and iOS). With no remote version, "the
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
                    // This has to be retryable without duplicating.
                    //
                    // Before, the copy was created FIRST and then the remote version was read. If that second call
                    // failed —network, 500, whatever— the whole block returned an error, the conflict stayed in the
                    // tray and the user pressed "keep both" again… creating **another copy**. With a bad
                    // connection it filled up with "(conflict)", "(conflict)", "(conflict)".
                    //
                    // Now: the remote version is adopted first (if it fails, nothing has been created) and the
                    // creation goes LAST, so a failure in between leaves no stray copies. It also checks whether
                    // the copy already exists, for the case where the creation reached the server but the response
                    // was lost.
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
     * permission, and only the detail (`GET /notes/{id}`) gets it right (measured). So a note we
     * already know to be read-only cannot be marked editable again by a listing: if it did, the app
     * would offer to edit it again and end up trying to save what the server rejects.
     */
    private suspend fun List<NoteEntity>.conservandoSoloLectura(accId: String): List<NoteEntity> {
        val soloLectura = noteDao.getAllNotes(accId).filter { it.readonly }.map { it.id }.toSet()
        if (soloLectura.isEmpty()) return this
        return map { if (it.id in soloLectura) it.copy(readonly = true) else it }
    }

}
