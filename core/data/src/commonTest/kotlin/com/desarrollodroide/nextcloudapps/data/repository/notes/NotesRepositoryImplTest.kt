package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.ktor.ConflictException
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NotesSettingsDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.launch
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution

/**
 * Regression suite for the Notes ETag/conflict fixes (C5/C6/C7 from
 * ANALISIS_OPUS_4_8.md) plus the cache-clear coupling (N3 from
 * REPO_AUDIT_2026-06-10.md). First tests of the Notes module (A25).
 */
class NotesRepositoryImplTest {

    private lateinit var fakeApi: FakeNotesApi
    private lateinit var fakeDao: FakeNoteDao
    private lateinit var repository: NotesRepositoryImpl

    private val accountA = NextcloudAccount(
        id = "account-a",
        serverUrl = "https://cloud.test.com",
        username = "alice",
        appPassword = "pass-a",
        displayName = "Alice"
    )
    private val accountAId = "alice@https://cloud.test.com"

    private val accountB = NextcloudAccount(
        id = "account-b",
        serverUrl = "https://other.test.com",
        username = "bob",
        appPassword = "pass-b",
        displayName = "Bob"
    )

    @BeforeTest
    fun setup() {
        fakeApi = FakeNotesApi()
        fakeDao = FakeNoteDao()
        repository = NotesRepositoryImpl(
            notesApi = fakeApi,
            noteDao = fakeDao
        )
    }

    // ==================== getNotes — ETag handling (C5 / C7) ====================

    @Test
    fun getNotes_fullQuery_capturesAndReusesPerAccountEtag() = runTest {
        fakeApi.etagToReturn = "etag-1"
        fakeApi.notesToReturn = listOf(dto(id = 1))

        repository.getNotes(accountA)
        repository.getNotes(accountA)

        assertEquals(2, fakeApi.getNotesCalls.size)
        // First call has nothing cached yet
        assertNull(fakeApi.getNotesCalls[0].ifNoneMatch)
        // Second call must send the ETag captured from the first response
        assertEquals("etag-1", fakeApi.getNotesCalls[1].ifNoneMatch)
    }

    @Test
    fun getNotes_categoryQuery_neverSendsConditionalEtag() = runTest {
        // C5: the cached ETag belongs to the FULL query; sending it on a
        // category request produced a spurious 304 that returned ALL notes.
        fakeApi.etagToReturn = "etag-1"
        fakeApi.notesToReturn = listOf(dto(id = 1, category = "work"))

        repository.getNotes(accountA) // caches etag-1
        repository.getNotes(accountA, category = "work")

        val categoryCall = fakeApi.getNotesCalls[1]
        assertEquals("work", categoryCall.category)
        assertNull(categoryCall.ifNoneMatch)
    }

    @Test
    fun getNotes_categoryQuery_doesNotOverwriteFullQueryEtag() = runTest {
        fakeApi.etagToReturn = "etag-full"
        fakeApi.notesToReturn = listOf(dto(id = 1, category = "work"))
        repository.getNotes(accountA) // caches etag-full

        fakeApi.etagToReturn = "etag-category" // server returns a different etag now
        repository.getNotes(accountA, category = "work")

        repository.getNotes(accountA)
        // The full query must still use the FULL-query etag, not the category one
        assertEquals("etag-full", fakeApi.getNotesCalls[2].ifNoneMatch)
    }

    @Test
    fun getNotes_etagIsIsolatedPerAccount() = runTest {
        // C7: account A's ETag must never be sent as account B's If-None-Match.
        fakeApi.etagToReturn = "etag-alice"
        fakeApi.notesToReturn = listOf(dto(id = 1))

        repository.getNotes(accountA)
        repository.getNotes(accountB)

        assertNull(fakeApi.getNotesCalls[1].ifNoneMatch)

        // And each account keeps its own etag afterwards
        repository.getNotes(accountA)
        assertEquals("etag-alice", fakeApi.getNotesCalls[2].ifNoneMatch)
    }

    @Test
    fun getNotes_304_returnsCachedNotes() = runTest {
        fakeDao.stored.add(entity(id = 1, accountId = accountAId, title = "Cached"))
        fakeApi.throwOnGetNotes = NotModifiedException()

        val result = repository.getNotes(accountA)

        assertTrue(result.isSuccess)
        val notes = result.getOrThrow()
        assertEquals(1, notes.size)
        assertEquals("Cached", notes[0].title)
    }

    @Test
    fun getNotes_304_withCategory_filtersCacheDefensively() = runTest {
        fakeDao.stored.add(entity(id = 1, accountId = accountAId, category = "work"))
        fakeDao.stored.add(entity(id = 2, accountId = accountAId, category = "home"))
        fakeApi.throwOnGetNotes = NotModifiedException()

        val result = repository.getNotes(accountA, category = "work")

        assertTrue(result.isSuccess)
        val notes = result.getOrThrow()
        assertEquals(1, notes.size)
        assertEquals("work", notes[0].category)
    }

