package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.NonCancellable
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.data.repository.notes.neverReachedTheServer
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
    private val noteDao: NoteDao
) : NotesSyncManagerContract {
    private val logger = Logger.withTag("NotesSyncManager")
    private val pushMutex = Mutex()

    private val _refusedChanges = MutableStateFlow<List<RefusedNoteChange>>(emptyList())
    override val refusedChanges: StateFlow<List<RefusedNoteChange>> = _refusedChanges.asStateFlow()

    /** The ones of the push that is running. They are told all together at the end, or one notice would hide another. */
    private val refusedNow = mutableListOf<RefusedNoteChange>()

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
            try {
                pushPendingInternal(account)
            } finally {
                _refusedChanges.update { it + refusedNow }
                refusedNow.clear()
            }
        }

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        val pending = noteDao.getPendingNotes(id)
            // The one the repository is uploading right now is not ours (see InFlightCreates).
            .filterNot { InFlightCreates.isInFlight(InFlightCreates.NOTES, it.id) }
        if (pending.isEmpty()) {
            return Result.success(0)
        }
        val unknownNotes = if (pending.none { it.mayBeOnServer() }) mutableListOf() else notesUnknownHere(id)

        var synced = 0
        pending.forEach { note ->
            currentCoroutineContext().ensureActive()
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

    /** It has no real id, but its POST went out: the server may have it, if what got lost was the response. */
    private fun NoteEntity.mayBeOnServer() = id < 0 && postAttempted

    /** The notes of the server that the device does not have, or null if they could not be read. */
    private suspend fun notesUnknownHere(id: String): MutableList<Note>? = try {
        val localIds = noteDao.getAllNotes(id).map { it.id }.toSet()
        notesApi.getNotes().map { it.toDomain() }.filterTo(mutableListOf()) { it.id !in localIds }
    } catch (e: Exception) {
        logger.w(e) { "Couldn't read the server notes; the ones that may already be there wait" }
        null
    }

    /**
     * Whether [remote] is what our POST created. It is recognised by the text, which the server keeps as it is. The
     * title does not say it: if it was taken by somebody else's note, ours is the one called "Title (2)". With no text,
     * it is all there is.
     */
    private fun NoteEntity.wentOutAs(remote: Note): Boolean {
        val sent = sentContent ?: content
        return remote.content == sent &&
            (sent.isNotBlank() || (isTitleOf(remote) && remote.category == category))
    }

    private fun NoteEntity.isTitleOf(remote: Note): Boolean =
        remote.title == title || NUMBERED_TITLE.matchEntire(remote.title)?.groupValues?.get(1) == title

    /**
     * A note that never got its real id. If its POST went out and the response got lost, the server may already
     * have it: there is no idempotency key, so it is looked for among [unknownNotes] before creating another one.
     */
    private suspend fun pushCreate(id: String, note: NoteEntity, unknownNotes: MutableList<Note>?): Boolean {
        if (note.mayBeOnServer() && unknownNotes == null) return false
        return try {
            val twin = if (!note.mayBeOnServer()) null else unknownNotes?.firstOrNull { note.wentOutAs(it) }
            if (twin != null) {
                unknownNotes?.remove(twin)
                adopt(id, note, twin)
            } else {
                // Before it goes out: if the response is lost, the next time it has to be looked for.
                noteDao.markPostSent(note.id, id, note.content)
                val created = notesApi.createNote(
                    title = note.title,
                    content = note.content,
                    category = note.category,
                    favorite = note.favorite
                ).toDomain()
                // First the id: an open editor looks for it as soon as the row changes.
                UploadedIds.record(UploadedIds.NOTES, note.id, created.id)
                noteDao.replacePendingNote(note.id, id, created.toEntity(id), note.localModified)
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
    private suspend fun adopt(id: String, note: NoteEntity, twin: Note): Boolean {
        val same = twin.content == note.content && twin.favorite == note.favorite &&
            twin.title == note.title && twin.category == note.category
        UploadedIds.record(UploadedIds.NOTES, note.id, twin.id)
        noteDao.replacePendingNote(
            note.id, id, twin.toEntity(id),
            sentLocalModified = if (same) note.localModified else Long.MIN_VALUE
        )
        val row = noteDao.getNoteById(twin.id, id)
        return row?.syncStatus != NotesSyncStatus.PENDING_UPDATE || pushUpdate(id, row)
    }

    /** Sends `If-Match: baseEtag`, so a change made elsewhere is a 412 and not a clobber. */
    private suspend fun pushUpdate(id: String, note: NoteEntity): Boolean {
        // Only what the user touched (everything, if the row does not record it).
        val touched = NoteFields.parse(note.pendingFields)
        return try {
            val server = notesApi.updateTouchedFields(
                note,
                touched,
                ifMatch = note.baseEtag.takeIf { it.isNotBlank() }
            ).toDomain()
            noteDao.markUploaded(note, server)
            true
        } catch (e: HttpException) {
            when {
                e.statusCode == 412 -> settle412(id, note, touched)
                e.statusCode == 404 -> settleDeletedOnServer(id, note, touched)
                // Shared read-only: the server will always say no, so it does not stay queued.
                e.isAuthorizationFailure() -> {
                    logger.w { "The server refuses note ${note.id} (${e.statusCode}): it is read-only" }
                    val remote = runCatching { notesApi.getNote(note.id).toDomain() }.getOrNull()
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

    /**
     * A 412 is not always a conflict: the server invalidates the `etag` on every change, whether ours (two overlapping
     * saves of the SAME note) or someone else's on a field we have not touched. See `resolve412`.
     */
    private suspend fun settle412(id: String, note: NoteEntity, touched: Set<String>?): Boolean {
        val remote = runCatching { notesApi.getNote(note.id).toDomain() }.getOrNull()
        when (val outcome = resolve412(note, remote, touched)) {
            is PreconditionOutcome.AlreadyApplied -> {
                logger.d { "412 on note ${note.id} but the server has ours: not a conflict" }
                noteDao.markUploaded(note, outcome.remote)
                return true
            }
            is PreconditionOutcome.Resend -> try {
                val merged = notesApi.updateTouchedFields(note, touched, outcome.remote.etag).toDomain()
                noteDao.adoptAfterResend(id, merged.toEntity(id), note.localModified)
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
            noteDao.deleteNote(note.id, id)
            logger.w { "Note ${note.id} no longer existed; it only had $touched pending: discarded" }
            return true
        }
        return try {
            val recreated = notesApi.createNote(
                title = note.title,
                content = note.content,
                category = note.category,
                favorite = note.favorite
            ).toDomain()
            UploadedIds.record(UploadedIds.NOTES, note.id, recreated.id)
            noteDao.replacePendingNote(note.id, id, recreated.toEntity(id), note.localModified)
            logger.w { "Note ${note.id} no longer existed on the server; recreated as ${recreated.id}" }
            true
        } catch (e: Exception) {
            logger.e(e) { "Could not recreate note ${note.id} after a 404" }
            false
        }
    }

    /** The edit cannot be saved in that note, now or ever. The text is not thrown away: it goes to a note of its own. */
    private suspend fun settleReadOnly(id: String, note: NoteEntity, remote: Note) {
        val copy = noteDao.settleReadOnly(note.id, id, remote.toEntity(id), copyId = TempIds.next())
        refusedNow += RefusedNoteChange(
            title = note.title,
            kind = if (copy != null) RefusedNoteChange.Kind.EDIT_KEPT_IN_COPY else RefusedNoteChange.Kind.EDIT
        )
        // Now and not with the next upload, which nothing would start.
        copy?.let { pushCreate(id, it, unknownNotes = null) }
    }

    private suspend fun pushDelete(id: String, note: NoteEntity, unknownNotes: MutableList<Note>?): Boolean {
        val serverId = when {
            note.id > 0 -> note.id
            unknownNotes == null -> return false
            // The title too: what is deleted has to be ours for sure.
            else -> unknownNotes.firstOrNull { note.wentOutAs(it) && note.isTitleOf(it) }
                ?.also { unknownNotes.remove(it) }?.id
        }
        try {
            if (serverId != null) notesApi.deleteNote(serverId)
        } catch (e: Exception) {
            val status = (e as? HttpException)?.statusCode
            when {
                // It is already gone.
                status == 404 -> Unit
                note.id > 0 && status in 400..499 && status !in RETRIABLE_CLIENT_ERRORS -> {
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
        noteDao.upsertNote(
            note.copy(
                accountId = id,
                // An edit that was waiting when it was deleted goes on waiting.
                syncStatus = if (note.pendingFields == null) NotesSyncStatus.SYNCED else NotesSyncStatus.PENDING_UPDATE,
                readonly = note.readonly || readOnly
            )
        )
        refusedNow += RefusedNoteChange(note.title, RefusedNoteChange.Kind.DELETE)
    }

    // ==================== Observable state ====================

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        noteDao.observePendingSyncCount(accountId(account))

    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> =
        noteDao.observePendingNoteIds(accountId(account)).map { it.toSet() }

    private companion object {
        /** The name the server gives to a note whose title is taken. */
        val NUMBERED_TITLE = Regex("""(.*) \(\d+\)""")

        /** The session, a timeout, a lock and too many requests: they go away by themselves. */
        val RETRIABLE_CLIENT_ERRORS = setOf(401, 408, 423, 429)
    }
}
