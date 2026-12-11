package com.desarrollodroide.nextcloudapps.data.repository.deck.card

import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.dao.AclRuleDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AssignedUserDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AttachmentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BoardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CommentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.LabelDao
import com.desarrollodroide.nextcloudapps.data.database.dao.PendingCloneOpDao
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeAssignedUserDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeCardDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.UpdateCardArgs
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeLabelDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakePendingCloneOpDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeStackDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckLabel
import com.desarrollodroide.nextcloudapps.data.database.dao.StackDao
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CardRepositoryImplTest {

    private lateinit var fakeDeckApi: FakeDeckApi
    private lateinit var fakeDatabase: FakeDeckDatabase
    private lateinit var fakeCardDao: FakeCardDao
    private lateinit var fakeLabelDao: FakeLabelDao
    private lateinit var fakeAssignedUserDao: FakeAssignedUserDao
    private lateinit var fakeStackDao: FakeStackDao
    private lateinit var fakePendingCloneOpDao: FakePendingCloneOpDao
    private lateinit var repository: CardRepositoryImpl

    private val testAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        email = "test@test.com",
        appPassword = "pass",
        avatarUrl = null,
        isActive = true
    )

    @BeforeTest
    fun setup() {
        fakeDeckApi = FakeDeckApi()
        // Los DAO salen de la misma base falsa para que compartan store: así las cascadas entre
        // tablas se comportan como en Room y no como mapas sueltos.
        fakeDatabase = FakeDeckDatabase()
        fakeCardDao = fakeDatabase.cardsDao
        fakeLabelDao = fakeDatabase.labelsDao
        fakeAssignedUserDao = fakeDatabase.assignees
        fakeStackDao = fakeDatabase.stacksDao
        fakePendingCloneOpDao = fakeDatabase.cloneOps
        repository = CardRepositoryImpl(
            deckApi = fakeDeckApi,
            database = fakeDatabase
        )
    }

    // ── COMMON-14: las vistas agregadas no enseñan lo que ya se borró ──

    @Test
    fun `Upcoming se entera de una asignacion aunque la tabla de tarjetas no cambie`() = runTest {
        // Autopass 2026-10-07 (pasada iOS, mismo ViewModel en Android): tras «Assign to me» el ⋯ de
        // Upcoming seguía diciendo «Assign to me». `observeVisibleCards` sólo observaba `cards` y
        // leía los asignados de una vez; Room no reemite por un cambio en `assigned_users`.
        val tarjeta = createTestCardEntity(id = 1, stackId = 1, title = "Con fecha")
        fakeCardDao.cards[1] = tarjeta
        // Como Room: el flujo de tarjetas no vuelve a emitir mientras `cards` no cambie.
        fakeCardDao.visibleCardsFlowOverride = kotlinx.coroutines.flow.MutableStateFlow(listOf(tarjeta))
        val emitidas = mutableListOf<List<com.desarrollodroide.nextcloudapps.model.deck.Card>>()
        val recogida = backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            repository.observeVisibleCards().collect { emitidas += it }
        }

        fakeAssignedUserDao.insertAssignedUser(
            AssignedUserEntity(
                id = 10, cardId = 1, participantUid = "yo", participantDisplayName = "yo",
                participantPrimaryKey = "yo"
            )
        )
        testScheduler.advanceUntilIdle()

        assertEquals(
            listOf("yo"),
            emitidas.last().single().assignedUsers.orEmpty().map { it.participant.uid },
            "la lista de Upcoming no se enteró de la asignación"
        )
        recogida.cancel()
    }

    @Test
    fun `COMMON-14 una card pendiente de borrar no sale en las visibles`() = runTest {
        fakeCardDao.cards[1] = createTestCardEntity(id = 1, stackId = 1, title = "Sigue viva")
        fakeCardDao.cards[2] = createTestCardEntity(id = 2, stackId = 1, title = "Borrada sin red")
            .copy(syncStatus = SyncStatus.PENDING_DELETE)

        val visible = repository.getVisibleCards()

        assertEquals(expected = listOf(1), actual = visible.map { it.id })
    }

    @Test
    fun `COMMON-14 pero el drenaje sigue viendolas todas`() = runTest {
        // La pareja negativa: `getAllCards` NO puede filtrar, porque la adopción de gemelos de
        // DATA-20 necesita saber qué ids existen ya en local, incluidos los pendientes de borrar.
        fakeCardDao.cards[1] = createTestCardEntity(id = 1, stackId = 1)
        fakeCardDao.cards[2] = createTestCardEntity(id = 2, stackId = 1)
            .copy(syncStatus = SyncStatus.PENDING_DELETE)

        assertEquals(expected = 2, actual = repository.getAllCards().size)
    }

    // ── 1. createCard_success_callsApiAndSavesLocally ──

    @Test
    fun createCard_success_callsApiAndSavesLocally() = runTest {
        val serverCardDTO = createTestCardDTO(id = 42, title = "Server Card", stackId = 1)
        fakeDeckApi.createCardResult = serverCardDTO

        val request = CreateCardRequest(title = "New Card", description = "desc")
        val result = repository.createCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            request = request
        )

        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = 42, actual = card.id)
        assertEquals(expected = "Server Card", actual = card.title)

        // Verify the synced card is stored in CardDao (optimistic was deleted, server card inserted)
        val storedCard = fakeCardDao.cards[42]
        assertNotNull(storedCard)
        assertEquals(expected = SyncStatus.SYNCED, actual = storedCard.syncStatus)
    }

    @Test
    fun `un 403 al crear la tarjeta no la deja pendiente para siempre`() = runTest {
        // QA-A5-09. El `catch` se tragaba cualquier excepción como «sin red» y devolvía éxito con
        // la tarjeta optimista: en un tablero compartido de sólo lectura la tarjeta se quedaba en
        // pantalla como PENDING_CREATE y la cola la reintentaba en cada sync contra un servidor que
        // siempre iba a decir que no.
        fakeDeckApi.createCardError = HttpException(403, "Forbidden")

        val result = repository.createCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            request = CreateCardRequest(title = "No puedo")
        )

        assertTrue(result.isFailure)
        assertTrue(
            fakeCardDao.cards.values.none { it.title == "No puedo" },
            "la tarjeta optimista se retira: nunca va a existir"
        )
    }

    @Test
    fun `un 403 al borrar la tarjeta no la esconde ni la deja pendiente`() = runTest {
        // QA17-08-01, medido en el device el 2026-09-20: en un tablero compartido de sólo lectura,
        // «Delete card» escondía la tarjeta del móvil, la dejaba PENDING_DELETE para siempre y no
        // decía nada; en el servidor seguía estando. El `catch` daba cualquier fallo por «sin red».
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "De otro")
        fakeDeckApi.deleteCardError = HttpException(403, "Forbidden")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = 5)

        assertTrue(result.isFailure, "el usuario tiene que enterarse de que no se ha borrado")
        assertEquals(
            expected = SyncStatus.SYNCED,
            actual = fakeCardDao.cards[5]!!.syncStatus,
            "y la tarjeta vuelve a verse: sigue existiendo"
        )
    }

    @Test
    fun `borrar una tarjeta creada sin red que aun no ha subido la borra aqui y ya`() = runTest {
        // QA17-07b-07, medido en el device: creada sin red, borrada con red antes de drenar. El
        // DELETE con el id temporal devolvía 403, la regla de QA17-08-01 lo tomaba por un rechazo
        // y la tarjeta se quedaba —y el siguiente drenaje la subía—. La pareja es el test de arriba:
        // un 403 sobre una tarjeta que SÍ existe en el servidor sigue sin borrarla.
        fakeCardDao.cards[-77] = createTestCardEntity(id = -77, stackId = 1, title = "Sin subir")
            .copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeDeckApi.deleteCardError = HttpException(403, "Forbidden")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = -77)

        assertTrue(result.isSuccess, "no hay nada que el servidor pueda rechazar")
        assertNull(fakeCardDao.cards[-77], "y no queda nada que subir")
    }

    @Test
    fun `con red - renombrar una tarjeta que aun no ha subido la guarda para el CREATE`() = runTest {
        // QA17-07b-08, medido en el device: creada sin red y renombrada con red antes de drenar. La
        // llamada con el id temporal volvía con 403, DATA-5 lo tomaba por un rechazo y el cambio se
        // tiraba con «Failed to update card: 403 Forbidden».
        fakeCardDao.cards[-5] = createTestCardEntity(id = -5, stackId = 1, title = "Vieja")
            .copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeDeckApi.rechazaIdsTemporales = true

        val result = repository.updateCard(testAccount, 1, 1, -5, UpdateCardRequest(title = Patch.Set("Nueva")))

        assertTrue(result.isSuccess, "no hay servidor que pueda rechazar una tarjeta que no tiene")
        assertEquals("Nueva", fakeCardDao.cards[-5]!!.title)
        assertEquals(SyncStatus.PENDING_CREATE, fakeCardDao.cards[-5]!!.syncStatus, "la sube el CREATE")
    }

    @Test
    fun `con red - etiquetar una tarjeta que aun no ha subido la deja en cola`() = runTest {
        // QA17-07b-08, lo mismo con las etiquetas. La pareja es `un 403 al poner la etiqueta NO la
        // encola`: sobre una tarjeta que sí existe, el 403 sigue siendo un rechazo.
        fakeCardDao.cards[-5] = createTestCardEntity(id = -5, stackId = 1, title = "Sin subir")
            .copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeDeckApi.rechazaIdsTemporales = true

        val result = repository.assignLabelToCard(testAccount, boardId = 1, stackId = 1, cardId = -5, labelId = 3)

        assertTrue(result.isSuccess)
        assertEquals(SyncStatus.PENDING_CREATE, fakeLabelDao.getCardLabelCrossRef(cardId = -5, labelId = 3)?.syncStatus)
    }

    @Test
    fun `un 401 al borrar la tarjeta deja el borrado en cola`() = runTest {
        // QA17-07b-10: con la sesión revocada, el borrado espera; no se deshace como el 403 de
        // QA17-08-01, que es su pareja.
        fakeCardDao.cards[6] = createTestCardEntity(id = 6, stackId = 1, title = "Mía")
        fakeDeckApi.deleteCardError = HttpException(401, "Unauthorized")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = 6)

        assertTrue(result.isSuccess)
        assertEquals(expected = SyncStatus.PENDING_DELETE, actual = fakeCardDao.cards[6]!!.syncStatus)
    }

    @Test
    fun `sin red - borrar la tarjeta la esconde y la deja en cola`() = runTest {
        // La pareja: sin esto, «no se esconde» pasaría igual con un código que no borrara nunca nada
        // sin conexión, que es justo lo que esta app promete.
        fakeCardDao.cards[6] = createTestCardEntity(id = 6, stackId = 1, title = "Mía")
        fakeDeckApi.deleteCardError = RuntimeException("no network")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = 6)

        assertTrue(result.isSuccess)
        assertEquals(expected = SyncStatus.PENDING_DELETE, actual = fakeCardDao.cards[6]!!.syncStatus)
    }

    // ── QA-A13-05: las etiquetas de tarjeta se encolan sin red ──

    @Test
    fun `poner una etiqueta sin red la deja en cola y a la vista`() = runTest {
        // Antes las etiquetas de tarjeta eran sólo-online: sin red la casilla no cambiaba y el
        // usuario se quedaba con un aviso. Ahora la fila entra como PENDING_CREATE.
        prepararTarjetaConEtiqueta()
        fakeDeckApi.assignLabelError = RuntimeException("Unable to resolve host")

        val resultado = repository.assignLabelToCard(testAccount, boardId = 1, stackId = 1, cardId = 1, labelId = 7)

        assertTrue(resultado.isSuccess)
        assertEquals(
            expected = SyncStatus.PENDING_CREATE,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus
        )
        assertEquals(
            expected = listOf(7),
            actual = fakeLabelDao.getVisibleLabelsForCard(1).map { it.id },
            message = "y se pinta: el usuario la ve puesta"
        )
    }

    @Test
    fun `un 403 al poner la etiqueta NO la encola`() = runTest {
        // La pareja negativa de arriba: en un tablero compartido sin permiso la etiqueta nunca va a
        // entrar, así que encolarla sólo sirve para reintentarla en cada sync para siempre.
        prepararTarjetaConEtiqueta()
        fakeDeckApi.assignLabelError = HttpException(403, "Forbidden")

        val resultado = repository.assignLabelToCard(testAccount, boardId = 1, stackId = 1, cardId = 1, labelId = 7)

        assertTrue(resultado.isFailure)
        assertNull(fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7))
    }

    @Test
    fun `quitar sin red una etiqueta del servidor la deja pendiente de borrar y deja de pintarse`() = runTest {
        prepararTarjetaConEtiqueta(conEtiquetaPuesta = true)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")

        val resultado = repository.removeLabelFromCard(testAccount, boardId = 1, stackId = 1, cardId = 1, labelId = 7)

        assertTrue(resultado.isSuccess)
        assertEquals(
            expected = SyncStatus.PENDING_DELETE,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus,
            message = "la fila SIGUE, que es lo que permite mandar el DELETE cuando vuelva la red"
        )
        assertTrue(
            fakeLabelDao.getVisibleLabelsForCard(1).isEmpty(),
            "pero no se pinta: para el usuario ya está quitada"
        )
    }

    @Test
    fun `quitar sin red una etiqueta que tampoco tiene el servidor no deja nada en cola`() = runTest {
        // La otra pareja negativa: si la puso sin red y se arrepiente antes de sincronizar, el
        // servidor nunca la vio y no hay ningún DELETE que mandar.
        prepararTarjetaConEtiqueta()
        fakeDeckApi.assignLabelError = RuntimeException("Unable to resolve host")
        repository.assignLabelToCard(testAccount, 1, 1, cardId = 1, labelId = 7)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")

        repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        assertNull(fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7))
        assertTrue(repository.getPendingLabelAssignments().isEmpty())
        assertTrue(repository.getPendingLabelRemovals().isEmpty())
    }

    @Test
    fun `volver a poner sin red la que habia quitado la devuelve a SYNCED`() = runTest {
        // Y aquí tampoco hay nada que mandar: el servidor la tiene y la va a seguir teniendo.
        prepararTarjetaConEtiqueta(conEtiquetaPuesta = true)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")
        repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)
        fakeDeckApi.assignLabelError = RuntimeException("Unable to resolve host")

        repository.assignLabelToCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        assertEquals(
            expected = SyncStatus.SYNCED,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus
        )
        assertTrue(repository.getPendingLabelRemovals().isEmpty())
    }

    @Test
    fun `un 403 al quitar la etiqueta la deja como estaba`() = runTest {
        prepararTarjetaConEtiqueta(conEtiquetaPuesta = true)
        fakeDeckApi.removeLabelError = HttpException(403, "Forbidden")

        val resultado = repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        assertTrue(resultado.isFailure)
        assertEquals(
            expected = SyncStatus.SYNCED,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus,
            message = "sigue puesta, que es la verdad del servidor"
        )
    }

    @Test
    fun `refrescar la tarjeta desde el servidor no deshace la etiqueta quitada sin red`() = runTest {
        // El fallo que se comía todo lo demás: `replaceCardLabelRelations` borraba TODAS las filas
        // de la tarjeta y reinsertaba las del servidor, así que el primer refresco del tablero
        // resucitaba la etiqueta que el usuario acababa de quitar.
        prepararTarjetaConEtiqueta(conEtiquetaPuesta = true)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")
        repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        fakeLabelDao.replaceCardLabelRelations(
            cardId = 1,
            labels = listOf(deckLabel(id = 7, boardId = 1)),
            refs = listOf(CardLabelCrossRef(cardId = 1, labelId = 7))
        )

        assertEquals(
            expected = SyncStatus.PENDING_DELETE,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus
        )
    }

    @Test
    fun `refrescar la tarjeta SI poda las etiquetas que el servidor ya no tiene`() = runTest {
        // La pareja negativa de la anterior: conservar lo pendiente no puede convertirse en no
        // podar nada, o una etiqueta quitada desde la web se quedaría aquí para siempre.
        prepararTarjetaConEtiqueta(conEtiquetaPuesta = true)

        fakeLabelDao.replaceCardLabelRelations(cardId = 1, labels = emptyList(), refs = emptyList())

        assertNull(fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7))
    }

    /** Tarjeta 1 en la lista 1 del tablero 1, con la etiqueta 7 existiendo en el tablero. */
    private fun prepararTarjetaConEtiqueta(conEtiquetaPuesta: Boolean = false) {
        fakeCardDao.cards[1] = createTestCardEntity(id = 1, stackId = 1, title = "QA")
        fakeDatabase.store.labels[7] = deckLabel(id = 7, boardId = 1, title = "Urgente")
        if (conEtiquetaPuesta) {
            fakeDatabase.store.cardLabels.add(CardLabelCrossRef(cardId = 1, labelId = 7))
        }
    }

    // ── 2. createCard_apiFailure_returnsError ──

    @Test
    fun createCard_apiFailure_returnsOptimisticCard() = runTest {
        fakeDeckApi.createCardResult = null // Will throw

        val request = CreateCardRequest(title = "Offline Card")
        val result = repository.createCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            request = request
        )

        // createCard returns success even on API failure (optimistic card)
        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = "Offline Card", actual = card.title)
        assertTrue(card.id < 0) // Optimistic cards have negative IDs

        // Verify the optimistic card is stored with PENDING_CREATE status
        val pendingCards = fakeCardDao.cards.values.filter { it.syncStatus == SyncStatus.PENDING_CREATE }
        assertEquals(expected = 1, actual = pendingCards.size)
    }

    // ── Offline copy-card-to-board (PENDING_CLONE) ──

    @Test
    fun cloneCard_online_reconcilesPlaceholderWithServerClone() = runTest {
        // Source card lives in the local SoT (no due date → no extra updateCard round-trip).
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
        // FakeDeckApi.cloneCard reuses createCardResult for its return value.
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        assertTrue(result.isSuccess)
        assertEquals(expected = 100, actual = result.getOrNull()?.id)
        // Placeholder reconciled into the real server card as SYNCED; no PENDING_CLONE remains.
        assertEquals(expected = SyncStatus.SYNCED, actual = fakeCardDao.cards[100]?.syncStatus)
        assertTrue(fakeCardDao.cards.values.none { it.syncStatus == SyncStatus.PENDING_CLONE })
        // Bridge row consumed.
        assertEquals(expected = 0, actual = fakePendingCloneOpDao.ops.size)
    }

    @Test
    fun cloneCard_offline_keepsOptimisticPlaceholderAndBridgeRow() = runTest {
        // Source has a due date the server clone would drop — the optimistic copy must keep it.
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(duedate = "2026-07-01T00:00:00+00:00")
        fakeDeckApi.createCardResult = null // clone API throws → offline

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        // Optimistic success even offline.
        assertTrue(result.isSuccess)
        val placeholder = result.getOrNull()
        assertNotNull(placeholder)
        assertTrue(placeholder.id < 0)                       // temporary negative id
        assertEquals(expected = 2, actual = placeholder.stackId)
        assertEquals(expected = "Original", actual = placeholder.title)
        assertEquals(expected = "2026-07-01T00:00:00+00:00", actual = placeholder.duedate)

        // Persisted as PENDING_CLONE with a matching bridge row carrying source + restore date.
        val pending = fakeCardDao.cards.values.filter { it.syncStatus == SyncStatus.PENDING_CLONE }
        assertEquals(expected = 1, actual = pending.size)
        assertEquals(expected = 1, actual = fakePendingCloneOpDao.ops.size)
        val op = fakePendingCloneOpDao.ops.first()
        assertEquals(expected = 5, actual = op.sourceCardId)
        assertEquals(expected = 2, actual = op.targetStackId)
        assertEquals(expected = "2026-07-01T00:00:00+00:00", actual = op.restoreDuedate)
    }

    @Test
    fun `una asignacion hecha sin red a una tarjeta creada sin red la sigue al subir`() = runTest {
        // QA17-07b-09, medido en el device: creada sin red, «Assign to me» sin red; al drenar, la
        // tarjeta llegaba al servidor sin asignar. La fila de la asignación colgaba del id temporal con
        // CASCADE, igual que las etiquetas antes de QA17-07-04.
        fakeCardDao.cards[-7] = createTestCardEntity(id = -7, stackId = 1, title = "QA_CardOff")
        fakeAssignedUserDao.insertAssignedUser(
            AssignedUserEntity(
                id = -70, cardId = -7, participantUid = "yo", participantDisplayName = "yo",
                participantPrimaryKey = "yo", syncStatus = SyncStatus.PENDING_CREATE
            )
        )

        repository.replacePendingCard(
            oldId = -7,
            newCard = createTestCardEntity(id = 995, stackId = 1, title = "QA_CardOff").toDomain()
        )

        assertEquals(
            listOf("yo"),
            fakeAssignedUserDao.getAssignedUsersForCard(995).map { it.participantUid },
            "la asignación hecha sin red tiene que seguir a la tarjeta"
        )
        assertTrue(fakeAssignedUserDao.getAssignedUsersForCard(-7).isEmpty())
    }

    @Test
    fun replacePendingCard_repointsOfflineLabelsToRealId() = runTest {
        // QA17-07-04, medido en el device el 2026-09-20: tarjeta creada sin red y etiquetada sin red.
        // Al subir la tarjeta, su fila temporal se borra y el `onDelete = CASCADE` se llevaba por
        // delante las relaciones con las etiquetas: la etiqueta desaparecía del móvil y nunca llegaba
        // al servidor. Los comentarios ya se re-apuntaban (DATA-19); las etiquetas, no.
        fakeCardDao.cards[-7] = createTestCardEntity(id = -7, stackId = 1, title = "QA_CardOff")
        fakeLabelDao.insertCardLabelCrossRef(
            CardLabelCrossRef(cardId = -7, labelId = 1154, syncStatus = SyncStatus.PENDING_CREATE)
        )

        repository.replacePendingCard(
            oldId = -7,
            newCard = createTestCardEntity(id = 995, stackId = 1, title = "QA_CardOff").toDomain()
        )

        assertEquals(
            expected = setOf(1154),
            actual = fakeLabelDao.crossRefState[995].orEmpty(),
            "la etiqueta puesta sin red tiene que seguir a la tarjeta"
        )
        assertEquals(
            expected = emptySet(),
            actual = fakeLabelDao.crossRefState[-7].orEmpty(),
            "y no quedarse colgando del id temporal"
        )
    }

    @Test
    fun replacePendingCard_repointsPendingCloneSourceToRealId() = runTest {
        // A clone queued against a source card that was itself created offline (negative id).
        fakePendingCloneOpDao.insert(
            PendingCloneOpEntity(
                tempCardId = -10, sourceCardId = -7,
                targetBoardId = 9, targetStackId = 2, restoreDuedate = null
            )
        )

        // The source create reconciles: -7 → 70. The bridge row must follow.
        repository.replacePendingCard(
            oldId = -7,
            newCard = createTestCardEntity(id = 70, stackId = 1).toDomain()
        )

        assertEquals(expected = 70, actual = fakePendingCloneOpDao.ops.first().sourceCardId)
    }

    @Test
    fun cloneCard_online_withDuedate_preservesLabelsFromClone() = runTest {
        // Target stack must resolve to a board (saving the clone's labels needs getBoardIdForStack).
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        // Source has a due date → the due-date restore (updateCard) path runs.
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(duedate = "2026-07-01T00:00:00+00:00")
        // The clone endpoint resolves labels: the server clone (id 100) comes back WITH a label.
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
            .copy(labels = listOf(LabelDTO(id = 77, title = "Acción necesaria", color = "FF0000")))
        // The updateCard endpoint returns a BARE card with no resolved labels (real server shape).
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        assertTrue(result.isSuccess)
        // Regression guard: the label saved from the clone response must survive the due-date
        // restore (the bare updateCard response must NOT wipe the copied card's labels).
        assertTrue(
            fakeLabelDao.crossRefState[100]?.contains(77) == true,
            "Copied card lost its label after the due-date restore"
        )
    }

    @Test
    fun `DATA-4 copiar una tarjeta conserva su color y su fecha de inicio`() = runTest {
        // Autopass 2026-10-07, medido contra el NAS: el clon de Deck no copia `color` ni
        // `startdate`, y la restauración sólo reponía la fecha de vencimiento (con el color y el
        // inicio del CLON, o sea vacíos). La copia llegaba sin color ni fecha de inicio.
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(color = "ff7f50", startdate = "2026-10-08T09:00:00+00:00")
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        val result = repository.cloneCard(account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertTrue(result.isSuccess)
        val put = assertNotNull(fakeDeckApi.lastUpdateCardArgs, "la copia no repuso nada en el servidor")
        assertEquals("ff7f50", put.color)
        assertEquals("2026-10-08T09:00:00+00:00", put.startdate)
        assertEquals("ff7f50", fakeCardDao.cards[100]?.color)
    }

    @Test
    fun `DATA-4 copiar una tarjeta sin color ni fechas no hace un PUT de mas`() = runTest {
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        repository.cloneCard(account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertNull(fakeDeckApi.lastUpdateCardArgs)
    }

    // ── 3. updateCard_success_callsApiAndUpdatesLocal ──

    @Test
    fun updateCard_success_callsApiAndUpdatesLocal() = runTest {
        val updatedDTO = createTestCardDTO(id = 10, title = "Updated Title", stackId = 1)
        fakeDeckApi.updateCardResult = updatedDTO
        // updateCard now merges the patch onto the cached card (CARD-PUT-001), so it must exist.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")

        val request = UpdateCardRequest(title = Patch.Set("Updated Title"))
        val result = repository.updateCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 10,
            request = request
        )

        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = "Updated Title", actual = card.title)

        // Verify card was updated in CardDao
        val storedCard = fakeCardDao.updatedCards.find { it.id == 10 }
        assertNotNull(storedCard)
    }

    // ── 3b. CARD-PUT-001: a partial update must not wipe untouched fields ──
    //
    // Deck's card PUT is a FULL REPLACE: title/stackId/type/order/duedate/startdate/color/
    // description are applied unconditionally, and `done` is nulled when absent. Only `deletedAt`
    // and `archived` are guarded. So the repository has to send the cached card's full state.

    /** A cached card with every wipeable field populated. */
    private fun seedRichCard(id: Int = 10) {
        fakeCardDao.cards[id] = createTestCardEntity(id = id, stackId = 1, title = "Original", order = 7)
            .copy(
                duedate = "2026-01-01T00:00:00+00:00",
                done = "2026-02-02T00:00:00+00:00",
                color = "CC317C",
                startdate = "2025-12-25T00:00:00+00:00"
            )
    }

    @Test
    fun updateCard_titleOnly_keepsTheDescriptionSomeoneElseSavedMeanwhile() = runTest {
        // QA17-03-01: la web cambió la descripción; la app, con la copia vieja, cambia sólo el título.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")
            .copy(description = "vieja, la de la copia local")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
            .copy(description = "escrita en la web hace un momento")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Nuevo", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(title = Patch.Set("Nuevo")))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("Nuevo", sent.title)
        assertEquals("escrita en la web hace un momento", sent.description)
    }

    @Test
    fun updateCard_descriptionPatch_winsOverTheServerCopy() = runTest {
        // La pareja: lo que el usuario sí ha cambiado es lo que se manda, aunque el servidor tenga otra cosa.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
            .copy(description = "la del servidor")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(description = Patch.Set("la del usuario")))

        assertEquals("la del usuario", assertNotNull(fakeDeckApi.lastUpdateCardArgs).description)
    }

    @Test
    fun `un titulo cambiado sin red sube al marcar la tarjeta hecha en linea`() = runTest {
        // QA17-07b-04 (P0, medido en el device). Sin red se cambió el título; al volver la red, antes
        // de drenar, se marcó hecha. La base del merge era la copia del servidor y sólo se le ponía
        // encima lo de ahora (`done`): se mandaba el título del servidor y se perdía el nuestro.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Titulo sin red")
            .copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = "title")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Titulo sin red", stackId = 1)

        repository.updateCard(
            testAccount, 1, 1, 10, UpdateCardRequest(done = Patch.Set("2026-09-21T10:00:00+00:00"))
        )

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("Titulo sin red", sent.title, "lo pendiente de antes tiene que subir")
        assertEquals("2026-09-21T10:00:00+00:00", sent.done)
    }

    @Test
    fun `con algo pendiente - lo que no se toco sigue viniendo del servidor`() = runTest {
        // La pareja: poner lo pendiente encima no puede volver a mandar la copia local entera, que es
        // lo que pisaba lo escrito en la web (QA17-03-01).
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Titulo sin red")
            .copy(
                description = "vieja, la de la copia local",
                syncStatus = SyncStatus.PENDING_UPDATE,
                pendingFields = "title"
            )
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
            .copy(description = "escrita en la web")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Titulo sin red", stackId = 1)

        repository.updateCard(
            testAccount, 1, 1, 10, UpdateCardRequest(done = Patch.Set("2026-09-21T10:00:00+00:00"))
        )

        assertEquals("escrita en la web", assertNotNull(fakeDeckApi.lastUpdateCardArgs).description)
    }

    @Test
    fun updateCard_titleOnlyPatch_sendsCachedDuedateDoneColorOrderStartdate() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "New", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(title = Patch.Set("New")))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("New", sent.title)
        assertEquals("2026-01-01T00:00:00+00:00", sent.duedate)  // else the server clears the due date
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)     // else the server un-marks it done
        assertEquals("CC317C", sent.color)                       // else the server clears the colour
        assertEquals("2025-12-25T00:00:00+00:00", sent.startdate)
        assertEquals(7, sent.order)                              // else the server resets order to 0
        assertEquals(null, sent.archived)                        // guarded: never auto-filled
    }

    @Test
    fun updateCard_clearDueDate_sendsNullDuedateButKeepsDoneAndColor() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        // Patch.Set(null) means "clear it" — distinct from Unchanged, which means "preserve it".
        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(duedate = Patch.Set(null)))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals(null, sent.duedate)
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)
        assertEquals("CC317C", sent.color)
        assertEquals("Original", sent.title)
    }

    @Test
    fun updateCard_clearColor_sendsNullColorButKeepsDoneDuedateAndOrder() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        // The "no colour" swatch: Patch.Set(null) removes the colour, whereas Unchanged would
        // preserve it. Everything untouched must still travel, or the server resets it.
        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(color = Patch.Set(null)))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals(null, sent.color)
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)
        assertEquals("2026-01-01T00:00:00+00:00", sent.duedate)
        assertEquals("2025-12-25T00:00:00+00:00", sent.startdate)
        assertEquals(7, sent.order)
    }

    @Test
    fun updateCard_archivePatch_sendsArchivedTrueAndPreservesEverythingElse() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(archived = Patch.Set(true)))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals(true, sent.archived)
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)
        assertEquals("CC317C", sent.color)
        assertEquals(7, sent.order)
    }

    @Test
    fun updateCard_cardNotCached_failsInsteadOfSendingAPartialWipe() = runTest {
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 99, title = "X", stackId = 1)

        val result = repository.updateCard(testAccount, 1, 1, 99, UpdateCardRequest(title = Patch.Set("X")))

        assertTrue(result.isFailure)
        assertEquals(null, fakeDeckApi.lastUpdateCardArgs) // must never reach the wire
    }

    // ── 4. deleteCard_success_callsApiAndDeletesLocal ──

    @Test
    fun deleteCard_success_callsApiAndDeletesLocal() = runTest {
        // Pre-populate a card in the DAO
        val existingCard = createTestCardEntity(id = 5, stackId = 1)
        fakeCardDao.cards[5] = existingCard
        fakeDeckApi.deleteCardSuccess = true

        val result = repository.deleteCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 5
        )

        assertTrue(result.isSuccess)
        // Card should have been deleted from the DAO
        assertTrue(fakeCardDao.deletedCardIds.contains(5))
    }

    // ── 5. getCard_success_returnsCard ──

    @Test
    fun getCard_success_returnsCard() = runTest {
        val cardDTO = createTestCardDTO(id = 7, title = "Fetched Card", stackId = 1)
        fakeDeckApi.getCardResult = cardDTO

        val result = repository.getCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 7
        )

        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = 7, actual = card.id)
        assertEquals(expected = "Fetched Card", actual = card.title)
    }

    // ── 6. getCard_apiFailure_returnsError ──

    @Test
    fun getCard_apiFailure_returnsError() = runTest {
        fakeDeckApi.getCardResult = null // Will throw

        val result = repository.getCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 7
        )

        assertTrue(result.isFailure)
    }

    // ── 7. assignUserToCard_success_returnsAssignedUser ──

    @Test
    fun assignUserToCard_success_returnsAssignedUser() = runTest {
        val assignedUserDTO = AssignedUserDTO(
            id = 100,
            participant = OwnerDTO(
                primaryKey = "john",
                uid = "john",
                displayname = "John Doe",
                type = 0
            ),
            cardId = 10
        )
        fakeDeckApi.assignUserResult = assignedUserDTO

        val result = repository.assignUserToCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 10,
            userId = "john"
        )

        assertTrue(result.isSuccess)
        val user = result.getOrNull()
        assertNotNull(user)
        assertEquals(expected = 100, actual = user.id)
        assertEquals(expected = "john", actual = user.participant.uid)

        // Verify saved to local DB
        val storedUsers = fakeAssignedUserDao.insertedUsers
        assertTrue(storedUsers.isNotEmpty())
        assertEquals(expected = SyncStatus.SYNCED, actual = storedUsers.last().syncStatus)
    }

    // ── 8. assignLabelToCard_success_callsApi ──

    @Test
    fun assignLabelToCard_success_callsApi() = runTest {
        fakeDeckApi.assignLabelSuccess = true

        val result = repository.assignLabelToCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 10,
            labelId = 5
        )

        assertTrue(result.isSuccess)

        // Verify label cross-ref was inserted
        val crossRef = fakeLabelDao.insertedCrossRefs.find {
            it.cardId == 10 && it.labelId == 5
        }
        assertNotNull(crossRef)
    }

    // ── 9. reorderCard_success_returnsUpdatedCards ──

    @Test
    fun reorderCard_success_returnsUpdatedCards() = runTest {
        // Pre-populate the card in DAO for the optimistic update
        val existingCard = createTestCardEntity(id = 20, stackId = 1, order = 0)
        fakeCardDao.cards[20] = existingCard

        val reorderedDTOs = listOf(
            createTestCardDTO(id = 20, title = "Reordered", stackId = 2, order = 1),
            createTestCardDTO(id = 21, title = "Other Card", stackId = 2, order = 0)
        )
        fakeDeckApi.reorderCardResult = reorderedDTOs

        val result = repository.reorderCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 20,
            order = 1,
            newStackId = 2
        )

        assertTrue(result.isSuccess)
        val cards = result.getOrNull()
        assertNotNull(cards)
        assertEquals(expected = 2, actual = cards.size)

        // Verify cards were updated locally
        assertTrue(fakeCardDao.updatedCards.any { it.id == 20 })
    }

    @Test
    fun `mover una tarjeta con un titulo cambiado sin red no se lo lleva por delante`() = runTest {
        // QA17-07b-05 (P0, medido en el device). Sin red se cambió el título; al volver la red se
        // movió la tarjeta de lista. El reorder sube sólo la posición y la fila se pisaba con la
        // copia del servidor, SYNCED: el título escrito sin red desaparecía y no se subía nunca.
        fakeCardDao.cards[20] = createTestCardEntity(id = 20, stackId = 1, title = "Titulo sin red", order = 0)
            .copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = "title")
        fakeDeckApi.reorderCardResult = listOf(createTestCardDTO(id = 20, title = "Original", stackId = 2, order = 0))

        repository.reorderCard(testAccount, boardId = 1, stackId = 1, cardId = 20, order = 0, newStackId = 2)

        val fila = assertNotNull(fakeCardDao.cards[20])
        assertEquals("Titulo sin red", fila.title, "lo escrito sin red se queda")
        assertEquals(2, fila.stackId, "y la posición es la que dice el servidor")
        assertEquals(SyncStatus.PENDING_UPDATE, fila.syncStatus, "y sigue en cola para subir el título")
        assertEquals("title", fila.pendingFields)
    }

    @Test
    fun `mover una tarjeta sin nada pendiente la deja como dice el servidor`() = runTest {
        // La pareja: sin edición pendiente, manda el servidor y la fila queda SYNCED.
        fakeCardDao.cards[20] = createTestCardEntity(id = 20, stackId = 1, title = "Original", order = 0)
        fakeDeckApi.reorderCardResult = listOf(createTestCardDTO(id = 20, title = "Del servidor", stackId = 2, order = 0))

        repository.reorderCard(testAccount, boardId = 1, stackId = 1, cardId = 20, order = 0, newStackId = 2)

        val fila = assertNotNull(fakeCardDao.cards[20])
        assertEquals("Del servidor", fila.title)
        assertEquals(SyncStatus.SYNCED, fila.syncStatus)
    }

    // ── 10. getPendingCreateCards_returnsCorrectList ──

    @Test
    fun getPendingCreateCards_returnsCorrectList() = runTest {
        // Insert cards with different sync statuses
        val pendingCard1 = createTestCardEntity(id = -1, stackId = 1, syncStatus = SyncStatus.PENDING_CREATE)
        val pendingCard2 = createTestCardEntity(id = -2, stackId = 1, syncStatus = SyncStatus.PENDING_CREATE)
        val syncedCard = createTestCardEntity(id = 3, stackId = 1, syncStatus = SyncStatus.SYNCED)

        fakeCardDao.cards[-1] = pendingCard1
        fakeCardDao.cards[-2] = pendingCard2
        fakeCardDao.cards[3] = syncedCard

        val pendingCards = repository.getPendingCreateCards()

        assertEquals(expected = 2, actual = pendingCards.size)
        assertTrue(pendingCards.all { it.id < 0 })
    }

    // ── Helper functions ──

    private fun createTestCardDTO(
        id: Int,
        title: String = "Test Card",
        stackId: Int = 1,
        order: Int = 0
    ): CardDTO = CardDTO(
        id = id,
        title = title,
        description = "Test description",
        stackId = stackId,
        type = "plain",
        lastModified = 1000,
        createdAt = 1000,
        labels = emptyList(),
        assignedUsers = emptyList(),
        attachments = null,
        attachmentCount = 0,
        owner = OwnerDTO(
            primaryKey = "testuser",
            uid = "testuser",
            displayname = "Test User",
            type = 0
        ),
        order = order,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        commentsCount = 0,
        overdue = 0,
        etag = "etag$id"
    )

    private fun createTestCardEntity(
        id: Int,
        stackId: Int = 1,
        title: String = "Test Card",
        order: Int = 0,
        syncStatus: SyncStatus = SyncStatus.SYNCED
    ): CardEntity = CardEntity(
        id = id,
        stackId = stackId,
        title = title,
        description = "Test description",
        type = "plain",
        order = order,
        archived = false,
        done = null,
        duedate = null,
        owner = "testuser",
        lastModified = 1000L,
        createdAt = 1000L,
        deletedAt = 0,
        commentsUnread = 0,
        commentsCount = 0,
        attachmentCount = 0,
        overdue = 0,
        etag = "etag$id",
        syncStatus = syncStatus
    )
}

// ── Fake DeckApi ──

/**
 * Captures exactly what the repository put on the wire. This is the whole point of CARD-PUT-001:
 * Deck's PUT is a full replace, so anything missing here is silently reset server-side.
 */


// Los fakes de DAO viven en `data/repository/deck/DeckFakes.kt` (harness compartido, AND-29):
// reproducen las cascadas del esquema y el DELETE+INSERT de `@Insert(REPLACE)`.