    @Test
    fun getNotes_success_cachesNotesForAccount() = runTest {
        fakeApi.notesToReturn = listOf(dto(id = 1), dto(id = 2))

        repository.getNotes(accountA)

        assertEquals(2, fakeDao.stored.size)
        assertTrue(fakeDao.stored.all { it.accountId == accountAId })
    }

    @Test
    fun getNotes_networkError_returnsFailure() = runTest {
        fakeApi.throwOnGetNotes = HttpException(500, "boom")

        val result = repository.getNotes(accountA)

        assertTrue(result.isFailure)
    }

    // ==================== updateNote — If-Match / conflicts (C6) ====================

    @Test
    fun updateNote_sendsIfMatchFromCachedEtag() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "abc123"))

        repository.updateNote(accountA, noteId = 5, title = "New title")

        assertEquals(1, fakeApi.updateCalls.size)
        assertEquals("abc123", fakeApi.updateCalls[0].ifMatch)
    }

    @Test
    fun updateNote_withoutCachedNote_returnsFailure() = runTest {
        // Offline-first: editing a note that isn't in the local SoT can't build an optimistic
        // update, so it fails and never reaches the API.
        val result = repository.updateNote(accountA, noteId = 5, title = "New title")

        assertTrue(result.isFailure)
        assertTrue(fakeApi.updateCalls.isEmpty())
    }

    @Test
    fun updateNote_withBlankCachedEtag_sendsNoIfMatch() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = ""))

        repository.updateNote(accountA, noteId = 5, title = "New title")

        assertNull(fakeApi.updateCalls[0].ifMatch)
    }

    @Test
    fun updateNote_412_marksConflictAndKeepsLocalEdit() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "stale"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")
        // stashConflict fetches the server's current version via getNote.
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "remote-etag"))

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        // Offline-first: the 412 is no longer surfaced — the local edit is kept and parked CONFLICT.
        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.CONFLICT, stored.syncStatus)
        assertEquals("edited", stored.content)                  // local edit preserved
        assertEquals("content 5", stored.conflictRemoteContent) // server version stashed
    }

    @Test
    fun updateNote_otherHttpError_keepsPendingUpdate() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(500, "Server error")

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        // Offline-first: keep the local edit, queue it as PENDING_UPDATE for the next sync.
        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, stored.syncStatus)
        assertEquals("edited", stored.content)
    }

    @Test
    fun `un 412 sobre una nota de solo lectura NO se cuenta como guardada`() = runTest {
        // QA-A13-09. El servidor de Notes contesta **412** —no 403— a un PUT sobre una nota
        // compartida en sólo lectura (medido con la cuenta B como destinataria). `stashConflict` ya
        // revertía la fila y la marcaba readonly, pero esto seguía devolviendo ÉXITO: el editor se
        // cerraba y el usuario leía «Note updated» encima de una edición que el servidor había
        // rechazado y que ya no existía ni en local.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "remote-etag", readonly = true))

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isFailure, "no se puede decir «guardada» de algo que el servidor rechazó")
        val stored = fakeDao.stored.single { it.id == 5 }
        assertTrue(stored.readonly)
        assertEquals(NotesSyncStatus.SYNCED, stored.syncStatus, "no queda nada en cola")
        assertEquals("content 5", stored.content, "gana el servidor")
    }

    @Test
    fun `un 412 de conflicto DE VERDAD sigue siendo un guardado correcto`() = runTest {
        // La pareja negativa: el 412 normal —la nota cambió en otro sitio— no puede empezar a
        // fallar, porque la edición local se conserva y se resuelve desde la bandeja de conflictos.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "stale"))
        fakeApi.throwOnUpdate = HttpException(412, "Precondition Failed")
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "remote-etag", readonly = false))

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isSuccess)
        assertEquals(NotesSyncStatus.CONFLICT, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `un 412 porque otro la marco favorita no se traga el cambio de categoria`() = runTest {
        // QA17-07b-01, camino en línea. El etag de la fila se quedó viejo porque alguien marcó la
        // nota favorita desde la web. El PUT de la categoría se lleva un 412, el contenido del
        // servidor es igual que el nuestro, y eso bastaba para dar la fila por subida: la categoría
        // nunca llegaba y el siguiente refresco la devolvía a la vieja.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "viejo"))
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "fresco").copy(favorite = true))
        fakeApi.etagVigente = "fresco"

        val result = repository.updateNote(accountA, noteId = 5, category = "QA_Nueva")

        assertTrue(result.isSuccess)
        val servidor = fakeApi.notesToReturn.single()
        assertEquals("QA_Nueva", servidor.category, "la categoría tiene que llegar al servidor")
        assertEquals(true, servidor.favorite, "y lo que marcó el otro se queda")
        val fila = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.SYNCED, fila.syncStatus)
        assertEquals("QA_Nueva", fila.category)
        assertEquals(true, fila.favorite, "la fila adopta lo que devolvió el servidor")
    }

    @Test
    fun `un 412 de nuestra propia escritura no reenvia nada`() = runTest {
        // La pareja de la anterior: si el servidor YA tiene lo que mandábamos (dos guardados
        // solapados de la misma nota), no hay nada que reenviar. Sin esto, «reenviar» pasaría igual
        // con un código que repitiese el PUT tras cualquier 412.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "viejo"))
        fakeApi.notesToReturn = listOf(dto(id = 5, category = "QA_Nueva", etag = "fresco"))
        fakeApi.etagVigente = "fresco"

        repository.updateNote(accountA, noteId = 5, category = "QA_Nueva")

        assertEquals(1, fakeApi.updateCalls.size, "sólo el PUT que se llevó el 412")
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `una edicion encolada sin red sube con la siguiente aunque sea de otro campo`() = runTest {
        // QA17-07b-02 (P0). Se escribió texto sin red y la cola no lo había subido aún. Al volver la
        // red el usuario marcó la nota favorita: el PUT llevaba sólo `favorite`, salía bien y la fila
        // se daba por subida, así que el siguiente refresco pisaba el texto con el del servidor.
        fakeDao.stored.add(
            entity(id = 5, accountId = accountAId, etag = "e5", syncStatus = NotesSyncStatus.PENDING_UPDATE)
                .copy(content = "texto escrito sin red", pendingFields = "content")
        )
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "e5"))
        fakeApi.etagVigente = "e5"

        repository.updateNote(accountA, noteId = 5, favorite = true)

        val servidor = fakeApi.notesToReturn.single()
        assertEquals("texto escrito sin red", servidor.content, "el texto de antes tiene que subir")
        assertEquals(true, servidor.favorite)
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `sin nada pendiente, marcar favorita manda solo la favorita`() = runTest {
        // La pareja: el arreglo no puede convertir cada PUT en la fila entera, que es justo lo que
        // pisaba lo que otro hubiera cambiado en la web (la familia de QA17-07-01/02).
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "e5"))
        fakeApi.notesToReturn = listOf(dto(id = 5, etag = "e5"))
        fakeApi.etagVigente = "e5"

        repository.updateNote(accountA, noteId = 5, favorite = true)

        val put = fakeApi.updateCalls.single()
        assertEquals(true, put.favorite)
        assertNull(put.content, "el texto no se ha tocado: no se manda")
        assertNull(put.category)
        assertNull(put.title)
    }

    @Test
    fun `un 401 al guardar NO marca la nota de solo lectura, la deja en cola`() = runTest {
        // QA17-07b-10, medido contra el servidor falso: con la sesión revocada, guardar una nota
        // propia la marcaba de SÓLO LECTURA —para siempre: el listado no puede desmarcarla— y tiraba
        // lo escrito. Un 401 es la sesión, no la nota. La pareja es el test del 403 de abajo.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(401, "Unauthorized")

        val result = repository.updateNote(accountA, noteId = 5, content = "lo que escribo")

        assertTrue(result.isSuccess)
        val fila = fakeDao.stored.single { it.id == 5 }
        assertTrue(!fila.readonly, "la nota es del usuario: no puede quedar de sólo lectura")
        assertEquals("lo que escribo", fila.content, "lo escrito se queda")
        assertEquals(NotesSyncStatus.PENDING_UPDATE, fila.syncStatus, "y sube al volver a entrar")
    }

    @Test
    fun `un 403 al guardar la nota NO se encola, la marca de solo lectura`() = runTest {
        // QA-A13-09, encontrado con la cuenta B como destinataria de un share de sólo lectura.
        // Antes esto caía en la rama de «no hemos podido llegar al servidor»: devolvía ÉXITO, el
        // editor se cerraba, el usuario leía «Note updated» y la fila se quedaba PENDING_UPDATE
        // reintentándose contra un servidor que siempre iba a decir que no.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = HttpException(403, "Forbidden")

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isFailure)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.SYNCED, stored.syncStatus, "no queda nada en cola")
        assertEquals("content 5", stored.content, "la edición rechazada no se queda en local")
        assertTrue(stored.readonly, "y la pantalla ya puede dejar de ofrecer Editar")
    }

    @Test
    fun `pero un fallo de red SIGUE encolando la edición`() = runTest {
        // La pareja negativa: si cualquier fallo revirtiera, se llevaría por delante la cola
        // offline, que es media app. Sólo el rechazo del servidor (401/403) revierte.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))
        fakeApi.throwOnUpdate = RuntimeException("Unable to resolve host")

        val result = repository.updateNote(accountA, noteId = 5, content = "edited")

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 5 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, stored.syncStatus)
        assertEquals("edited", stored.content)
        assertTrue(!stored.readonly, "un fallo de red no dice nada sobre los permisos")
    }

    @Test
    fun updateNote_success_cachesUpdatedNote() = runTest {
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "old"))

        val result = repository.updateNote(accountA, noteId = 5, title = "Edited")

        assertTrue(result.isSuccess)
        val cached = fakeDao.stored.single { it.id == 5 }
        assertEquals("updated-etag", cached.etag)
    }

    // ==================== clearLocalCache (N3) ====================

    @Test
    fun clearLocalCache_clearsDbAndConditionalEtags() = runTest {
        fakeApi.etagToReturn = "etag-1"
        fakeApi.notesToReturn = listOf(dto(id = 1))
        repository.getNotes(accountA) // caches notes + etag

        repository.clearLocalCache()

        assertTrue(fakeDao.stored.isEmpty())
        // The next full fetch must NOT be conditional: a surviving ETag would
        // 304 against an empty cache and show an empty list (N3).
        repository.getNotes(accountA)
        assertNull(fakeApi.getNotesCalls[1].ifNoneMatch)
    }

    // ==================== create / delete / cached reads ====================

    @Test
    fun createNote_cachesCreatedNote() = runTest {
        val result = repository.createNote(
            account = accountA,
            title = "New",
            content = "body",
            category = "work",
            favorite = false
        )

        assertTrue(result.isSuccess)
        val cached = fakeDao.stored.single()
        assertEquals(100, cached.id)
        assertEquals(accountAId, cached.accountId)
    }

    @Test
    fun deleteNote_removesFromServerAndCache() = runTest {
        fakeDao.stored.add(entity(id = 7, accountId = accountAId))

        val result = repository.deleteNote(accountA, noteId = 7)

        assertTrue(result.isSuccess)
        assertTrue(fakeApi.deletedIds.contains(7))
        assertTrue(fakeDao.stored.none { it.id == 7 })
    }

    // ==================== Offline-first writes (F2) ====================

    @Test
    fun createNote_offline_keepsOptimisticPendingCreate() = runTest {
        fakeApi.throwOnCreate = HttpException(503, "offline")

        val result = repository.createNote(accountA, "Draft", "body", "work", false)

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single()
        assertTrue(stored.id < 0)                                       // temporary negative id
        assertEquals(NotesSyncStatus.PENDING_CREATE, stored.syncStatus)
        assertEquals("Draft", stored.title)
    }

    @Test
    fun deleteNote_offline_softDeletesKeepingTheRow() = runTest {
        fakeDao.stored.add(entity(id = 7, accountId = accountAId, etag = "e7"))
        fakeApi.throwOnDelete = HttpException(503, "offline")

        val result = repository.deleteNote(accountA, noteId = 7)

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.PENDING_DELETE, stored.syncStatus) // soft-delete, row survives
    }

    @Test
    fun `un 401 al borrar la nota deja el borrado en cola`() = runTest {
        // QA17-07b-10: con la sesión revocada, el borrado espera; no se deshace como un rechazo.
        fakeDao.stored.add(entity(id = 5, accountId = accountAId, etag = "e"))
        fakeApi.throwOnDelete = HttpException(401, "Unauthorized")

        val result = repository.deleteNote(accountA, noteId = 5)

        assertTrue(result.isSuccess)
        assertEquals(NotesSyncStatus.PENDING_DELETE, fakeDao.stored.single { it.id == 5 }.syncStatus)
    }

    @Test
    fun `un 403 al borrar la nota la devuelve a la lista y lo cuenta`() = runTest {
        // QA17-08-02 (`ABS-34`), medido en el device el 2026-09-20: la nota que otro comparte en sólo
        // lectura desaparecía de la lista y se quedaba PENDING_DELETE para siempre, sin decir nada,
        // mientras en el servidor seguía. La guarda de QA-A2-06 no salta porque la LISTA de la API
        // dice `readonly=false` (quirk del servidor): hace falta la red de seguridad del 403.
        fakeDao.stored.add(entity(id = 7, accountId = accountAId, etag = "e7"))
        fakeApi.throwOnDelete = HttpException(403, "Forbidden")

        val result = repository.deleteNote(accountA, noteId = 7)

        assertTrue(result.isFailure, "el usuario tiene que enterarse de que no se ha borrado")
        val stored = fakeDao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.SYNCED, stored.syncStatus, "y la nota vuelve a verse: sigue existiendo")
    }

    @Test
    fun deleteNote_offlineCreatedNote_hardDeletesLocally() = runTest {
        // A note created offline (negative id) never reached the server → just drop it.
        fakeDao.stored.add(
            entity(id = -123, accountId = accountAId, syncStatus = NotesSyncStatus.PENDING_CREATE)
        )

        val result = repository.deleteNote(accountA, noteId = -123)

        assertTrue(result.isSuccess)
        assertTrue(fakeDao.stored.none { it.id == -123 })
        assertTrue(fakeApi.deletedIds.isEmpty())                        // nothing told to the server
    }

    @Test
    fun updateNote_onPendingCreate_staysPendingCreateAndSkipsApi() = runTest {
        fakeDao.stored.add(
            entity(id = -50, accountId = accountAId, syncStatus = NotesSyncStatus.PENDING_CREATE)
        )

        val result = repository.updateNote(accountA, noteId = -50, title = "Renamed")

        assertTrue(result.isSuccess)
        val stored = fakeDao.stored.single { it.id == -50 }
        assertEquals(NotesSyncStatus.PENDING_CREATE, stored.syncStatus) // still not on the server
        assertEquals("Renamed", stored.title)
        assertTrue(fakeApi.updateCalls.isEmpty())                       // no online update for a temp note
    }

    @Test
    fun updateNote_readonly_failsWithoutQueuing() = runTest {
        fakeDao.stored.add(entity(id = 9, accountId = accountAId).copy(readonly = true))

        val result = repository.updateNote(accountA, noteId = 9, title = "Nope")

        assertTrue(result.isFailure)
        assertTrue(fakeApi.updateCalls.isEmpty())
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 9 }.syncStatus)
    }

    @Test
    fun `borrar una nota de solo lectura no la esconde ni deja un pendiente zombi`() = runTest {
        // QA-A2-06. El borrado es optimista: la fila pasa a PENDING_DELETE y la lista la esconde al
        // instante. Sobre una nota compartida sin permiso de escritura el servidor contesta 403, así
        // que la nota desaparecía de la app con un «Note deleted» mientras seguía viva en el
        // servidor, y la fila se quedaba PENDING_DELETE para siempre inflando el badge de sync
        // (medido en el emulador el 2026-09-12).
        fakeDao.stored.add(entity(id = 9, accountId = accountAId).copy(readonly = true))

        val result = repository.deleteNote(accountA, noteId = 9)

        assertTrue(result.isFailure, "hay que decirlo, no encolarlo")
        val fila = fakeDao.stored.single { it.id == 9 }
        assertEquals(NotesSyncStatus.SYNCED, fila.syncStatus, "la fila no puede quedar en PENDING_DELETE")
        assertTrue(fakeApi.deletedIds.isEmpty(), "ni siquiera se intenta contra el servidor")
    }

    @Test
    fun `borrar una nota normal sigue escondiendola y encolando el borrado`() = runTest {
        // La pareja negativa: sin esto, «no se esconde» pasaría igual con un código que dejase de
        // borrar nada nunca.
        fakeDao.stored.add(entity(id = 9, accountId = accountAId))

        val result = repository.deleteNote(accountA, noteId = 9)

        assertTrue(result.isSuccess)
        assertTrue(fakeDao.stored.none { it.id == 9 }, "el servidor confirmó: la fila se va")
        assertEquals(listOf(9), fakeApi.deletedIds)
    }

    @Test
    fun `tras crear una nota, el siguiente pull NO va condicionado`() = runTest {
        // QA-A11-01. El ETag de la lista es un hash del contenido, así que vuelve a un valor
        // anterior cuando el servidor vuelve a un estado anterior (medido contra el NAS: crear una
        // nota lo cambia y borrarla lo devuelve al de antes). Si la app cambia la lista por su
        // cuenta y sigue mandando el ETag viejo, la carga siguiente se lleva un 304 y **no poda**:
        // una nota borrada desde otro dispositivo se quedaba a la vista hasta reiniciar la app.
        fakeApi.etagToReturn = "etag-1"
        repository.getNotes(accountA)

        repository.createNote(accountA, title = "Nueva", content = "x", category = "", favorite = false)
        repository.getNotes(accountA)

        assertNull(
            fakeApi.getNotesCalls.last().ifNoneMatch,
            "tras crear, la lista se pide entera"
        )
    }

    @Test
    fun `sin tocar nada, el pull sí va condicionado`() = runTest {
        // La pareja negativa: la petición condicional es lo que ahorra la descarga entera, y no se
        // puede perder por el camino.
        fakeApi.etagToReturn = "etag-1"
        repository.getNotes(accountA)

        repository.getNotes(accountA)

        assertEquals("etag-1", fakeApi.getNotesCalls.last().ifNoneMatch)
    }

    @Test
    fun getCachedNotes_returnsOnlyThisAccountsNotes() = runTest {
        fakeDao.stored.add(entity(id = 1, accountId = accountAId, title = "Mine"))
        fakeDao.stored.add(entity(id = 2, accountId = "bob@https://other.test.com", title = "Bob's"))

        val result = repository.getCachedNotes(accountA)

        assertTrue(result.isSuccess)
        val notes = result.getOrThrow()
        assertEquals(1, notes.size)
        assertEquals("Mine", notes[0].title)
    }

    // ==================== Fixtures ====================

    // ==================== DATA-8: poda de notas borradas en el servidor ====================

    @Test
    fun getNotes_prunesSyncedNotesTheServerNoLongerReturns() = runTest {
        // Antes Notes no podaba NUNCA: una nota borrada desde la web o desde otro dispositivo
        // seguía en la lista, en la búsqueda y en los contadores de categoría hasta el logout.
        fakeDao.stored += entity(id = 1, accountId = accountAId)
        fakeDao.stored += entity(id = 2, accountId = accountAId)
        fakeApi.notesToReturn = listOf(dto(id = 1))

        repository.getNotes(accountA)

        assertEquals(listOf(1), fakeDao.stored.filter { it.accountId == accountAId }.map { it.id })
    }

    @Test
    fun getNotes_neverPrunesNotesWithPendingLocalChanges() = runTest {
        fakeDao.stored += entity(id = 1, accountId = accountAId)
        fakeDao.stored += entity(id = 2, accountId = accountAId)
            .copy(syncStatus = NotesSyncStatus.PENDING_UPDATE)
        fakeApi.notesToReturn = emptyList()

        repository.getNotes(accountA)

        assertTrue(
            fakeDao.stored.any { it.id == 2 },
            "se podó una nota con cambios locales sin subir"
        )
    }

    @Test
    fun getNotes_categoryQueryPrunesNothing() = runTest {
        // Una respuesta filtrada por categoría no dice nada de las notas de las demás: usarla
        // para podar borraría casi toda la caché.
        fakeDao.stored += entity(id = 1, accountId = accountAId)
        fakeDao.stored += entity(id = 2, accountId = accountAId)
        fakeApi.notesToReturn = listOf(dto(id = 1, category = "work"))

        repository.getNotes(accountA, category = "work")

        assertEquals(
            2, fakeDao.stored.count { it.accountId == accountAId },
            "una consulta por categoría podó la caché entera"
        )
    }

    // ==================== F14: un PUT en vuelo no se corta ====================

    @Test
    fun updateNote_cancelledWhileThePutIsInFlight_stillMarksTheNoteSynced() = runTest {
        // QA 2026-11-13: el autoguardado se cancela al pulsar «guardar»; con el PUT a medias la nota
        // se quedaba PENDING_UPDATE y nadie la volvía a subir.
        fakeDao.upsertNote(entity(id = 9, accountId = accountAId, etag = "e9"))
        fakeApi.updateGate = kotlinx.coroutines.CompletableDeferred()

        val job = launch { repository.updateNote(accountA, 9, title = null, content = null, category = "QAcat", favorite = null) }
        testScheduler.advanceUntilIdle()
        job.cancel()
        fakeApi.updateGate!!.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(1, fakeApi.updateCalls.size)
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 9 }.syncStatus)
    }

    // ==================== F2: conflicto sobre una nota borrada en el servidor ====================
    // QA 2026-11-13: la nota en conflicto se borró en la web; las tres opciones de la bandeja
    // pedían la versión remota, el 404 las tumbaba y el aviso no se iba nunca (Android e iOS).

    private suspend fun conflictoSobreNotaBorrada() {
        fakeDao.upsertNote(entity(id = 7, accountId = accountAId, title = "QA_Borrada", syncStatus = NotesSyncStatus.CONFLICT))
        fakeApi.notesToReturn = emptyList() // el servidor ya no la tiene
    }

    @Test
    fun resolveConflict_keepRemote_onServerDeletedNote_dropsLocalCopy() = runTest {
        conflictoSobreNotaBorrada()

        val result = repository.resolveConflict(accountA, 7, NoteConflictResolution.KEEP_REMOTE)

        assertTrue(result.isSuccess, "quedarse con la del servidor es quedarse sin nota, no un error")
        assertTrue(fakeDao.stored.none { it.id == 7 })
        assertTrue(fakeApi.createdTitles.isEmpty())
    }

    @Test
    fun resolveConflict_keepLocal_onServerDeletedNote_recreatesIt() = runTest {
        conflictoSobreNotaBorrada()

        val result = repository.resolveConflict(accountA, 7, NoteConflictResolution.KEEP_LOCAL)

        assertTrue(result.isSuccess)
        assertEquals(listOf("QA_Borrada"), fakeApi.createdTitles)
        assertTrue(fakeDao.stored.none { it.id == 7 }, "la fila vieja no puede quedarse en CONFLICT")
        assertEquals(NotesSyncStatus.SYNCED, fakeDao.stored.single { it.id == 100 }.syncStatus)
    }

    @Test
    fun resolveConflict_keepLocal_onLiveNote_doesNotRecreate() = runTest {
        // La pareja negativa: con la nota viva en el servidor no se crea ninguna nueva.
        fakeDao.upsertNote(entity(id = 7, accountId = accountAId, title = "QA_Viva", syncStatus = NotesSyncStatus.CONFLICT))
        fakeApi.notesToReturn = listOf(dto(id = 7))

        val result = repository.resolveConflict(accountA, 7, NoteConflictResolution.KEEP_LOCAL)

        assertTrue(result.isSuccess)
        assertTrue(fakeApi.createdTitles.isEmpty())
        assertTrue(fakeDao.stored.any { it.id == 7 })
    }

    private fun dto(
        id: Int,
        category: String = "",
        etag: String = "e$id",
        readonly: Boolean = false
    ) = NoteDTO(
        id = id,
        title = "Note $id",
        content = "content $id",
        category = category,
        etag = etag,
        readonly = readonly
    )

    private fun entity(
        id: Int,
        accountId: String,
        title: String = "Note $id",
        category: String = "",
        etag: String = "",
        baseEtag: String = etag,
        syncStatus: NotesSyncStatus = NotesSyncStatus.SYNCED
    ) = NoteEntity(
        id = id,
        title = title,
        content = "content $id",
        category = category,
        favorite = false,
        modified = 0,
        readonly = false,
        etag = etag,
        accountId = accountId,
        syncStatus = syncStatus,
        baseEtag = baseEtag
    )
}

