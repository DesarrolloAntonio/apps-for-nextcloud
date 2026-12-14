package com.desarrollodroide.nextcloudapps.data.sync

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

/**
 * Sync of Notes offline changes with the server. Mirrors [NewsSyncManager]'s contract.
 *
 * - **Push**: drain queued create/update/delete mutations. A deferred 412 (the note changed
 *   elsewhere) is NOT propagated — the note is parked in CONFLICT with the server's version
 *   stashed for the user to resolve.
 * - **Pull**: refresh from the server, never overwriting rows with unsynced local changes
 *   (anti-clobber).
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. `tryLock`
 * deduplicates concurrent runs — critical for CREATE, where a double push = a duplicate note.
 */
class NotesSyncManager(
    private val notesApi: NotesApi,
    private val noteDao: NoteDao
) : NotesSyncManagerContract {
    private val logger = Logger.withTag("NotesSyncManager")
    private val syncMutex = Mutex()
    private val pushMutex = Mutex()

    private fun accountId(account: NextcloudAccount): String =
        "${account.username}@${account.serverUrl}"

    // ==================== Push ====================

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        if (!pushMutex.tryLock()) {
            logger.d { "Push already in progress, skipping duplicate" }
            return Result.success(0)
        }
        return try {
            pushPendingInternal(account)
        } finally {
            pushMutex.unlock()
        }
    }

    private suspend fun pushPendingInternal(account: NextcloudAccount): Result<Int> {
        val id = accountId(account)
        val pending = noteDao.getPendingNotes(id)
        if (pending.isEmpty()) {
            return Result.success(0)
        }
        var synced = 0

        // CREATE: temp-id rows that never reached the server. Idempotency: a create
        // that already reached the server before a crash must be ADOPTED, not re-POSTed — notes
        // have no server idempotency key, so a blind re-POST silently duplicates. Adopt a server
        // note matching the natural key (title+content+category) that isn't already a local row.
        val creates = pending.filter {
            // The one the repository is uploading right now is not ours (see InFlightCreates).
            it.syncStatus == NotesSyncStatus.PENDING_CREATE && !InFlightCreates.isInFlight(InFlightCreates.NOTES, it.id)
        }
        if (creates.isNotEmpty()) {
            val serverNotes = try {
                notesApi.getNotes().map { it.toDomain() }
            } catch (e: Exception) {
                logger.w(e) { "Couldn't fetch server notes for create-dedup; posting without adoption" }
                emptyList()
            }
            val localIds = noteDao.getAllNotes(id).map { it.id }.toSet()
            creates.forEach { note ->
                try {
                    // The pair CANNOT require the content to match. Autosave uploads the note every two seconds, so
                    // between the POST whose response was lost and the retry the draft HAS changed: the twin did not
                    // match and it was created again —with the server renaming the copy to "QA_MD (2)"— (measured on
                    // the emulator).
                    //
                    // In Notes the title IS the file name inside its category, and the server renames clashes, so
                    // **two notes with the same title and category cannot exist**: one that the server has and we
                    // do not know, with our same title, is ours.
                    // But only if the POST did go out. A note written offline cannot already be on the server: the
                    // one with that title belongs to someone else, and adopting it uploaded the phone's text on top of
                    // it —the two ended up being one— (measured).
                    val twin = if (!note.postAttempted) null else serverNotes.firstOrNull {
                        it.id !in localIds &&
                            it.title == note.title &&
                            it.category == note.category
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

                        else -> notesApi.createNote(
                            title = note.title,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite
                        ).toDomain()
                    }
                    noteDao.replacePendingNote(note.id, id, real.toEntity(id))
                    synced++
                } catch (e: Exception) {
                    logger.e(e) { "Failed to push created note ${note.id}" }
                }
            }
        }

        // UPDATE: send If-Match: baseEtag so a change made elsewhere is a 412, not a clobber.
        pending.filter { it.syncStatus == NotesSyncStatus.PENDING_UPDATE }.forEach { note ->
            // Only what the user touched (everything, if the row is from an earlier version).
            val touched = NoteFields.parse(note.pendingFields)
            try {
                val server = notesApi.updateTouchedFields(
                    note,
                    touched,
                    ifMatch = note.baseEtag.takeIf { it.isNotBlank() }
                ).toDomain()
                noteDao.markNoteAsSynced(note.id, id, server.etag, server.modified, note.localModified)
                synced++
            } catch (e: HttpException) {
                if (e.statusCode == 412) {
                    // A 412 is not always a conflict: the server invalidates the `etag` on every change, whether ours
                    // (two overlapping saves of the SAME note) or someone else's on a field we have not touched.
                    // See `resolve412`.
                    val remote = try {
                        notesApi.getNote(note.id).toDomain()
                    } catch (_: Exception) {
                        null
                    }
                    when (val outcome = resolve412(note, remote, touched)) {
                        is PreconditionOutcome.AlreadyApplied -> {
                            logger.d { "412 on note ${note.id} but the server has ours: not a conflict" }
                            noteDao.markNoteAsSynced(
                                note.id, id, outcome.remote.etag, outcome.remote.modified, note.localModified
                            )
                            synced++
                        }
                        is PreconditionOutcome.Resend -> try {
                            val merged = notesApi.updateTouchedFields(note, touched, outcome.remote.etag).toDomain()
                            noteDao.adoptAfterResend(id, merged.toEntity(id), note.localModified)
                            logger.d { "412 on note ${note.id} because of another field: resent $touched" }
                            synced++
                        } catch (retryError: Exception) {
                            logger.w(retryError) { "Could not resend note ${note.id}; it stays pending" }
                        }
                        is PreconditionOutcome.ReadOnly -> {
                            // A note shared without write permission answers 412 just like a conflict, and
                            // it ended up in CONFLICT: a phantom conflict whose "Keep mine" can never work.
                            // The server does say it in `readonly`; trying to write is no use (a PUT that
                            // changes nothing returns 200 even with no permission).
                            logger.w { "Note ${note.id} is read-only: the server rejects it (403)" }
                            noteDao.markNoteReadonly(
                                note.id, id, outcome.remote.content, outcome.remote.etag
                            )
                        }
                        is PreconditionOutcome.Conflict -> {
                            logger.w { "Deferred conflict (412) for note ${note.id} — parking as CONFLICT" }
                            noteDao.markNoteConflict(
                                note.id, id, outcome.remote.content, outcome.remote.etag
                            )
                        }
                        PreconditionOutcome.RemoteUnavailable ->
                            logger.w { "412 on note ${note.id} and the server could not be read; it stays pending" }
                    }
                } else if (e.statusCode == 404 && touched != null &&
                    touched.all { it == NoteFields.FAVORITE || it == NoteFields.CATEGORY }
                ) {
                    // There was only a star or a category to upload. Deleting it was deliberate and a mark does not
                    // undo it: it is finished deleting here too.
                    // (`null` = a row from an earlier version, it is not known what was touched: it is
                    // recreated below.)
                    noteDao.deleteNote(note.id, id)
                    logger.w { "Note ${note.id} no longer existed; it only had $touched pending: discarded" }
                    synced++
                } else if (e.statusCode == 404) {
                    // The note is no longer on the server —someone deleted it from elsewhere— but here there is
                    // user text that has **not been uploaded**. This used to leave the row in `PENDING_UPDATE`
                    // forever: a zombie pending that never drained, inflated the badge and that nobody was told about.
                    //
                    // It is created again and the new id is adopted, as in the CREATE branch. Discarding it would
                    // silently lose work, which is exactly what this module has long avoided; and it is also what the
                    // Nextcloud web does, where editing a deleted note writes the file again.
                    try {
                        val recreated = notesApi.createNote(
                            title = note.title,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite
                        ).toDomain()
                        noteDao.replacePendingNote(note.id, id, recreated.toEntity(id))
                        logger.w { "Note ${note.id} no longer existed on the server; recreated as ${recreated.id}" }
                        synced++
                    } catch (retryError: Exception) {
                        logger.e(retryError) { "Could not recreate note ${note.id} after a 404" }
                    }
                } else {
                    logger.e(e) { "Failed to push updated note ${note.id} (${e.statusCode})" }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push updated note ${note.id}" }
            }
        }

        // DELETE: soft-deleted rows. 404 means it's already gone → hard-delete locally anyway.
        pending.filter { it.syncStatus == NotesSyncStatus.PENDING_DELETE }.forEach { note ->
            try {
                notesApi.deleteNote(note.id)
                noteDao.deleteNote(note.id, id)
                synced++
            } catch (e: HttpException) {
                if (e.statusCode == 404) {
                    noteDao.deleteNote(note.id, id)
                    synced++
                } else {
                    logger.e(e) { "Failed to push deleted note ${note.id} (${e.statusCode})" }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to push deleted note ${note.id}" }
            }
        }

        logger.d { "Push complete: $synced notes synced" }
        return Result.success(synced)
    }

    // ==================== Pull ====================

    override suspend fun pullUpdates(account: NextcloudAccount): Result<Unit> {
        val id = accountId(account)
        return try {
            val server = notesApi.getNotes().map { it.toDomain() }
            // Anti-clobber: never overwrite a row with unsynced local changes (PENDING_* / CONFLICT).
            val protected = noteDao.getAllNotes(id)
                .filter { it.syncStatus != NotesSyncStatus.SYNCED }
                .map { it.id }
                .toSet()
            // The `readonly` of the LIST lies —the server returns `false` even on a note shared without
            // write permission; only the detail (`GET /notes/{id}`) gets it right (measured)—. So once we
            // know a note is read-only, the list cannot unmark it: if it did, the app would offer to edit it
            // again and try to save what the server rejects.
            val soloLectura = noteDao.getAllNotes(id).filter { it.readonly }.map { it.id }.toSet()
            val safe = server.filter { it.id !in protected }
                .map { it.toEntity(id) }
                .map { if (it.id in soloLectura) it.copy(readonly = true) else it }
            if (safe.isNotEmpty()) {
                noteDao.upsertNotes(safe)
            }
            logger.d { "Pull complete: ${safe.size} notes upserted (skipped ${server.size - safe.size} with pending changes)" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Pull failed" }
            Result.failure(e)
        }
    }

    // ==================== Full sync ====================

    override suspend fun performFullSync(account: NextcloudAccount): Result<Unit> {
        if (!syncMutex.tryLock()) {
            logger.d { "Sync already in progress, skipping duplicate" }
            return Result.success(Unit)
        }
        return try {
            // Push local changes first (so the server has our state before we pull it back).
            val pushResult = pushPendingInternal(account)
            if (pushResult.isFailure) {
                logger.w { "Push failed, continuing with pull anyway" }
            }
            pullUpdates(account)
        } finally {
            syncMutex.unlock()
        }
    }

    // ==================== Observable state ====================

    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        noteDao.observePendingSyncCount(accountId(account))

    override fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>> =
        noteDao.observePendingNoteIds(accountId(account)).map { it.toSet() }

    override fun observeConflictCount(account: NextcloudAccount): Flow<Int> =
        noteDao.observeConflictCount(accountId(account))


}
