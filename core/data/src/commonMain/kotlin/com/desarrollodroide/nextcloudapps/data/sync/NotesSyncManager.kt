package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.NonCancellable
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.data.repository.notes.hasTitleOf
import com.desarrollodroide.nextcloudapps.data.repository.notes.isInCategoryOf
import com.desarrollodroide.nextcloudapps.data.repository.notes.mayBeOnServer
import com.desarrollodroide.nextcloudapps.data.repository.notes.neverReachedTheServer
import com.desarrollodroide.nextcloudapps.data.repository.notes.orUnreadable
import com.desarrollodroide.nextcloudapps.data.repository.notes.serverContent
import com.desarrollodroide.nextcloudapps.data.repository.notes.surelyWentOutAs
import com.desarrollodroide.nextcloudapps.data.repository.notes.wentOutAs
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.repository.notes.NoteFields
import com.desarrollodroide.nextcloudapps.data.repository.notes.PreconditionOutcome
import com.desarrollodroide.nextcloudapps.data.repository.notes.resolve412
import com.desarrollodroide.nextcloudapps.data.repository.notes.updateTouchedFields
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.RefusedNoteChange
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NoteTitle
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sync of Notes offline changes with the server. Same contract as [NewsSyncManager].
 *
 * - **Push**: drain queued create/update/delete mutations. A deferred 412 (the note changed elsewhere) is NOT
 *   propagated — the note is parked in CONFLICT with the server's version stashed for the user to resolve.
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync.
 */