// =============================================================================
// Fakes (same hand-rolled style as NewsRepositoryImplTest)
// =============================================================================

internal data class GetNotesCall(val category: String?, val ifNoneMatch: String?)
internal data class UpdateNoteCall(
    val id: Int,
    val ifMatch: String?,
    val content: String? = null,
    val title: String? = null,
    val category: String? = null,
    val favorite: Boolean? = null
)

internal class FakeNotesApi : NotesApi {

    override var lastNotesEtag: String? = null

    var notesToReturn: List<NoteDTO> = emptyList()

    /** ETag the server "returns" on a successful getNotes (captured by the repo). */
    var etagToReturn: String? = null
    var throwOnGetNotes: Exception? = null
    var throwOnUpdate: Exception? = null
    var throwOnCreate: Exception? = null
    var throwOnDelete: Exception? = null
    /** Si se pone, el PUT se queda en vuelo hasta completarla (F14). */
    var updateGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    /**
     * QA17-07b: con esto puesto el fake se porta como el servidor de Notes con los PUT: un `If-Match`
     * distinto del etag vigente es un 412, y uno bueno aplica SÓLO los campos que llegan (el PUT de
     * Notes es parcial) sobre la nota de [notesToReturn] y le cambia el etag.
     */
    var etagVigente: String? = null

