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
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sync of Notes offline changes with the server. Same contract as [NewsSyncManager].
 *
 * - **Push**: drain queued create/update/delete mutations. A deferred 412 (the note changed elsewhere) is NOT
 *   propagated — the note is parked in CONFLICT with the server's version stashed for the user to resolve.
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. `tryLock` deduplicates
 * concurrent runs — critical for CREATE, where a double push = a duplicate note.
 */
class NotesSyncManager(
    private val notesApi: NotesApi,
    private val noteDao: NoteDao
) : NotesSyncManagerContract {
    private val logger = Logger.withTag("NotesSyncManager")
    private val pushMutex = Mutex()

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    // ==================== Push ====================

    /**
     * One at a time. Whoever finds another upload running waits for its turn and looks at the queue again: that one
     * started from what there was before, so the text that has just been saved would be left waiting.
     */
    override suspend fun pushPending(account: NextcloudAccount): Result<Int> =
        pushMutex.withLock { pushPendingInternal(account) }

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        val pending = noteDao.getPendingNotes(id)
        if (pending.isEmpty()) {
            return Result.success(0)
        }
        val creates = pending.filter {
            // The one the repository is uploading right now is not ours (see InFlightCreates).
            it.syncStatus == NotesSyncStatus.PENDING_CREATE && !InFlightCreates.isInFlight(InFlightCreates.NOTES, it.id)
        }
        val serverNotes = if (creates.none { it.postAttempted }) emptyList() else try {
            notesApi.getNotes().map { it.toDomain() }
        } catch (e: Exception) {
            logger.w(e) { "Couldn't fetch server notes for create-dedup; posting without adoption" }
            emptyList()
        }
        val localIds = noteDao.getAllNotes(id).map { it.id }.toSet()

        var synced = 0
        pending.forEach { note ->
            currentCoroutineContext().ensureActive()
            // A request that has gone out is finished even if whoever asked for the upload is gone: cut halfway, the
            // server would have the change and the row would not know.
            val uploaded = withContext(NonCancellable) {
                when (note.syncStatus) {
                    NotesSyncStatus.PENDING_CREATE ->
                        note in creates && pushCreate(id, note, serverNotes.filter { it.id !in localIds })
                    NotesSyncStatus.PENDING_UPDATE -> pushUpdate(id, note)
                    NotesSyncStatus.PENDING_DELETE -> pushDelete(id, note)
                    else -> false
                }
            }
            if (uploaded) synced++
        }
        logger.d { "Push complete: $synced notes synced" }
        return Result.success(synced)
    }

    /**
     * A note that never got its real id. If its POST went out and the response got lost, the server may already
     * have it: there is no idempotency key, so it is looked for among [unknownNotes] (the ones the device does
     * not have) before creating another one.
     */
    private suspend fun pushCreate(id: String, note: NoteEntity, unknownNotes: List<Note>): Boolean = try {
        // The twin does not have to match in content: autosave may have changed the draft between the POST
        // whose response got lost and the retry.
        //
        // In Notes the title IS the file name inside its category, and the server renames clashes, so **two
        // notes with the same title and category cannot exist**: one that the server has and we do not know,
        // with our same title, is ours.
        // But only if the POST did go out. A note written offline cannot already be on the server: the one with
        // that title belongs to someone else.
        val twin = if (!note.postAttempted) null else unknownNotes.firstOrNull {
            it.title == note.title && it.category == note.category
        }
        val real = when {
            // Adopted and also old: what the server has is an earlier snapshot of the draft, so the
            // current one is uploaded instead of being discarded.
            twin != null && (twin.content != note.content || twin.favorite != note.favorite) ->
                notesApi.updateNote(
                    id = twin.id,
                    title = note.title,
                    content = note.content,
                    category = note.category,
                    favorite = note.favorite,
                    ifMatch = twin.etag.takeIf { it.isNotBlank() }
                ).toDomain()

            twin != null -> twin

            else -> {
                // Before it goes out: if the response is lost, the next time it has to be looked for.
                noteDao.markPostAttempted(note.id, id, attempted = true)
                notesApi.createNote(
                    title = note.title,
                    content = note.content,
                    category = note.category,
                    favorite = note.favorite
                ).toDomain()
            }
        }
        // First the id: an open editor looks for it as soon as the row changes.
        UploadedIds.record(UploadedIds.NOTES, note.id, real.id)
        noteDao.replacePendingNote(note.id, id, real.toEntity(id), note.localModified)
        true
    } catch (e: Exception) {
        logger.e(e) { "Failed to push created note ${note.id}" }
        if (!note.postAttempted && e.neverReachedTheServer()) {
            noteDao.markPostAttempted(note.id, id, attempted = false)
        }
        false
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
                    if (remote != null) noteDao.markNoteReadonly(note.id, id, remote.content, remote.etag)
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
                noteDao.markNoteReadonly(note.id, id, outcome.remote.content, outcome.remote.etag)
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

    private suspend fun pushDelete(id: String, note: NoteEntity): Boolean {
        try {
            notesApi.deleteNote(note.id)
        } catch (e: Exception) {
            // A 404 means it is already gone.
            if ((e as? HttpException)?.statusCode != 404) {
                logger.e(e) { "Failed to push deleted note ${note.id}" }
                return false
            }
        }
        noteDao.deleteNote(note.id, id)
        return true
    }

    // ==================== Observable state ====================

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        noteDao.observePendingSyncCount(accountId(account))

    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> =
        noteDao.observePendingNoteIds(accountId(account)).map { it.toSet() }
}