class NotesSyncManager(
    private val notesApi: NotesApi,
    private val noteDao: NoteDao,
    private val signOutGuard: SignOutGuard
) : NotesSyncManagerContract {
    private val logger = Logger.withTag("NotesSyncManager")
    private val pushMutex = Mutex()

    private val _refusedChanges = MutableStateFlow<List<RefusedNoteChange>>(emptyList())
    override val refusedChanges: StateFlow<List<RefusedNoteChange>> = _refusedChanges.asStateFlow()

    /** The ones of the push that is running. They are told all together at the end, or one notice would hide another. */
    private val refusedNow = mutableListOf<RefusedNoteChange>()

    /** The notes that could not be read the last time that they were looked at, to recognise one of ours. */
    private var unreadableBefore = emptySet<Int>()

    override fun refusedChangesShown(shown: List<RefusedNoteChange>) {
        _refusedChanges.update { it - shown }
    }

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    // ==================== Push ====================

    /**
     * One at a time: two at once would create every queued note twice. Whoever finds another upload running waits for
     * its turn and looks at the queue again: that one started from what there was before, so the text that has just
     * been saved would be left waiting.
     */
    override suspend fun pushPending(account: NextcloudAccount): Result<Int> =
        pushMutex.withLock {
            val session = signOutGuard.begin()
            try {
                signOutGuard.during { pushPendingInternal(account) }
            } finally {
                // They have the titles of the notes in them.
                if (!session.isOver) _refusedChanges.update { it + refusedNow }
                refusedNow.clear()
            }
        }

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        val pending = noteDao.getPendingNotes(id)
            // The one the repository is uploading right now is not ours (see InFlightUploads).
            .filterNot { InFlightUploads.isInFlight(InFlightUploads.NOTES, it.id) }
        if (pending.isEmpty()) {
            return Result.success(0)
        }
        val unknownNotes = if (pending.none { it.mayBeOnServer() }) UnknownNotes() else notesUnknownHere(id)

        var synced = 0
        pending.forEach { queued ->
            currentCoroutineContext().ensureActive()
            // It may have been edited, or be going up from the repository, since the queue was read.
            val note = noteDao.getNoteById(queued.id, id) ?: return@forEach
            if (InFlightUploads.isInFlight(InFlightUploads.NOTES, note.id)) return@forEach
            // A request that has gone out is finished even if whoever asked for the upload is gone: cut halfway, the
            // server would have the change and the row would not know.
            val uploaded = withContext(NonCancellable) {
                when (note.syncStatus) {
                    NotesSyncStatus.PENDING_CREATE -> pushCreate(id, note, unknownNotes)
                    NotesSyncStatus.PENDING_UPDATE -> pushUpdate(id, note)
                    NotesSyncStatus.PENDING_DELETE -> pushDelete(id, note, unknownNotes)
                    else -> false
                }
            }
            if (uploaded) synced++
        }
        logger.d { "Push complete: $synced notes synced" }
        return Result.success(synced)
    }

    /**
     * The notes of the server that the device does not have.
     *
     * @param unreadable the ones whose text the server could not give, so it is not known whether they are ours, and
     * that may be readable the next time.
     */
    private class UnknownNotes(
        val readable: MutableList<NoteEntity> = mutableListOf(),
        val unreadable: List<NoteEntity> = emptyList()
    ) {
        /** Looks for the one that [note] created and takes it out: it cannot be another one's too. */
        fun take(note: NoteEntity, isOurs: (NoteEntity) -> Boolean = note::wentOutAs): NoteEntity? =
            readable.filter(isOurs)
                .maxWithOrNull(compareBy({ it.title == NoteTitle.asFileName(note.title) }, note::isInCategoryOf))
                ?.also { readable.remove(it) }

        /** Whether one of those can be [note]. */
        fun mayHideOne(note: NoteEntity): Boolean = unreadable.any { note.hasTitleOf(it) }
    }

    /** See [UnknownNotes]. `null` if the server could not be asked. */
    private suspend fun notesUnknownHere(id: String): UnknownNotes? = try {
        val localIds = noteDao.getAllNotes(id).map { it.id }.toSet()
        val (unreadable, readable) = notesApi.getNotes().filter { it.id !in localIds }.partition { it.error }
        // Somebody may be writing it right now, so it is worth waiting. If it was like that the last time, it is not
        // that, and what waits for it would wait for ever.
        val waitFor = unreadable.filter { it.id !in unreadableBefore }
        unreadableBefore = unreadable.map { it.id }.toSet()
        UnknownNotes(
            readable.mapTo(mutableListOf()) { it.toDomain().toEntity(id) },
            waitFor.map { it.toDomain().toEntity(id) }
        )
    } catch (e: Exception) {
        logger.w(e) { "Couldn't read the server notes; the ones that may already be there wait" }
        null
    }

    /**
     * A note that never got its real id. If its POST went out and the response got lost, the server may already
     * have it: there is no idempotency key, so it is looked for among [unknownNotes] before creating another one.
     */
    private suspend fun pushCreate(id: String, note: NoteEntity, unknownNotes: UnknownNotes?): Boolean {
        if (note.mayBeOnServer() && unknownNotes == null) return false
        return try {
            val twin = if (note.mayBeOnServer()) unknownNotes?.take(note) else null
            if (twin != null) {
                adopt(id, note, twin)
            } else if (note.mayBeOnServer() && unknownNotes?.mayHideOne(note) == true) {
                false
            } else {
                // Before it goes out: if the response is lost, the next time it has to be looked for.
                val sent = noteDao.markPostSent(note.id, id) ?: return false
                val created = notesApi.createNote(
                    title = sent.title,
                    content = sent.content,
                    category = sent.category,
                    favorite = sent.favorite
                ).orUnreadable().toDomain()
                // First the id: an open editor looks for it as soon as the row changes.
                signOutGuard.save {
                    UploadedIds.record(UploadedIds.NOTES, note.id, created.id)
                    noteDao.replacePendingNote(note.id, id, created.toEntity(id))
                }
                true
            }
        } catch (e: Exception) {
            logger.e(e) { "Failed to push created note ${note.id}" }
            if (!note.postAttempted && e.neverReachedTheServer()) noteDao.markPostNotSent(note.id, id)
            false
        }
    }

    /**
     * [twin] is [note] already on the server. What has been written since then is one more edit: the row takes the real
     * id first, so that if the upload fails there is nothing left to recognise.
     */
    private suspend fun adopt(id: String, note: NoteEntity, twin: NoteEntity): Boolean {
        signOutGuard.save {
            UploadedIds.record(UploadedIds.NOTES, note.id, twin.id)
            noteDao.replacePendingNote(note.id, id, twin)
        }
        val row = noteDao.getNoteById(twin.id, id)
        return row?.syncStatus != NotesSyncStatus.PENDING_UPDATE || pushUpdate(id, row)
    }

    /**
     * The last text that went up had no answer. If the server has it, or still has the one it started from, the edit
     * goes on from there: with the old etag it would be a conflict with ourselves.
     *
     * @return `null` if the server cannot be asked right now.
     */
    private suspend fun afterLostAnswer(id: String, note: NoteEntity): NoteEntity? {
        val remote = try {
            notesApi.getNote(note.id).orUnreadable()
        } catch (e: HttpException) {
            // The PUT finds out what to do with it.
            return note.takeIf { e.statusCode == 404 }
        } catch (e: Exception) {
            logger.w(e) { "Couldn't look for the last text of note ${note.id}; it waits" }
            return null
        }
        if (remote.content != note.sentContent && remote.content != note.serverContent) return note
        noteDao.startFrom(note.id, id, remote.content, remote.etag)
        return noteDao.getNoteById(note.id, id)
    }

    /** Sends `If-Match: baseEtag`, so a change made elsewhere is a 412 and not a clobber. */
    private suspend fun pushUpdate(id: String, queued: NoteEntity): Boolean {
        val note = if (queued.sentContent == null) queued else afterLostAnswer(id, queued) ?: return false
        // Only what the user touched (everything, if the row does not record it).
        val touched = NoteFields.parse(note.pendingFields)
        return try {
            if (NoteFields.sendsText(touched)) noteDao.markTextSent(note.id, id, note.content)
            val server = notesApi.updateTouchedFields(
                note,
                touched,
                ifMatch = note.baseEtag.takeIf { it.isNotBlank() }
            ).orUnreadable().toDomain()
            noteDao.markUploaded(note, server.toEntity(id))
            true
        } catch (e: HttpException) {
            when {
                e.statusCode == 412 -> settle412(id, note, touched)
                e.statusCode == 404 -> settleDeletedOnServer(id, note, touched)
                // Shared read-only: the server will always say no, so it does not stay queued.
                e.isAuthorizationFailure() -> {
                    logger.w { "The server refuses note ${note.id} (${e.statusCode}): it is read-only" }
                    val remote = readNote(id, note.id)
                    if (remote != null) settleReadOnly(id, note, remote)
                    false
                }
                else -> {
                    logger.e(e) { "Failed to push updated note ${note.id} (${e.statusCode})" }
                    false
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Failed to push updated note ${note.id}" }
            false
        }
    }

    private suspend fun readNote(id: String, noteId: Int): NoteEntity? =
        runCatching { notesApi.getNote(noteId).orUnreadable().toDomain().toEntity(id) }.getOrNull()

    /**
     * A 412 is not always a conflict: the server invalidates the `etag` on every change, whether ours (two overlapping
     * saves of the SAME note) or someone else's on a field we have not touched. See `resolve412`.
     */
    private suspend fun settle412(id: String, note: NoteEntity, touched: Set<String>?): Boolean {
        val remote = readNote(id, note.id)
        when (val outcome = resolve412(note, remote, touched)) {
            is PreconditionOutcome.AlreadyApplied -> {
                logger.d { "412 on note ${note.id} but the server has ours: not a conflict" }
                noteDao.markUploaded(note, outcome.remote)
                return true
            }
            is PreconditionOutcome.Resend -> try {
                val merged = notesApi.updateTouchedFields(note, touched, outcome.remote.etag).orUnreadable().toDomain()
                noteDao.markUploaded(note, merged.toEntity(id))
                logger.d { "412 on note ${note.id} because of another field: resent $touched" }
                return true
            } catch (e: Exception) {
                logger.w(e) { "Could not resend note ${note.id}; it stays pending" }
            }
            // A note shared without write permission answers 412 just like a conflict, but its "Keep mine" could
            // never work.
            is PreconditionOutcome.ReadOnly -> {
                logger.w { "Note ${note.id} is read-only: the server rejects it" }
                settleReadOnly(id, note, outcome.remote)
            }
            is PreconditionOutcome.Conflict -> {
                logger.w { "Deferred conflict (412) for note ${note.id} — parking as CONFLICT" }
                noteDao.markNoteConflict(note.id, id, outcome.remote.content, outcome.remote.etag)
            }
            PreconditionOutcome.RemoteUnavailable ->
                logger.w { "412 on note ${note.id} and the server could not be read; it stays pending" }
        }
        return false
    }

    /**
     * Somebody deleted the note elsewhere. With text of ours that has **not been uploaded** it is created again, as the
     * Nextcloud web does; a star or a category do not undo a delete, so then it is deleted here too.
     */
    private suspend fun settleDeletedOnServer(id: String, note: NoteEntity, touched: Set<String>?): Boolean {
        if (touched != null && touched.all { it == NoteFields.FAVORITE || it == NoteFields.CATEGORY }) {
            // What has just been written in it is found by the next upload.
            noteDao.replaceUnlessEdited(note, null)
            logger.w { "Note ${note.id} no longer existed; it only had $touched pending: discarded" }
            return true
        }
        logger.w { "Note ${note.id} no longer exists on the server; it is created again" }
        val recreated = signOutGuard.save {
            val newId = TempIds.next()
            UploadedIds.record(UploadedIds.NOTES, note.id, newId)
            noteDao.turnIntoNewNote(note.id, id, newId)
        } ?: return true
        return pushCreate(id, recreated, unknownNotes = null)
    }

    /** The edit cannot be saved in that note, now or ever. The text is not thrown away: it goes to a note of its own. */
    private suspend fun settleReadOnly(id: String, note: NoteEntity, remote: NoteEntity) {
        val copy = noteDao.settleReadOnly(note.id, id, remote, copyId = TempIds.next())
        refusedNow += RefusedNoteChange(
            title = note.title,
            kind = if (copy != null) RefusedNoteChange.Kind.EDIT_KEPT_IN_COPY else RefusedNoteChange.Kind.EDIT
        )
        // Now and not with the next upload, which nothing would start.
        copy?.let { pushCreate(id, it, unknownNotes = null) }
    }

    private suspend fun pushDelete(id: String, note: NoteEntity, unknownNotes: UnknownNotes?): Boolean {
        val serverId = when {
            note.id > 0 -> note.id
            unknownNotes == null -> return false
            unknownNotes.mayHideOne(note) -> return false
            else -> unknownNotes.take(note, note::surelyWentOutAs)?.id
        }
        try {
            if (serverId != null) notesApi.deleteNote(serverId)
        } catch (e: Exception) {
            val status = (e as? HttpException)?.statusCode
            when {
                // It is already gone.
                status == 404 -> Unit
                e.isServerRejection() -> {
                    restoreRefusedDelete(id, note, readOnly = status == 403)
                    return false
                }
                else -> {
                    logger.e(e) { "Failed to push deleted note ${note.id}" }
                    return false
                }
            }
        }
        noteDao.deleteNote(note.id, id)
        return true
    }

    /** The server will always say no, so the note goes back to the list instead of staying hidden and queued. */
    private suspend fun restoreRefusedDelete(id: String, note: NoteEntity, readOnly: Boolean) {
        logger.w { "The server refuses to delete note ${note.id}: it goes back to the list" }
        // With no real id, the next list brings it.
        if (note.id < 0) noteDao.deleteNote(note.id, id)
        else signOutGuard.save {
            noteDao.upsertNote(
                note.copy(
                    accountId = id,
                    // An edit that was waiting when it was deleted goes on waiting.
                    syncStatus = if (note.pendingFields == null) NotesSyncStatus.SYNCED
                        else NotesSyncStatus.PENDING_UPDATE,
                    readonly = note.readonly || readOnly
                )
            )
        }
        refusedNow += RefusedNoteChange(note.title, RefusedNoteChange.Kind.DELETE)
    }

    // ==================== Observable state ====================

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        noteDao.observePendingSyncCount(accountId(account))

    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> =
        noteDao.observeConflicts(accountId(account)).map { it.size }

    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> =
        noteDao.observePendingNoteIds(accountId(account)).map { it.toSet() }
}