    val getNotesCalls = mutableListOf<GetNotesCall>()
    /** Títulos POSTeados, para poder afirmar que NO se creó nada. */
    val createdTitles = mutableListOf<String>()
    val updateCalls = mutableListOf<UpdateNoteCall>()
    val deletedIds = mutableListOf<Int>()

    override suspend fun getNotes(
        category: String?,
        exclude: String,
        pruneBefore: Long?,
        chunkSize: Int?,
        chunkCursor: String?,
        ifNoneMatch: String?
    ): List<NoteDTO> {
        getNotesCalls.add(GetNotesCall(category, ifNoneMatch))
        throwOnGetNotes?.let { throw it }
        lastNotesEtag = etagToReturn
        return if (category != null) notesToReturn.filter { it.category == category } else notesToReturn
    }

    override suspend fun getNote(id: Int, exclude: String): NoteDTO =
        // Como el servidor: una nota que no está es un 404, no una excepción cualquiera.
        notesToReturn.firstOrNull { it.id == id } ?: throw HttpException(404, "Not Found")

    override suspend fun createNote(
        title: String,
        content: String,
        category: String,
        favorite: Boolean
    ): NoteDTO {
        throwOnCreate?.let { throw it }
        createdTitles.add(title)
        return NoteDTO(
            id = 100,
            title = title,
            content = content,
            category = category,
            favorite = favorite,
            etag = "created-etag"
        )
    }

