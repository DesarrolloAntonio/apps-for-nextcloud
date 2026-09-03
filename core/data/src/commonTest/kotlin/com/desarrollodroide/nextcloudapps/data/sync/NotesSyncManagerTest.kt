package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNotesApi
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La cola de subida de Notes.
 *
 * Reutiliza los fakes de `NotesRepositoryImplTest` (mismo módulo, `internal`) para no tener dos
 * `NoteDao` de mentira que se vayan separando con el tiempo.
 */
class NotesSyncManagerTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com",
        serverUrl = "https://cloud.test.com",
        username = "alice",
        displayName = "Alice",
        appPassword = "pw"
    )
    private val accountId = "alice@https://cloud.test.com"

    private val api = FakeNotesApi()
    private val dao = FakeNoteDao()
    private val syncManager = NotesSyncManager(api, dao)

    @Test
    fun `una nota borrada en el servidor y editada aqui se RECREA, no se pierde`() = runTest {
        // El caso: alguien borra la nota desde la web mientras tú la editabas en el móvil. El PUT
        // se lleva un 404. Antes la fila se quedaba en PENDING_UPDATE **para siempre** —un
        // pendiente zombi que nunca drenaba, que inflaba el badge y del que nadie avisaba
        // (medido en device el 2026-09-02)—.
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo"))
        api.throwOnUpdate = HttpException(404, "Not found")

        val resultado = syncManager.pushPending(account)

        assertTrue(resultado.isSuccess)
        // La fila vieja se va y aparece la nueva con el id que devolvió el servidor.
        assertNull(dao.stored.firstOrNull { it.id == 7 }, "la fila con el id viejo no debería quedar")
        val recreada = dao.stored.single { it.accountId == accountId }
        assertEquals("lo que escribí yo", recreada.content, "el texto del usuario tiene que sobrevivir")
        assertEquals(NotesSyncStatus.SYNCED, recreada.syncStatus)
    }

    @Test
    fun `si la recreacion tambien falla, el pendiente se queda para reintentar`() = runTest {
        // La pareja negativa: sin esto, «se recrea» pasaría igual con un código que borrase la fila
        // pase lo que pase. Si el servidor no está, lo escrito NO se toca.
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo"))
        api.throwOnUpdate = HttpException(404, "Not found")
        api.throwOnCreate = RuntimeException("sin red")

        syncManager.pushPending(account)

        val sigue = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, sigue.syncStatus)
        assertEquals("lo que escribí yo", sigue.content)
    }

    @Test
    fun `un 404 al BORRAR simplemente termina de borrar aqui`() = runTest {
        // Ya estaba así, pero es el contraste que explica por qué el 404 del update es distinto:
        // al borrar, un 404 significa "ya está hecho"; al actualizar, significa "tu texto se queda
        // sin sitio".
        dao.upsertNote(
            pendiente(id = 9, texto = "da igual").copy(syncStatus = NotesSyncStatus.PENDING_DELETE)
        )
        api.throwOnDelete = HttpException(404, "Not found")

        syncManager.pushPending(account)

        assertTrue(dao.stored.none { it.id == 9 })
    }

    private fun pendiente(id: Int, texto: String) = NoteEntity(
        id = id,
        title = "Nota $id",
        content = texto,
        category = "",
        favorite = false,
        modified = 0,
        readonly = false,
        etag = "e$id",
        accountId = accountId,
        syncStatus = NotesSyncStatus.PENDING_UPDATE,
        baseEtag = "e$id"
    )
}
