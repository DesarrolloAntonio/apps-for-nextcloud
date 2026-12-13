package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El drenaje de las etiquetas de tarjeta puestas o quitadas sin red (QA-A13-05).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerCardLabelsTest {

    private lateinit var api: FakeCardLabelsDeckApi
    private lateinit var cardRepository: FakeCardLabelsRepository
    private lateinit var syncManager: DeckSyncManager

    private val cuenta = createTestAccount()

    @BeforeTest
    fun setup() {
        api = FakeCardLabelsDeckApi()
        cardRepository = FakeCardLabelsRepository()
        syncManager = DeckSyncManager(
            deckApi = api,
            commentsApi = BaseFakeCommentsApi(),
            boardRepository = BaseFakeBoardRepository(),
            stackRepository = BaseFakeStackRepository(),
            cardRepository = cardRepository,
            commentRepository = BaseFakeCommentRepository()
        )
    }

    @Test
    fun `al volver la red la etiqueta en cola se sube y queda SYNCED`() = runTest {
        cardRepository.enCola += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")

        syncManager.syncPendingOperations(cuenta)

        assertEquals(expected = listOf(10 to 7), actual = api.asignadas)
        assertEquals(expected = listOf(10 to 7), actual = cardRepository.marcadasComoSincronizadas)
    }

    @Test
    fun `y la quitada en cola se borra en el servidor y desaparece de la tabla`() = runTest {
        cardRepository.enColaBorrado += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")

        syncManager.syncPendingOperations(cuenta)

        assertEquals(expected = listOf(10 to 7), actual = api.quitadas)
        assertEquals(expected = listOf(10 to 7), actual = cardRepository.borradas)
    }

    @Test
    fun `un 403 al subirla la retira de la cola en vez de reintentarla para siempre`() = runTest {
        // Tablero compartido sin permiso: la etiqueta no va a entrar nunca. Dejarla en cola sería
        // una petición condenada en CADA sync, y una insignia de «pendiente» que no baja nunca.
        cardRepository.enCola += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")
        api.errorAlAsignar = HttpException(403, "Forbidden")

        syncManager.syncPendingOperations(cuenta)

        assertEquals(expected = listOf(10 to 7), actual = cardRepository.borradas)
        assertTrue(cardRepository.marcadasComoSincronizadas.isEmpty())
    }

    @Test
    fun `un 401 al subirla la deja en cola - es la sesion - no el tablero`() = runTest {
        // QA17-07b-10. Con la app-password revocada, el drenaje tomaba el 401 por un rechazo del
        // tablero y TIRABA la etiqueta puesta sin red, contra lo que promete el diálogo de sesión
        // caducada («Nothing on this device is deleted»). La pareja es el 403 de arriba.
        cardRepository.enCola += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")
        api.errorAlAsignar = HttpException(401, "Unauthorized")

        syncManager.syncPendingOperations(cuenta)

        assertTrue(cardRepository.borradas.isEmpty(), "se queda en cola hasta que se vuelva a entrar")
    }

    @Test
    fun `pero un fallo de red la DEJA en cola`() = runTest {
        // La pareja negativa: si cualquier fallo la retirase, el usuario perdería la etiqueta justo
        // cuando el sync se ejecuta con la red todavía a medias.
        cardRepository.enCola += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")
        api.errorAlAsignar = RuntimeException("Unable to resolve host")

        syncManager.syncPendingOperations(cuenta)

        assertTrue(cardRepository.borradas.isEmpty(), "se queda en cola para el siguiente intento")
        assertTrue(cardRepository.marcadasComoSincronizadas.isEmpty())
    }

    @Test
    fun `un 403 al quitarla la devuelve a SYNCED - que es lo que tiene el servidor`() = runTest {
        cardRepository.enColaBorrado += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")
        api.errorAlQuitar = HttpException(403, "Forbidden")

        syncManager.syncPendingOperations(cuenta)

        assertEquals(expected = listOf(10 to 7), actual = cardRepository.marcadasComoSincronizadas)
        assertTrue(cardRepository.borradas.isEmpty(), "la etiqueta sigue puesta y se vuelve a pintar")
    }

    @Test
    fun `una etiqueta de una tarjeta que aun no existe en el servidor espera`() = runTest {
        // Id negativo = tarjeta creada sin red. Primero tiene que subir ella; mandar la etiqueta
        // contra un id que el servidor no conoce sólo gana un 404.
        cardRepository.enCola += PendingCardLabel(cardId = -3, labelId = 7, cardTitle = "QA", labelTitle = "Urgente")

        syncManager.syncPendingOperations(cuenta)

        assertTrue(api.asignadas.isEmpty())
        assertTrue(cardRepository.borradas.isEmpty())
        assertTrue(cardRepository.marcadasComoSincronizadas.isEmpty())
    }
}

private class FakeCardLabelsRepository : BaseFakeCardRepository() {
    val enCola = mutableListOf<PendingCardLabel>()
    val enColaBorrado = mutableListOf<PendingCardLabel>()
    val marcadasComoSincronizadas = mutableListOf<Pair<Int, Int>>()
    val borradas = mutableListOf<Pair<Int, Int>>()

    override suspend fun getPendingLabelAssignments() = enCola.toList()
    override suspend fun getPendingLabelRemovals() = enColaBorrado.toList()

    override suspend fun markCardLabelAsSynced(cardId: Int, labelId: Int) {
        marcadasComoSincronizadas += cardId to labelId
    }

    override suspend fun deletePendingCardLabel(cardId: Int, labelId: Int) {
        borradas += cardId to labelId
    }
}

private class FakeCardLabelsDeckApi : DeckApi {
    val asignadas = mutableListOf<Pair<Int, Int>>()
    val quitadas = mutableListOf<Pair<Int, Int>>()
    var errorAlAsignar: Throwable? = null
    var errorAlQuitar: Throwable? = null

    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?) =
        BoardsResponse(boards = emptyList(), etag = null)

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        errorAlAsignar?.let { throw it }
        asignadas += cardId to labelId
    }

    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        errorAlQuitar?.let { throw it }
        quitadas += cardId to labelId
    }

    // El resto no se toca en estas rutas.
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int) = throw NotImplementedError()
    override suspend fun undoDeleteBoard(boardId: Int): BoardDTO = throw NotImplementedError()
    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse = throw NotImplementedError()
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()
    override suspend fun getStack(boardId: Int, stackId: Int, ifNoneMatch: String?): StackDTO = throw NotImplementedError()
    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?): CardDTO = throw NotImplementedError()
    override suspend fun updateCard(boardId: Int, stackId: Int, cardId: Int, title: String?, description: String?, type: String?, owner: String?, order: Int?, duedate: String?, archived: Boolean?, done: String?, color: String?, startdate: String?): CardDTO = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): List<CardDTO> = throw NotImplementedError()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO = throw NotImplementedError()
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) = Unit
    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO = throw NotImplementedError()
}