    override suspend fun updateNote(
        id: Int,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?,
        ifMatch: String?
    ): NoteDTO {
        updateCalls.add(UpdateNoteCall(id, ifMatch, content, title, category, favorite))
        throwOnUpdate?.let { throw it }
        updateGate?.let { it.await() }
        etagVigente?.let { vigente ->
            if (ifMatch != null && ifMatch != vigente) throw HttpException(412, "Precondition Failed")
            val actual = notesToReturn.first { it.id == id }
            val nueva = actual.copy(
                title = title ?: actual.title,
                content = content ?: actual.content,
                category = category ?: actual.category,
                favorite = favorite ?: actual.favorite,
                etag = "$vigente+"
            )
            notesToReturn = notesToReturn.map { if (it.id == id) nueva else it }
            etagVigente = nueva.etag
            return nueva
        }
        return NoteDTO(
            id = id,
            title = title ?: "Note $id",
            content = content ?: "content $id",
            category = category ?: "",
            favorite = favorite ?: false,
            etag = "updated-etag"
        )
    }

    override suspend fun deleteNote(id: Int) {
        throwOnDelete?.let { throw it }
        deletedIds.add(id)
    }

    override suspend fun getSettings(): NotesSettingsDTO = NotesSettingsDTO()

    override suspend fun updateSettings(settings: NotesSettingsDTO): NotesSettingsDTO = settings
}


