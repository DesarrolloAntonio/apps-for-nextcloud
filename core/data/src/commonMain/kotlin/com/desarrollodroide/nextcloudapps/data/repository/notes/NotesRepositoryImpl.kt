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
     * C7 fix: cache the GET /notes ETag per account. The API exposes a single
     * global `lastNotesEtag`, so reusing it across accounts sent account A's
     * ETag as account B's If-None-Match → spurious 304 that returned the wrong
     * account's cached notes. Keyed by accountId so each account stays isolated.
     */
    private val notesEtagByAccount = mutableMapOf<String, String?>()

    /**
     * Monotonic, always-negative temporary ids for optimistic creates. Seeded from the clock
     * (distinct across app sessions) and decremented per create (distinct within a session, even
     * for two creates in the same second), kept inside Int range so the `id < 0` "not on the
     * server" sentinel can never overflow into a positive value (the post-2038 `.toInt()` gotcha).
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
     * Olvida el ETag de la LISTA de esta cuenta.
     *
     * QA-A11-01: el ETag de `GET /notes` es un hash del contenido, así que **vuelve a un valor
     * anterior** cuando el servidor vuelve a un estado anterior (medido contra el NAS el
     * 2026-09-12: crear una nota lo cambia y borrarla lo devuelve exactamente al de antes). Si la
     * app ha cambiado la lista por su cuenta —crear, borrar, resolver un conflicto con «Keep
     * both»— y no olvida el ETag viejo, la siguiente carga se lleva un **304** y no refresca ni
     * poda: una nota borrada desde otro dispositivo se quedaba a la vista hasta reiniciar la app.
     * Medido en A11 con el teléfono y la tablet a la vez.
     */
    private fun olvidarEtagDeLista(accountId: String) {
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
            // C5 fix: only send the conditional ETag for the full (uncategorized)
            // query. C7 fix: use this account's ETag, never a global one shared across accounts.
            val conditionalEtag = if (category == null) notesEtagByAccount[id] else null

            val notes = notesApi.getNotes(
                category = category,
                ifNoneMatch = conditionalEtag
            ).map { it.toDomain() }

            // Cache server notes, but never clobber rows with unsynced local changes (anti-clobber).
            try {
                val protected = protectedIds(id)
                noteDao.upsertNotes(notes.filter { it.id !in protected }.map { it.toEntity(id) }.conservandoSoloLectura(id))

                // DATA-8: Notes no podaba NUNCA. Una nota borrada desde la web o desde otro
                // dispositivo se quedaba en Room para siempre: seguía apareciendo en la lista, en
                // la búsqueda y en los contadores de categoría, y solo desaparecía al hacer logout.
                //
                // Solo se poda en la consulta COMPLETA (category == null): una respuesta filtrada
                // por categoría no dice nada sobre las notas de las demás, y usarla para podar
                // borraría casi toda la caché. Tampoco se llega aquí en un 304, que va por su
                // propia rama sin tocar la base.
                if (category == null) {
                    val serverIds = notes.map { it.id }.toHashSet()
                    val stale = noteDao.getSyncedNoteIds(id).filterNot { it in serverIds }
                    if (stale.isNotEmpty()) {
                        noteDao.deleteNotesByIds(id, stale)
                        logger.d { "Podadas ${stale.size} nota(s) que ya no están en el servidor: $stale" }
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
        // La marca va desde ANTES de insertar la fila hasta que tiene su id real: en ese hueco el
        // drenaje de la cola la tomaría por pendiente y la subiría otra vez (ver InFlightCreates).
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
        // QA-A11-01: la lista ya no es la que corresponde al ETag guardado.
        olvidarEtagDeLista(id)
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
            // QA17-07-03: si ni siquiera se llegó al servidor, esta nota NO puede estar allí, así que
            // el drenaje no debe adoptar una con el mismo título: sería la de otro y le pisaría el
            // texto (medido). Con un fallo después de salir —un timeout de respuesta, un 5xx— sí
            // puede haber llegado, y entonces adoptar es lo correcto (QA-A2-07).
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

        // Read-only notes can't be edited (gotcha Notes point 6): don't queue, fail clearly.
        if (existing.readonly) {
            return Result.failure(notaDeSoloLectura())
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
        // QA17-07b-01: se apunta QUÉ cambió el usuario, para saber leer un 412 (ver `CamposNota`).
        val tocados = CamposNota.tocados(existing, title, content, category, favorite)
        val updated = existing.copy(
            title = title ?: existing.title,
            content = content ?: existing.content,
            category = category ?: existing.category,
            favorite = favorite ?: existing.favorite,
            modified = now,
            localModified = now,
            syncStatus = newStatus,
            pendingFields = tocados?.joinToString(",")
        )
        noteDao.upsertNote(updated)

        // Not on the server yet → the create push will carry this content; nothing to update online.
        if (newStatus == NotesSyncStatus.PENDING_CREATE || noteId < 0) {
            return Result.success(updated.toDomain())
        }

        return try {
            // Todo lo pendiente, no sólo lo de ahora: si la fila traía una edición hecha sin red que
            // la cola no había subido aún, mandar sólo el campo nuevo y dar la fila por subida
            // perdía la otra (QA17-07b-02).
            // F14 (QA 2026-11-13): una vez sale el PUT, se termina aunque quien lo pidió se cancele.
            // El autoguardado se cancela al pulsar «guardar»; si el PUT estaba en vuelo se cortaba a
            // medias (CancellationException), la fila se quedaba PENDING_UPDATE y el guardado que
            // venía detrás no veía nada nuevo que mandar: la categoría se quedaba «Pending» más de
            // 30 s hasta que otra sincronización la subía (medido en el emulador).
            val server = withContext(NonCancellable) {
                val enviada = reintentandoSiEstaBloqueada {
                    notesApi.subirTocados(updated, tocados, ifMatch = existing.baseEtag.takeIf { it.isNotBlank() })
                }.toDomain()
                noteDao.markNoteAsSynced(noteId, id, enviada.etag, enviada.modified, updated.localModified)
                enviada
            }
            Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: server)
        } catch (e: HttpException) {
            if (e.statusCode == 412) {
                // Deferred 412: the note changed elsewhere. Don't fail the save — stash the remote
                // version and mark CONFLICT for the user to resolve from the conflict tray.
                logger.w { "Update conflict (412) for note $noteId — marked CONFLICT" }
                if (stashConflict(id, updated, tocados)) {
                    // QA-A13-09: el servidor contesta **412** —no 403— a un PUT sobre una nota
                    // compartida en sólo lectura, y `stashConflict` acaba de revertir la fila. Pero
                    // esto seguía devolviendo ÉXITO: el editor se cerraba y el usuario leía «Note
                    // updated» encima de una edición que el servidor había rechazado y que ya no
                    // existía ni en local. Medido con la cuenta B como destinataria (A11).
                    Result.failure(notaDeSoloLectura())
                } else {
                    Result.success(noteDao.getNoteById(noteId, id)?.toDomain() ?: updated.toDomain())
                }
            } else if (e.isAuthorizationFailure()) {
                // QA-A13-09. Un 403 NO es estar sin red: el servidor ha dicho que no, y en una
                // nota compartida en sólo lectura va a decir que no siempre. Antes caía en el
                // `else` de abajo, o sea: se devolvía ÉXITO, el editor se cerraba, el usuario leía
                // «Note updated» y la fila se quedaba PENDING_UPDATE reintentándose para siempre.
                //
                // La guarda de `existing.readonly` de arriba no lo caza porque **el listado miente**
                // (`GET /notes` da `readonly: false` en una nota que el servidor no deja escribir,
                // medido contra el NAS). Aquí es donde se aprende: se revierte la fila a como
                // estaba y se marca de sólo lectura, así que la pantalla deja de ofrecer Editar.
                // Un 401 NO entra aquí (QA17-07b-10): es la sesión, y la edición espera en la cola.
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
     * Reintenta una escritura que el servidor rechaza con **423 Locked**.
     *
     * En Nextcloud un 423 es un bloqueo **transitorio** del fichero de la nota: alguien —o la
     * propia app, si dos guardados de la misma nota se solapan— lo tiene tomado un instante. No es
     * un error del usuario y no debería llegarle como *«Failed to update note 3413: 423 Locked»*,
     * que es lo que vio el 2026-08-21 al resolver un conflicto.
     *
     * Cuatro intentos con espera creciente (~6 s). Llegué a subirlo a seis (~25 s) creyendo que el
     * bloqueo era del servidor, y era al revés: **lo causaba la propia app** al solapar dos
     * escrituras de la misma nota, así que más reintentos sólo añadían más contienda. Con el
     * cerrojo compartido en `NotesViewModel.resolveConflict` esto pasa a ser lo que debió ser
     * siempre: una red de seguridad para un choque puntual, no el arreglo.
     * Si sigue bloqueado, que suba el error y el llamante decida (en `updateNote` eso significa
     * quedarse en `PENDING_UPDATE` y reintentar luego).
     */
    private suspend fun <T> reintentandoSiEstaBloqueada(
        intentos: Int = 4,
        bloque: suspend () -> T
    ): T {
        var espera = 400L
        repeat(intentos) { intento ->
            try {
                return bloque()
            } catch (e: HttpException) {
                if (e.statusCode != 423 || intento == intentos - 1) throw e
                logger.d { "Nota bloqueada en el servidor (423); reintento en ${espera}ms" }
                delay(espera)
                espera *= 2
            }
        }
        error("inalcanzable")
    }

    /**
     * Un 412 **no** es siempre un conflicto.
     *
     * El servidor de Notes cambia el `etag` en cada PUT y rechaza con 412 cualquiera que llegue con
     * uno viejo (comprobado contra el NAS el 2026-08-21: PUT con el etag anterior → 412). Eso
     * incluye los que se pisa la propia app: dos guardados solapados de la misma nota —el autosave
     * mientras escribes y el guardado al salir, o `updateNote` y el `SyncManager` empujando la
     * misma fila— hacen que el segundo llegue con el etag que el primero acaba de invalidar.
     *
     * El usuario lo vio así (2026-08-21, «Designed for iPad»): crear una nota, editarla, y que
     * saltara *«Sync conflicts»* de una nota que **nadie más había tocado**.
     *
     * Así que antes de parkear nada se mira el contenido del servidor: si es el que acabábamos de
     * mandar, ganó nuestra propia escritura y sólo hay que refrescar el `etag`. Sólo si difiere de
     * verdad hay conflicto que enseñar.
     */
    /**
     * El mismo texto para las tres formas de enterarse: la guarda local, el DELETE que devuelve 403
     * y el PUT que devuelve 412 sobre una nota que resulta ser de sólo lectura. Lo pinta
     * `NotesViewModel.mensajeDeError`, que para lo que no es `HttpException` usa `message` tal cual.
     */
    private fun notaDeSoloLectura() = IllegalStateException(
        "You don't have permission to edit this note — it's shared with you as read-only."
    )

    private suspend fun stashConflict(
        accId: String,
        local: NoteEntity,
        tocados: Set<String>?
    ): Boolean {
        val noteId = local.id
        val remote = try {
            notesApi.getNote(noteId).toDomain()
        } catch (e: Exception) {
            logger.w(e) { "Couldn't fetch remote for conflicted note $noteId" }
            null
        }
        when (val desenlace = desenlace412(local, remote, tocados)) {
            is Desenlace412.YaEstaba -> {
                logger.d { "412 en la nota $noteId pero el servidor tiene lo nuestro: no es conflicto" }
                noteDao.markNoteAsSynced(
                    noteId, accId, desenlace.remoto.etag, desenlace.remoto.modified, local.localModified
                )
            }
            // QA17-07b-01: otro cambió un campo que no es el nuestro (marcarla favorita desde la
            // web, por ejemplo). Lo nuestro se reenvía sobre su etag y lo suyo se queda. Si tampoco
            // sale, la fila sigue PENDING_UPDATE y lo intenta la cola.
            is Desenlace412.Reenviar -> try {
                val mezclada = notesApi.subirTocados(local, tocados, desenlace.remoto.etag).toDomain()
                noteDao.adoptarTrasReenviar(accId, mezclada.toEntity(accId), local.localModified)
            } catch (e: Exception) {
                logger.w(e) { "No se pudo reenviar la nota $noteId; queda pendiente" }
            }
            // QA-A2-04: una nota compartida SIN permiso de escritura responde 412 igual que un
            // conflicto de verdad, y la app la dejaba en CONFLICT: un conflicto fantasma cuyo «Keep
            // mine» no puede funcionar nunca. La respuesta la trae el propio servidor en `readonly`
            // (tarda un poco en reflejarlo tras crear el recurso compartido: al minuto ya venía `true`).
            // Ojo: un `PUT` que no cambia nada devuelve 200 aunque no haya permiso, así que probar a
            // escribir NO sirve para distinguirlo (medido el 2026-09-12).
            is Desenlace412.SoloLectura -> {
                logger.w { "La nota $noteId es de sólo lectura: el servidor no deja escribirla" }
                noteDao.markNoteReadonly(noteId, accId, desenlace.remoto.content, desenlace.remoto.etag)
                return true
            }
            is Desenlace412.Conflicto ->
                noteDao.markNoteConflict(noteId, accId, desenlace.remoto.content, desenlace.remoto.etag)
            // La fila ya está PENDING_UPDATE: la cola lo reintenta y entonces se decide con datos.
            Desenlace412.SinLeer ->
                logger.w { "412 en la nota $noteId sin poder leer el servidor; queda pendiente" }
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

        // QA-A2-06: sin permiso de escritura el servidor contesta 403 al DELETE, y como el borrado
        // es optimista la nota desaparecía de la lista con un «Note deleted» mientras seguía viva
        // en el servidor, con la fila atascada en PENDING_DELETE **para siempre** (badge incluido).
        // Igual que en `updateNote`: no se encola, se dice.
        if (existing.readonly) {
            return Result.failure(notaDeSoloLectura())
        }

        // QA-A11-01: idem — el ETag viejo describe una lista que ya no es la nuestra.
        olvidarEtagDeLista(id)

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
                // QA17-08-02: la red de seguridad de la guarda de QA-A2-06, que no salta cuando la
                // LISTA de la API dice `readonly=false` (quirk del servidor). Un rechazo no es «sin
                // red»: la nota vuelve a la lista y se cuenta, en vez de esconderse y reintentar
                // para siempre contra un servidor que siempre va a decir que no (medido).
                logger.w(e) { "El servidor rechazó el borrado de la nota $noteId (${e.statusCode}); no se encola" }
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

    // region Conflict resolution (F2)

    override fun observeConflicts(account: NextcloudAccount): Flow<List<NoteConflict>> {
        return noteDao.observeConflicts(accountId(account)).map { entities ->
            entities.map { entidad ->
                // El cuerpo remoto se guardó al detectar el 412; la bandeja lo necesita para poder
                // enseñar las dos versiones en vez de pedir que elijas a ciegas.
                NoteConflict(
                    note = entidad.toDomain(),
                    remoteContent = entidad.conflictRemoteContent.orEmpty()
                )
            }
        }
    }

    /** `true` sólo si el servidor contesta 404 a esa nota; cualquier otro fallo se propaga. */
    private suspend fun notaBorradaEnServidor(noteId: Int): Boolean = try {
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
        // QA-A11-01: «Keep both» crea una nota nueva y las otras dos ramas cambian contenido; en
        // todos los casos el ETag guardado deja de describir lo que tenemos.
        olvidarEtagDeLista(id)
        return try {
            // F2 (QA 2026-11-13): la nota en conflicto puede haberse BORRADO en el servidor
            // mientras tanto. Las tres ramas de abajo empiezan pidiéndola, el 404 tumbaba las tres y
            // el conflicto se quedaba para siempre: el aviso no se iba con ningún botón (medido en
            // Android y en iOS). Sin versión remota, «la del servidor» es que no exista, y «la mía»
            // o «las dos» es volver a crearla con lo que tengo.
            if (notaBorradaEnServidor(noteId)) {
                when (resolution) {
                    NoteConflictResolution.KEEP_REMOTE -> noteDao.deleteNote(noteId, id)
                    NoteConflictResolution.KEEP_LOCAL, NoteConflictResolution.KEEP_BOTH -> {
                        val recreada = notesApi.createNote(
                            title = note.title,
                            content = note.content,
                            category = note.category,
                            favorite = note.favorite
                        ).toDomain()
                        noteDao.deleteNote(noteId, id)
                        noteDao.upsertNote(recreada.toEntity(id))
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
                    val server = reintentandoSiEstaBloqueada {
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
                    // DATA-37: esto tiene que poder reintentarse sin duplicar.
                    //
                    // Antes se creaba la copia PRIMERO y luego se leía la versión remota. Si esa
                    // segunda llamada fallaba —red, 500, lo que sea— todo el bloque devolvía error,
                    // el conflicto seguía en la bandeja y el usuario volvía a darle a «quedarme con
                    // las dos»… creando **otra copia**. Con mala conexión se llenaba de
                    // «(conflict)», «(conflict)», «(conflict)».
                    //
                    // Ahora: primero se adopta la versión remota (si falla, no se ha creado nada) y
                    // la creación va la ÚLTIMA, así un fallo intermedio no deja copias sueltas.
                    // Además se comprueba si la copia ya existe, para el caso en que la creación
                    // llegara al servidor pero se perdiera la respuesta.
                    val remote = notesApi.getNote(noteId).toDomain()
                    noteDao.upsertNote(remote.toEntity(id))

                    val copyTitle = note.title + " (conflict)"
                    val alreadyCopied = noteDao.getAllNotes(id).any {
                        it.title == copyTitle && it.content == note.content
                    }
                    if (alreadyCopied) {
                        logger.d { "KEEP_BOTH: la copia de $noteId ya existe, no se duplica" }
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
     * El `readonly` del LISTADO de la API miente: devuelve `false` incluso en una nota compartida
     * sin permiso de escritura, y sólo el detalle (`GET /notes/{id}`) lo dice bien (medido el
     * 2026-09-12). Así que una nota que ya sabemos de sólo lectura no puede volver a marcarse
     * editable por un listado: si lo hiciera, la app ofrecería editarla otra vez y acabaría
     * intentando guardar lo que el servidor rechaza (QA-A2-04).
     */
    private suspend fun List<NoteEntity>.conservandoSoloLectura(accId: String): List<NoteEntity> {
        val soloLectura = noteDao.getAllNotes(accId).filter { it.readonly }.map { it.id }.toSet()
        if (soloLectura.isEmpty()) return this
        return map { if (it.id in soloLectura) it.copy(readonly = true) else it }
    }

}
