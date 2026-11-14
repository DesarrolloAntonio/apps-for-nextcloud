package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNoteDao
import com.desarrollodroide.nextcloudapps.data.repository.notes.FakeNotesApi
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO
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
    fun `F51 - una estrella sobre una nota borrada en el servidor NO la resucita`() = runTest {
        // Campaña 2026-11-13: estrella puesta sin red, la nota se borra desde otro sitio y al
        // drenar el 404 la recreaba (7069 → 7086). Borrar fue a propósito; una marca no lo deshace.
        dao.upsertNote(pendiente(id = 7, texto = "da igual").copy(favorite = true, pendingFields = "favorite"))
        api.throwOnUpdate = HttpException(404, "Not found")

        val resultado = syncManager.pushPending(account)

        assertTrue(resultado.isSuccess)
        assertTrue(dao.stored.none { it.accountId == accountId }, "la nota tiene que irse también de aquí")
    }

    @Test
    fun `F51 - categoria y estrella juntas tampoco resucitan la nota`() = runTest {
        dao.upsertNote(pendiente(id = 7, texto = "da igual").copy(pendingFields = "category,favorite"))
        api.throwOnUpdate = HttpException(404, "Not found")

        syncManager.pushPending(account)

        assertTrue(dao.stored.none { it.accountId == accountId })
    }

    @Test
    fun `F51 pareja negativa - si ademas cambio el texto, se recrea`() = runTest {
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo").copy(pendingFields = "content,favorite"))
        api.throwOnUpdate = HttpException(404, "Not found")

        syncManager.pushPending(account)

        val recreada = dao.stored.single { it.accountId == accountId }
        assertEquals("lo que escribí yo", recreada.content)
        assertEquals(NotesSyncStatus.SYNCED, recreada.syncStatus)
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

    @Test
    fun `una nota compartida sin permiso de escritura se marca de solo lectura, no como conflicto`() = runTest {
        // QA-A2-04. Una nota compartida con permiso de lectura contesta al PUT con el MISMO 412 que
        // un conflicto de verdad, y acababa parada en CONFLICT: una hoja «Keep mine / Keep server»
        // cuyo «Keep mine» no puede funcionar nunca —el servidor va a rechazar el PUT siempre— y que
        // reaparece en cada sync (medido contra el NAS el 2026-09-12).
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo"))
        api.notesToReturn = listOf(dtoRemoto(id = 7, texto = "lo que hay en el servidor", soloLectura = true))
        api.throwOnUpdate = HttpException(412, "Precondition Failed")

        syncManager.pushPending(account)

        val fila = dao.stored.single { it.id == 7 }
        assertTrue(fila.readonly, "la nota tiene que quedar marcada de sólo lectura")
        assertEquals(NotesSyncStatus.SYNCED, fila.syncStatus, "no puede quedarse reintentando ni en CONFLICT")
        assertEquals("lo que hay en el servidor", fila.content, "manda el servidor: aquí no se puede escribir")
        assertNull(fila.conflictRemoteContent, "no es un conflicto: no hay nada que resolver")
    }

    @Test
    fun `un conflicto de verdad sigue parando en CONFLICT`() = runTest {
        // La pareja negativa de la anterior: sin esto, «se marca de sólo lectura» pasaría igual con
        // un código que se tragase TODOS los 412 y dejase al usuario sin saber que perdió su texto.
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo"))
        api.notesToReturn = listOf(dtoRemoto(id = 7, texto = "lo que escribió el otro", soloLectura = false))
        api.throwOnUpdate = HttpException(412, "Precondition Failed")

        syncManager.pushPending(account)

        val fila = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.CONFLICT, fila.syncStatus)
        assertEquals("lo que escribí yo", fila.content, "lo escrito aquí no se toca hasta que el usuario elija")
        assertEquals("lo que escribió el otro", fila.conflictRemoteContent)
        assertTrue(!fila.readonly)
    }

    @Test
    fun `un 412 sin poder leer la version del servidor no se presenta como conflicto`() = runTest {
        // Autopass 2026-10-07 (TESTING_PENDING, Notes: «412 + red cortada no deja "Se…" en
        // conflictos»): si el GET de la nota falla justo después del 412, se aparcaba en CONFLICT
        // con el lado del servidor VACÍO — la bandeja enseñaba un conflicto contra nada, y «Keep
        // theirs» habría dejado la nota en blanco. Sin la versión remota no hay nada que decidir:
        // se queda pendiente y el siguiente drenaje lo resuelve con datos.
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo"))
        api.notesToReturn = emptyList()                       // el GET de la nota falla
        api.throwOnUpdate = HttpException(412, "Precondition Failed")

        syncManager.pushPending(account)

        val fila = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.PENDING_UPDATE, fila.syncStatus)
        assertNull(fila.conflictRemoteContent)
        assertEquals("lo que escribí yo", fila.content)
    }

    @Test
    fun `una categoria cambiada sin red sube aunque otro la marcara favorita`() = runTest {
        // QA17-07b-01. Sin red se cambió la categoría; mientras, alguien marcó la nota favorita desde
        // la web, lo que le cambia el etag. Al drenar, el PUT se llevaba un 412, el contenido del
        // servidor coincidía con el nuestro y eso bastaba para darla por subida: la categoría no se
        // mandaba nunca y el siguiente refresco la devolvía a la vieja, sin aviso (medido en device).
        dao.upsertNote(pendiente(id = 7, texto = "igual").copy(category = "QA_Off", pendingFields = "category"))
        api.notesToReturn = listOf(dtoRemoto(id = 7, texto = "igual", soloLectura = false).copy(favorite = true))
        api.etagVigente = "servidor-7"

        syncManager.pushPending(account)

        val servidor = api.notesToReturn.single()
        assertEquals("QA_Off", servidor.category, "la categoría tiene que llegar al servidor")
        assertEquals(true, servidor.favorite, "y lo que marcó el otro se queda")
        val fila = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.SYNCED, fila.syncStatus)
        assertEquals("QA_Off", fila.category)
        assertEquals(true, fila.favorite)
    }

    @Test
    fun `con los campos apuntados, un conflicto de contenido sigue parando en CONFLICT`() = runTest {
        // La pareja: el reenvío es sólo para lo que no es el texto. Si lo que chocó es el contenido,
        // no se reenvía nada —pisaría lo que escribió el otro— y lo decide el usuario.
        dao.upsertNote(pendiente(id = 7, texto = "lo que escribí yo").copy(pendingFields = "content"))
        api.notesToReturn = listOf(dtoRemoto(id = 7, texto = "lo que escribió el otro", soloLectura = false))
        api.etagVigente = "servidor-7"

        syncManager.pushPending(account)

        assertEquals(1, api.updateCalls.size, "nada de reenviar encima del texto del otro")
        assertEquals("lo que escribió el otro", api.notesToReturn.single().content)
        val fila = dao.stored.single { it.id == 7 }
        assertEquals(NotesSyncStatus.CONFLICT, fila.syncStatus)
        assertEquals("lo que escribí yo", fila.content)
    }

    @Test
    fun `al drenar solo se mandan los campos tocados`() = runTest {
        // Lo mismo que QA17-07-02 en Bookmarks: mandar la fila entera no pisa nada sólo gracias al
        // If-Match; mandar lo tocado es lo que no depende de él.
        dao.upsertNote(pendiente(id = 7, texto = "igual").copy(category = "QA_Off", pendingFields = "category"))
        api.notesToReturn = listOf(dtoRemoto(id = 7, texto = "igual", soloLectura = false))
        api.etagVigente = "e7"

        syncManager.pushPending(account)

        val put = api.updateCalls.single()
        assertEquals("QA_Off", put.category)
        assertNull(put.content)
        assertNull(put.favorite)
        assertNull(put.title)
    }

    @Test
    fun `una nota creada cuya respuesta se perdio se ADOPTA aunque el borrador haya cambiado`() = runTest {
        // QA-A2-07. El POST llegó al servidor pero la respuesta no volvió, así que la fila se quedó
        // con su id temporal. Mientras tanto el autoguardado siguió escribiendo, o sea que el
        // contenido local YA no es el de la copia del servidor. Exigir que coincidiera el contenido
        // hacía que no se reconociera y se creaba otra vez: el servidor renombraba la segunda a
        // «QA_MD (2)» y el usuario acababa con la nota duplicada (medido el 2026-09-12).
        dao.upsertNote(pendiente(id = -7, texto = "v2, ya con el cuerpo").copy(
            title = "QA_MD",
            syncStatus = NotesSyncStatus.PENDING_CREATE
        ))
        api.notesToReturn = listOf(dtoRemoto(id = 5110, texto = "", soloLectura = false).copy(title = "QA_MD"))

        syncManager.pushPending(account)

        assertTrue(api.createdTitles.isEmpty(), "no se puede volver a crear: ya está en el servidor")
        assertNull(dao.stored.firstOrNull { it.id == -7 }, "la fila temporal se sustituye")
        val fila = dao.stored.single { it.accountId == accountId }
        assertEquals(5110, fila.id, "adopta el id que el servidor ya le había dado")
        assertEquals("v2, ya con el cuerpo", fila.content, "y gana lo último que escribió el usuario")
        assertEquals(NotesSyncStatus.SYNCED, fila.syncStatus)
        assertEquals(listOf(5110), api.updateCalls.map { it.id }, "la copia vieja se actualiza")
    }

    @Test
    fun `si el servidor no tiene ninguna nota con ese titulo, se crea de verdad`() = runTest {
        // La pareja negativa: sin esto, «no se duplica» pasaría igual con un código que no crease
        // nunca nada y perdiera en silencio todas las notas escritas sin red.
        dao.upsertNote(pendiente(id = -7, texto = "nota nueva").copy(
            title = "QA_Otra",
            syncStatus = NotesSyncStatus.PENDING_CREATE
        ))
        api.notesToReturn = listOf(dtoRemoto(id = 5110, texto = "", soloLectura = false).copy(title = "QA_MD"))

        syncManager.pushPending(account)

        assertEquals(listOf("QA_Otra"), api.createdTitles)
        assertEquals(NotesSyncStatus.SYNCED, dao.stored.single { it.accountId == accountId }.syncStatus)
    }

    @Test
    fun `una nota escrita sin red no adopta la nota que otro creo con el mismo titulo`() = runTest {
        // QA17-07-03, medido el 2026-09-20: sin red se creó «QA_Gemela» y, mientras, alguien creó otra
        // «QA_Gemela» desde la web. Al volver la red, la adopción por título se quedó con la del
        // servidor y le subió encima el texto del móvil: el de la web se perdió y acabaron siendo una
        // sola nota. Si el POST no llegó a salir, la del servidor no puede ser la nuestra.
        dao.upsertNote(
            pendiente(id = -8, texto = "texto del movil").copy(
                title = "QA_Gemela",
                syncStatus = NotesSyncStatus.PENDING_CREATE,
                postAttempted = false
            )
        )
        api.notesToReturn = listOf(
            dtoRemoto(id = 5176, texto = "texto de la web", soloLectura = false).copy(title = "QA_Gemela")
        )

        syncManager.pushPending(account)

        assertEquals(listOf("QA_Gemela"), api.createdTitles, "hay que crearla: el servidor renombra el choque")
        assertTrue(api.updateCalls.isEmpty(), "y no se toca la nota del otro")
    }

    @Test
    fun `una nota cuyo POST esta saliendo desde el repositorio no se vuelve a subir`() = runTest {
        // InFlightCreates. Compartir a Notes con red: el repositorio inserta la fila temporal y
        // hace su POST; si en ese hueco corre el drenaje (WorkManager al cambiar la red), la subía
        // otra vez y el servidor acababa con «Título» y «Título (2)» (medido el 2026-10-18).
        dao.upsertNote(pendiente(id = -50, texto = "compartido").copy(syncStatus = NotesSyncStatus.PENDING_CREATE))

        InFlightCreates.track(InFlightCreates.NOTES, -50) { syncManager.pushPending(account) }

        assertTrue(api.createdTitles.isEmpty(), "el drenaje no puede POSTear la que ya está saliendo")
        assertEquals(NotesSyncStatus.PENDING_CREATE, dao.stored.single { it.id == -50 }.syncStatus)
    }

    @Test
    fun `sin POST en marcha, la nota pendiente se sube como siempre`() = runTest {
        // La pareja negativa: sin esto, la anterior pasaría con un drenaje que no subiese nada.
        dao.upsertNote(pendiente(id = -50, texto = "compartido").copy(syncStatus = NotesSyncStatus.PENDING_CREATE))

        syncManager.pushPending(account)

        assertEquals(listOf("Nota -50"), api.createdTitles)
        assertTrue(dao.stored.none { it.id == -50 })
    }

    private fun dtoRemoto(id: Int, texto: String, soloLectura: Boolean) = NoteDTO(
        id = id,
        title = "Nota $id",
        content = texto,
        category = "",
        favorite = false,
        readonly = soloLectura,
        etag = "servidor-$id"
    )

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
        baseEtag = "e$id",
        // QA17-07-03: por defecto, el POST sí llegó a salir; es el caso de QA-A2-07.
        postAttempted = true
    )
}