internal class FakeNoteDao : NoteDao {

    val stored = mutableListOf<NoteEntity>()

    /** DATA-8: poda de notas que ya no están en el servidor. */
    override suspend fun getSyncedNoteIds(accountId: String): List<Int> =
        stored.filter { it.accountId == accountId && it.syncStatus == NotesSyncStatus.SYNCED }
            .map { it.id }

    override suspend fun deleteNotesByIds(accountId: String, ids: List<Int>) {
        stored.removeAll { it.accountId == accountId && it.id in ids }
    }

    override fun observeAllNotes(accountId: String): Flow<List<NoteEntity>> =
        flowOf(stored.filter { it.accountId == accountId })

    override suspend fun getAllNotes(accountId: String): List<NoteEntity> =
        stored.filter { it.accountId == accountId }

    override suspend fun getNoteById(noteId: Int, accountId: String): NoteEntity? =
        stored.firstOrNull { it.id == noteId && it.accountId == accountId }

    override suspend fun upsertNotes(notes: List<NoteEntity>) {
        notes.forEach { upsertNote(it) }
    }

    override suspend fun upsertNote(note: NoteEntity) {
        // Mirrors Room's @Upsert keyed on the primary key (id)
        stored.removeAll { it.id == note.id }
        stored.add(note)
    }

