package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.userAssignmentOperationId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPendingOperationsUseCaseTest {

    private lateinit var syncManager: FakeSyncManager
    private lateinit var stackRepository: FakeStackRepository
    private lateinit var cardRepository: FakeCardRepository
    private lateinit var boardRepository: FakeBoardRepository
    private lateinit var useCase: SyncPendingOperationsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        syncManager = FakeSyncManager()
        stackRepository = FakeStackRepository()
        cardRepository = FakeCardRepository()
        // DATA-22: descartar tableros, etiquetas y comentarios ya no cae en un `else` vacío, así
        // que el use case necesita esos dos repositorios.
        boardRepository = FakeBoardRepository()
        useCase = SyncPendingOperationsUseCase(
            syncManager, stackRepository, cardRepository,
            boardRepository, FakeCommentRepository()
        )
    }

    // ── syncPendingOperations ────────────────────────────────────────

    @Test
    fun `syncPendingOperations delegates to syncManager`() = runTest {
        syncManager.syncResult = Result.success(3)

        val result = useCase.syncPendingOperations(account)

        assertTrue(result.isSuccess)
        assertEquals(3, result.getOrNull())
    }

    @Test
    fun `syncPendingOperations when syncManager fails returns failure`() = runTest {
        syncManager.syncResult = Result.failure(Exception("Sync failed"))

        val result = useCase.syncPendingOperations(account)

        assertTrue(result.isFailure)
    }

    // ── syncWithRetry ────────────────────────────────────────────────

    @Test
    fun `syncWithRetry succeeds on first attempt`() = runTest {
        syncManager.syncResult = Result.success(5)

        val result = useCase.syncWithRetry(account, maxRetries = 3)

        assertTrue(result.isSuccess)
        assertEquals(5, result.getOrNull())
    }

    @Test
    fun `syncWithRetry fails after maxRetries`() = runTest {
        syncManager.syncResult = Result.failure(Exception("Network"))

        val result = useCase.syncWithRetry(account, maxRetries = 1)

        assertTrue(result.isFailure)
        assertEquals("Failed to sync after 1 attempts", result.exceptionOrNull()?.message)
    }

    // ── getPendingSyncCount ──────────────────────────────────────────

    @Test
    fun `getPendingSyncCount delegates to syncManager`() = runTest {
        syncManager.pendingSyncCount = 7

        val count = useCase.getPendingSyncCount()

        assertEquals(7, count)
    }

    // ── discardPendingOperation ──────────────────────────────────────

    @Test
    fun `discardPendingOperation CARD_CREATE deletes pending card`() = runTest {
        val operation = PendingSyncOperation(
            id = "op1",
            type = PendingSyncOperationType.CARD_CREATE,
            title = "New Card",
            description = "Created offline",
            entityId = 42,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(42), cardRepository.deletedPendingCardIds)
    }

    @Test
    fun `discardPendingOperation CARD_UPDATE marks card as synced and clears cache`() = runTest {
        cardRepository.boardIdByStackId[1] = 10
        stackRepository.stackIdForCard = 1

        val operation = PendingSyncOperation(
            id = "op2",
            type = PendingSyncOperationType.CARD_UPDATE,
            title = "Updated Card",
            description = "Modified offline",
            entityId = 42,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(42), cardRepository.syncedCardIds)
        // Should have cleared stacks cache for the board
        assertEquals(10, stackRepository.clearStacksCacheBoardId)
    }

    @Test
    fun `descartar un borrado de tablero DEVUELVE el tablero`() = runTest {
        // QA-A5-01. Esto llamaba a `markBoardAsSynced`, que sólo cambia `syncStatus` y deja
        // `deletedAt` puesto: como todas las consultas de la tabla filtran `deletedAt = 0`, el
        // tablero seguía escondido, y en el siguiente sync `handleLocalDeletedRemoteActive` lo
        // volvía a poner en PENDING_DELETE y acababa borrado en el servidor. El usuario descartaba
        // el borrado y perdía el tablero igual, sin vuelta atrás.
        val operation = PendingSyncOperation(
            id = "op-board-del",
            type = PendingSyncOperationType.BOARD_DELETE,
            title = "Tablero",
            description = "Borrado sin red",
            entityId = 7,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(7), boardRepository.borradosDeshechos, "hay que quitar la marca de borrado")
        assertTrue(boardRepository.marcadosSynced.isEmpty(), "con «synced» a secas el tablero se queda escondido")
    }

    @Test
    fun `descartar un borrado de lista DEVUELVE la lista`() = runTest {
        // QA-A5-02: misma forma que en tableros. Con «synced» a secas la lista se quedaba
        // escondida (las consultas filtran `deletedAt = 0`) hasta que el siguiente sync del tablero
        // la repusiera desde el servidor.
        val operation = PendingSyncOperation(
            id = "op-stack-del",
            type = PendingSyncOperationType.STACK_DELETE,
            title = "Lista",
            description = "Borrada sin red",
            entityId = 5,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(5), stackRepository.borradosDeListaDeshechos)
    }

    @Test
    fun `descartar una EDICION de tablero conserva el cambio local y no toca el borrado`() = runTest {
        // La pareja negativa: deshacer el borrado sólo vale para BOARD_DELETE; una edición
        // descartada se queda como está, fuera de la cola.
        val operation = PendingSyncOperation(
            id = "op-board-upd",
            type = PendingSyncOperationType.BOARD_UPDATE,
            title = "Tablero",
            description = "Renombrado sin red",
            entityId = 7,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(7), boardRepository.marcadosSynced)
        assertTrue(boardRepository.borradosDeshechos.isEmpty())
        // Autopass 2026-10-07: sin invalidar el ETag, el siguiente refresco daba 304 y el título
        // descartado se quedaba en el móvil para siempre (y viajaba en el siguiente PUT del tablero).
        assertTrue(boardRepository.clearBoardsCacheCalled, "hay que volver a leer el tablero del servidor")
    }

    @Test
    fun `discardPendingOperation CARD_DELETE deletes pending card`() = runTest {
        val operation = PendingSyncOperation(
            id = "op3",
            type = PendingSyncOperationType.CARD_DELETE,
            title = "Deleted Card",
            description = "Marked for deletion",
            entityId = 42,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(42), cardRepository.deletedPendingCardIds)
    }

    @Test
    fun `discardPendingOperation STACK_CREATE deletes pending stack`() = runTest {
        val operation = PendingSyncOperation(
            id = "op4",
            type = PendingSyncOperationType.STACK_CREATE,
            title = "New Stack",
            description = "Created offline",
            entityId = 99,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(99), stackRepository.deletedPendingStackIds)
    }

    @Test
    fun `discardPendingOperation STACK_UPDATE marks stack as synced`() = runTest {
        cardRepository.boardIdByStackId[99] = 10
        val operation = PendingSyncOperation(
            id = "op5",
            type = PendingSyncOperationType.STACK_UPDATE,
            title = "Updated Stack",
            description = "Modified offline",
            entityId = 99,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(99), stackRepository.syncedStackIds)
        // Igual que con el tablero: sin invalidar el ETag del tablero, el nombre descartado se queda.
        assertEquals(10, stackRepository.clearStacksCacheBoardId)
    }

    @Test
    fun `discardPendingOperation STACK_DELETE devuelve la lista`() = runTest {
        // QA-A5-02: antes esto afirmaba `markStackAsSynced`, que deja `deletedAt` puesto y la lista
        // escondida. Descartar un borrado tiene que devolver la lista, no sólo sacarla de la cola.
        val operation = PendingSyncOperation(
            id = "op6",
            type = PendingSyncOperationType.STACK_DELETE,
            title = "Deleted Stack",
            description = "Marked for deletion",
            entityId = 99,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(99), stackRepository.borradosDeListaDeshechos)
        assertTrue(stackRepository.syncedStackIds.isEmpty())
    }

    @Test
    fun `discardPendingOperation USER_ASSIGN tira solo la asignacion en cola`() = runTest {
        // Antes caía en el `else`: la papelera de «Pending Sync» no hacía nada. El uid con guiones
        // bajos comprueba que se lee bien del id, que también los usa de separador.
        val operation = userOperation(PendingSyncOperationType.USER_ASSIGN, cardId = 818, uid = "city_ville_1")

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(818 to "city_ville_1"), cardRepository.discardedPendingAssigns)
        assertTrue(cardRepository.syncedAssignedUsers.isEmpty())
    }

    @Test
    fun `discardPendingOperation USER_UNASSIGN deja al usuario asignado`() = runTest {
        val operation = userOperation(PendingSyncOperationType.USER_UNASSIGN, cardId = 818, uid = "city_ville_1")

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        assertEquals(listOf(818 to "city_ville_1"), cardRepository.syncedAssignedUsers)
        assertTrue(cardRepository.discardedPendingAssigns.isEmpty())
    }

    private fun userOperation(type: PendingSyncOperationType, cardId: Int, uid: String) = PendingSyncOperation(
        id = userAssignmentOperationId(type, cardId, uid),
        type = type,
        title = "User",
        description = uid,
        entityId = cardId,
        timestamp = 0L
    )

    @Test
    fun `discardPendingOperation with unknown type succeeds silently`() = runTest {
        val operation = PendingSyncOperation(
            id = "op7",
            type = PendingSyncOperationType.BOARD_CREATE,
            title = "Board",
            description = "Not handled yet",
            entityId = 1,
            timestamp = 1000L
        )

        val result = useCase.discardPendingOperation(operation)

        assertTrue(result.isSuccess)
        // No cards or stacks should be affected
        assertTrue(cardRepository.deletedPendingCardIds.isEmpty())
        assertTrue(stackRepository.deletedPendingStackIds.isEmpty())
    }

    // ── El contador del tablero (autopass 2026-10-07, pasada iOS) ──

    @Test
    fun `el contador del tablero cuenta una asignacion y una etiqueta sin red`() = runTest {
        // Tras «Assign to me» sin red la lista de tableros decía 1 y el tablero 0: sólo contaba
        // listas y tarjetas, no asignaciones, etiquetas ni comentarios.
        cardRepository.allCards = listOf(testCard(id = 7, stackId = 10), testCard(id = 8, stackId = 99))
        cardRepository.pendingAssignUsers = listOf(
            com.desarrollodroide.nextcloudapps.model.deck.AssignedUser(
                id = -1, cardId = 7,
                participant = com.desarrollodroide.nextcloudapps.model.deck.Owner("yo", "yo", "yo")
            )
        )
        cardRepository.pendingLabelAssignments = listOf(
            com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel(
                cardId = 7, labelId = 3, cardTitle = "t", labelTitle = "l"
            ),
            // La tarjeta 8 es de otro tablero: no cuenta aquí.
            com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel(
                cardId = 8, labelId = 3, cardTitle = "t", labelTitle = "l"
            )
        )

        val count = useCase.observePendingSyncCountForBoard(boardId = 1, stackIds = setOf(10)).first()

        assertEquals(2, count)
    }
}
