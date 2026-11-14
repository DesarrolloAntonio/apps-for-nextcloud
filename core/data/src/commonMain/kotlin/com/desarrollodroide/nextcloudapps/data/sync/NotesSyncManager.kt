package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.repository.notes.CamposNota
import com.desarrollodroide.nextcloudapps.data.repository.notes.Desenlace412
import com.desarrollodroide.nextcloudapps.data.repository.notes.desenlace412
import com.desarrollodroide.nextcloudapps.data.repository.notes.subirTocados
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex

/**
 * Sync of Notes offline changes with the server. Mirrors [NewsSyncManager]'s contract.
 *
 * - **Push**: drain queued create/update/delete mutations. A deferred 412 (the note changed
 *   elsewhere) is NOT propagated — the note is parked in CONFLICT with the server's version
 *   stashed for the user to resolve (plan §5).
 * - **Pull**: refresh from the server, never overwriting rows with unsynced local changes
 *   (anti-clobber, plan §5).
 *
 * Owns no coroutine scope; the caller (ViewModel/UseCase) decides when to sync. `tryLock`
 * deduplicates concurrent runs — critical for CREATE, where a double push = a duplicate note.
 */
interface NotesSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>
    suspend fun pullUpdates(account: NextcloudAccount): Result<Unit>
    suspend fun performFullSync(account: NextcloudAccount): Result<Unit>
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>
    fun observePendingNoteIds(account: NextcloudAccount): Flow<Set<Int>>
    fun observeConflictCount(account: NextcloudAccount): Flow<Int>
}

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

        // CREATE: temp-id rows that never reached the server. Idempotency (plan §4/§5): a create
        // that already reached the server before a crash must be ADOPTED, not re-POSTed — notes
        // have no server idempotency key, so a blind re-POST silently duplicates. Adopt a server
        // note matching the natural key (title+content+category) that isn't already a local row.
        val creates = pending.filter {
            // La que el repositorio está subiendo ahora mismo no es nuestra (ver InFlightCreates).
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
                    // QA-A2-07: la pareja NO puede exigir que el contenido coincida. El
                    // autoguardado sube la nota cada dos segundos, así que entre el POST cuya
                    // respuesta se perdió y el reintento el borrador YA ha cambiado: el gemelo no
                    // casaba y se volvía a crear —con el servidor renombrando la copia a
                    // «QA_MD (2)»— (medido en el emulador el 2026-09-12, contra el NAS).
                    //
                    // En Notes el título ES el nombre del fichero dentro de su categoría, y el
                    // servidor renombra los choques, así que **no pueden existir dos notas con el
                    // mismo título y categoría**: una que el servidor tiene y nosotros no conocemos,
                    // con nuestro mismo título, es nuestra.
                    // QA17-07-03: y sólo si el POST llegó a salir. Una nota escrita sin red no puede
                    // estar ya en el servidor: la que tenga ese título es de otro, y adoptarla le
                    // subía encima el texto del móvil —las dos acababan siendo una— (medido).
                    val twin = if (!note.postAttempted) null else serverNotes.firstOrNull {
                        it.id !in localIds &&
                            it.title == note.title &&
                            it.category == note.category
                    }
                    val real = when {
                        // Adoptada y además vieja: lo que el servidor tiene es una foto anterior
                        // del borrador, así que se le sube la actual en vez de descartarla.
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
            // QA17-07b-01: sólo lo que tocó el usuario (todo, si la fila es de una versión anterior).
            val tocados = CamposNota.leer(note.pendingFields)
            try {
                val server = notesApi.subirTocados(
                    note,
                    tocados,
                    ifMatch = note.baseEtag.takeIf { it.isNotBlank() }
                ).toDomain()
                noteDao.markNoteAsSynced(note.id, id, server.etag, server.modified, note.localModified)
                synced++
            } catch (e: HttpException) {
                if (e.statusCode == 412) {
                    // Un 412 no es siempre un conflicto: el servidor invalida el `etag` con cada
                    // cambio, sea nuestro (dos guardados solapados de la MISMA nota) o de otro en un
                    // campo que no hemos tocado. Ver `desenlace412`.
                    val remote = try {
                        notesApi.getNote(note.id).toDomain()
                    } catch (_: Exception) {
                        null
                    }
                    when (val desenlace = desenlace412(note, remote, tocados)) {
                        is Desenlace412.YaEstaba -> {
                            logger.d { "412 en la nota ${note.id} pero el servidor tiene lo nuestro: no es conflicto" }
                            noteDao.markNoteAsSynced(
                                note.id, id, desenlace.remoto.etag, desenlace.remoto.modified, note.localModified
                            )
                            synced++
                        }
                        is Desenlace412.Reenviar -> try {
                            val mezclada = notesApi.subirTocados(note, tocados, desenlace.remoto.etag).toDomain()
                            noteDao.adoptarTrasReenviar(id, mezclada.toEntity(id), note.localModified)
                            logger.d { "412 en la nota ${note.id} por otro campo: reenviado $tocados" }
                            synced++
                        } catch (reintento: Exception) {
                            logger.w(reintento) { "No se pudo reenviar la nota ${note.id}; queda pendiente" }
                        }
                        is Desenlace412.SoloLectura -> {
                            // QA-A2-04: una nota compartida sin permiso de escritura contesta 412
                            // igual que un conflicto, y quedaba en CONFLICT: un conflicto fantasma
                            // cuyo «Keep mine» no puede funcionar nunca. El servidor sí lo dice en
                            // `readonly`; probar a escribir no vale (un PUT que no cambia nada
                            // devuelve 200 aunque no haya permiso).
                            logger.w { "La nota ${note.id} es de sólo lectura: el servidor la rechaza (403)" }
                            noteDao.markNoteReadonly(
                                note.id, id, desenlace.remoto.content, desenlace.remoto.etag
                            )
                        }
                        is Desenlace412.Conflicto -> {
                            logger.w { "Deferred conflict (412) for note ${note.id} — parking as CONFLICT" }
                            noteDao.markNoteConflict(
                                note.id, id, desenlace.remoto.content, desenlace.remoto.etag
                            )
                        }
                        Desenlace412.SinLeer ->
                            logger.w { "412 en la nota ${note.id} sin poder leer el servidor; queda pendiente" }
                    }
                } else if (e.statusCode == 404 && tocados != null &&
                    tocados.all { it == CamposNota.FAVORITA || it == CamposNota.CATEGORIA }
                ) {
                    // F51: sólo había una estrella o una categoría por subir. Borrarla fue a
                    // propósito y una marca no lo deshace: se termina de borrar aquí también.
                    // (`null` = fila de una versión anterior, no se sabe qué tocó: se recrea abajo.)
                    noteDao.deleteNote(note.id, id)
                    logger.w { "La nota ${note.id} ya no existía; sólo tenía $tocados pendiente: descartada" }
                    synced++
                } else if (e.statusCode == 404) {
                    // La nota ya no está en el servidor —alguien la borró desde otro sitio— pero
                    // aquí hay texto del usuario **sin subir**. Antes esto dejaba la fila en
                    // `PENDING_UPDATE` para siempre: un pendiente zombi que nunca drenaba, que
                    // inflaba el badge y del que nadie avisaba (medido el 2026-09-02).
                    //
                    // Se vuelve a crear y se adopta el id nuevo, igual que en la rama CREATE.
                    // Descartarlo sería perder trabajo en silencio, que es justo lo que este
                    // módulo lleva tiempo evitando; y es además lo que hace la web de Nextcloud,
                    // donde editar una nota borrada vuelve a escribir el fichero.
                    try {
                        val recreada = notesApi.createNote(
                            title = note.title,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite
                        ).toDomain()
                        noteDao.replacePendingNote(note.id, id, recreada.toEntity(id))
                        logger.w { "La nota ${note.id} ya no existía en el servidor; recreada como ${recreada.id}" }
                        synced++
                    } catch (reintento: Exception) {
                        logger.e(reintento) { "No se pudo recrear la nota ${note.id} tras un 404" }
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
            // QA-A2-04: el `readonly` del LISTADO miente —el servidor lo devuelve `false` incluso
            // en una nota compartida sin permiso de escritura; sólo el detalle (`GET /notes/{id}`)
            // lo dice bien (medido el 2026-09-12)—. Así que una vez que sabemos que una nota es de
            // sólo lectura, el listado no puede desmarcarla: si lo hiciera, la app volvería a
            // ofrecer editarla y a intentar guardar lo que el servidor rechaza.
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