    override suspend fun deleteNote(noteId: Int, accountId: String) {
        stored.removeAll { it.id == noteId && it.accountId == accountId }
    }

    override suspend fun deleteAllForAccount(accountId: String) {
        stored.removeAll { it.accountId == accountId }
    }

    override suspend fun deleteAll() {
        stored.clear()
    }

    // ── Offline-first (F2) ──

    override fun observeVisibleNotes(accountId: String): Flow<List<NoteEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus != NotesSyncStatus.PENDING_DELETE })

    override suspend fun getPendingNotes(accountId: String): List<NoteEntity> =
        stored.filter {
            it.accountId == accountId && it.syncStatus in setOf(
                NotesSyncStatus.PENDING_CREATE,
                NotesSyncStatus.PENDING_UPDATE,
                NotesSyncStatus.PENDING_DELETE
            )
        }

    override suspend fun getNotesBySyncStatus(accountId: String, status: NotesSyncStatus): List<NoteEntity> =
        stored.filter { it.accountId == accountId && it.syncStatus == status }

    override fun observePendingSyncCount(accountId: String): Flow<Int> =
        flowOf(getPendingNotesSnapshot(accountId).size)

    override fun observePendingNoteIds(accountId: String): Flow<List<Int>> =
        flowOf(
            getPendingNotesSnapshot(accountId)
                .filter { it.syncStatus != NotesSyncStatus.PENDING_DELETE }
                .map { it.id }
        )

    private fun getPendingNotesSnapshot(accountId: String) =
        stored.filter {
            it.accountId == accountId && it.syncStatus in setOf(
                NotesSyncStatus.PENDING_CREATE,
                NotesSyncStatus.PENDING_UPDATE,
                NotesSyncStatus.PENDING_DELETE
            )
        }

    override fun observeConflicts(accountId: String): Flow<List<NoteEntity>> =
        flowOf(stored.filter { it.accountId == accountId && it.syncStatus == NotesSyncStatus.CONFLICT })

    override fun observeConflictCount(accountId: String): Flow<Int> =
        flowOf(stored.count { it.accountId == accountId && it.syncStatus == NotesSyncStatus.CONFLICT })

    override suspend fun replacePendingNote(tempId: Int, accountId: String, newNote: NoteEntity) {
        deleteNote(tempId, accountId)
        upsertNote(newNote)
    }

    override suspend fun markNoteAsSynced(
        noteId: Int,
        accountId: String,
        etag: String,
        modified: Long,
        pushedLocalModified: Long
    ) {
        val note = stored.firstOrNull { it.id == noteId && it.accountId == accountId } ?: return
        // Guard: a newer offline edit advanced localModified → leave it PENDING for re-push.
        if (note.localModified > pushedLocalModified) return
        upsertNote(
            note.copy(
                syncStatus = NotesSyncStatus.SYNCED,
                etag = etag,
                baseEtag = etag,
                modified = modified,
                localModified = 0,
                pendingFields = null,
                conflictRemoteContent = null,
                conflictRemoteEtag = null
            )
        )
    }

    override suspend fun markNoteConflict(noteId: Int, accountId: String, remoteContent: String?, remoteEtag: String?) {
        val note = stored.firstOrNull { it.id == noteId && it.accountId == accountId } ?: return
        upsertNote(
            note.copy(
                syncStatus = NotesSyncStatus.CONFLICT,
                conflictRemoteContent = remoteContent,
                conflictRemoteEtag = remoteEtag
            )
        )
    }

    override suspend fun markNoteReadonly(noteId: Int, accountId: String, remoteContent: String, remoteEtag: String) {
        val note = stored.firstOrNull { it.id == noteId && it.accountId == accountId } ?: return
        upsertNote(
            note.copy(
                readonly = true,
                content = remoteContent,
                etag = remoteEtag,
                baseEtag = remoteEtag,
                syncStatus = NotesSyncStatus.SYNCED,
                pendingFields = null,
                conflictRemoteContent = null,
                conflictRemoteEtag = null
            )
        )
    }
}
