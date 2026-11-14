package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import com.desarrollodroide.nextcloudapps.feature.deck.utils.cardTitleLimpio
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.GetUpcomingCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class UpcomingCardsUiState(
    val overdueCards: List<Card> = emptyList(),
    val todayCards: List<Card> = emptyList(),
    val tomorrowCards: List<Card> = emptyList(),
    val next7DaysCards: List<Card> = emptyList(),
    val laterCards: List<Card> = emptyList(),
    val noDueDateCards: List<Card> = emptyList(),
    val isLoading: Boolean = true,
    val expandedSections: Set<DateUtils.UpcomingCategory> = DateUtils.UpcomingCategory.entries.toSet(),
    /**
     * Aviso para el usuario, o null (QA-A5-05).
     *
     * Todo lo que se hacía desde el ⋮ de *Upcoming* —marcar hecha, asignarse, archivar— fallaba
     * **en silencio**: el error sólo iba al log, así que la tarjeta se quedaba igual sin ninguna
     * explicación.
     */
    val actionError: String? = null,
    /**
     * F19 (QA 2026-11-13): Upcoming trae los tableros de uno en uno y la lista crecía (4 → 32
     * tarjetas) sin ninguna señal de que aún faltaban. Mientras dure, una barra de progreso.
     */
    val isFetchingBoards: Boolean = false
)

class UpcomingCardsViewModel(
    private val getUpcomingCardsUseCase: GetUpcomingCardsUseCase,
    private val sessionUseCase: SessionUseCase,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val observeBoardsUseCase: ObserveBoardsUseCase,
    /** Dónde se recuerda qué secciones están plegadas. Null = sólo en memoria (tests antiguos). */
    private val settingsRepository: com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository? = null
) : ViewModel() {

    private val logger = Logger.withTag("UpcomingCardsViewModel")

    // Autopass 2026-10-07: el plegado se recuerda (salir y volver, matar el proceso).
    private val _expandedSections = MutableStateFlow(
        settingsRepository?.getCollapsedUpcomingSections().orEmpty().let { plegadas ->
            DateUtils.UpcomingCategory.entries.filter { it.name !in plegadas }.toSet()
        }
    )
    private val _isLoading = MutableStateFlow(true)
    /** F19: se están trayendo los tableros uno a uno; la lista va creciendo mientras tanto. */
    private val _isFetchingBoards = MutableStateFlow(false)
    /** QA-A5-05: aviso de la última acción del ⋮ que falló. */
    private val _actionError = MutableStateFlow<String?>(null)

    private val upcomingCardsFlow = getUpcomingCardsUseCase.observeUpcomingCards()
        .onEach { cards ->
            logger.d { "Upcoming cards received: ${cards.size} cards" }
            cards.forEach { card ->
                logger.d { "  - Card: ${card.title}, duedate: ${card.duedate}, archived: ${card.archived}, done: ${card.done}" }
            }
        }

    val uiState: StateFlow<UpcomingCardsUiState> = combine(
        upcomingCardsFlow,
        _expandedSections,
        _isLoading,
        _actionError,
        _isFetchingBoards
    ) { cards, expandedSections, isLoading, actionError, isFetchingBoards ->
        val grouped = cards.groupBy { card ->
            DateUtils.getUpcomingCategory(card.duedate)
        }

        UpcomingCardsUiState(
            overdueCards = grouped[DateUtils.UpcomingCategory.OVERDUE] ?: emptyList(),
            todayCards = grouped[DateUtils.UpcomingCategory.TODAY] ?: emptyList(),
            tomorrowCards = grouped[DateUtils.UpcomingCategory.TOMORROW] ?: emptyList(),
            next7DaysCards = grouped[DateUtils.UpcomingCategory.NEXT_7_DAYS] ?: emptyList(),
            laterCards = grouped[DateUtils.UpcomingCategory.LATER] ?: emptyList(),
            noDueDateCards = grouped[DateUtils.UpcomingCategory.NO_DUE_DATE] ?: emptyList(),
            // Sólo se dice «cargando» mientras no haya nada que pintar: si Room ya tiene
            // tarjetas de una visita anterior, se enseñan y la descarga va por detrás.
            isLoading = isLoading && cards.isEmpty(),
            expandedSections = expandedSections,
            actionError = actionError,
            isFetchingBoards = isFetchingBoards
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UpcomingCardsUiState()
    )

    init {
        loadCardsOfEveryBoard()
    }

    /**
     * `DECK-UPCOMING-01` — trae las tarjetas de **todos** los tableros al abrir la pantalla.
     *
     * Sin esto, *Upcoming cards* salía **vacío en una instalación nueva**: la lista sólo observa
     * Room (`observeVisibleCards`), y las tarjetas sólo entraban en Room al abrir cada tablero
     * uno por uno. O sea que la pantalla no enseñaba «lo que tienes pendiente» sino «lo que ya te
     * habías descargado», y encima lo decía con el estado vacío —«No upcoming cards»—, que afirma
     * lo contrario. Con la cuenta de pruebas la web enseñaba 3 tarjetas vencidas y la app, ninguna.
     *
     * No hay endpoint de «todas mis tarjetas» en la API de Deck, así que hay que recorrer los
     * tableros. Se usa `getStacksForBoard` y **no** `LoadBoardUseCase`: aquél sólo descarga, y éste
     * además marca el tablero como disponible sin conexión — apuntar los 7 tableros a sincronización
     * offline porque el usuario abrió una lista sería un efecto secundario que no ha pedido.
     *
     * Es de red y en serie a posta: son N peticiones, y lanzarlas a la vez contra un Nextcloud
     * doméstico es justo lo que provocó el 429 del 2026-08-13 (ver `SERVER_SETUP_TROUBLESHOOTING`).
     * La lista no espera a que termine: lo que ya esté en Room se pinta desde el primer momento y
     * el resto va apareciendo.
     */
    private var loadEveryBoardJob: kotlinx.coroutines.Job? = null

    /**
     * F11 (QA 2026-11-13): en iOS el ViewModel es uno para toda la vida de la app, así que esto sólo
     * corría al arrancar: una tarjeta borrada en otro dispositivo seguía en Upcoming hasta abrir su
     * tablero. iOS lo llama al abrir la pantalla y al tirar para refrescar; Android, al tirar.
     */
    fun refresh() {
        if (loadEveryBoardJob?.isActive == true) return
        loadCardsOfEveryBoard()
    }

    private fun loadCardsOfEveryBoard() {
        loadEveryBoardJob = viewModelScope.launch {
            _isFetchingBoards.value = true
            try {
                traerTodosLosTableros()
            } finally {
                _isFetchingBoards.value = false
            }
        }
    }

    private suspend fun traerTodosLosTableros() {
        run {
            val boards = runCatching { observeBoardsUseCase.observeAvailableBoards().first() }
                .getOrElse { e ->
                    logger.e(e) { "No se pudieron leer los tableros para Upcoming" }
                    _isLoading.value = false
                    return@run
                }
            logger.d { "Upcoming: trayendo tarjetas de ${boards.size} tableros" }
            for (board in boards) {
                observeBoardsUseCase.getStacksForBoard(board.id)
                    .onFailure { e -> logger.w { "Upcoming: falló el tablero ${board.id}: ${e.message}" } }
            }
            _isLoading.value = false
        }
    }

    fun toggleSection(category: DateUtils.UpcomingCategory) {
        _expandedSections.value = if (_expandedSections.value.contains(category)) {
            _expandedSections.value - category
        } else {
            _expandedSections.value + category
        }
        settingsRepository?.let { repo ->
            val plegadas = DateUtils.UpcomingCategory.entries
                .filter { it !in _expandedSections.value }.map { it.name }.toSet()
            viewModelScope.launch { repo.setCollapsedUpcomingSections(plegadas) }
        }
    }

    suspend fun getBoardIdForStack(stackId: Int): Int {
        return getUpcomingCardsUseCase.getBoardIdForStack(stackId)
    }

    // ===================== Acciones del menú de tarjeta (ABS-05c) =====================
    //
    // La web tiene menú ⋮ en *Upcoming cards* con las MISMAS acciones que en un tablero
    // (comprobado en `/index.php/apps/deck/upcoming` el 2026-08-14: cambiar color, detalles,
    // editar título, asignarme, marcar hecha, mover/copiar, archivar, borrar). La app pintaba ahí
    // un ⋮ que no abría nada — ver `ABS-05` en `docs/testplans/README.md §1.1`.
    //
    // Lo que faltaba para cablearlo era el **tablero**: todas las operaciones de `ManageCardsUseCase`
    // piden `boardId` + `stackId`, y una `Card` sólo lleva `stackId`. Se resuelve con
    // `getBoardIdForStack`, que ya existía.

    /**
     * Ejecuta una acción sobre una tarjeta resolviendo antes su tablero.
     *
     * Todas las acciones comparten el mismo preámbulo —sesión + `boardId`—, y ninguna refresca a
     * mano: la lista sale de `observeVisibleCards()`, o sea de Room, así que la escritura la
     * reemite sola. Refrescar aquí duplicaría la petición.
     */
    private fun onCard(card: Card, what: String, action: suspend (account: NextcloudAccount, boardId: Int) -> Result<*>) {
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: run {
                logger.w { "$what: sin sesión, se ignora" }
                _actionError.value = "$what: you're not signed in"
                return@launch
            }
            val boardId = runCatching { getUpcomingCardsUseCase.getBoardIdForStack(card.stackId) }
                .getOrElse { e ->
                    logger.e(e) { "$what: no se pudo resolver el tablero de la pila ${card.stackId}" }
                    _actionError.value = "$what: couldn't find the card's board"
                    return@launch
                }
            action(account, boardId)
                .onFailure { e ->
                    logger.e(e) { "$what falló para la tarjeta ${card.id}" }
                    _actionError.value = "$what failed: ${e.message ?: "unknown error"}"
                }
        }
    }

    /** El aviso ya se ha enseñado. */
    fun clearActionError() {
        _actionError.value = null
    }

    fun toggleMarkDone(card: Card) = onCard(card, "Mark as done") { account, boardId ->
        manageCardsUseCase.toggleCardDone(
            account = account,
            boardId = boardId,
            stackId = card.stackId,
            cardId = card.id,
            // `done` es una marca de tiempo, no un booleano: vacío = no hecha.
            isDone = !card.done.isNullOrEmpty()
        )
    }

    fun archiveCard(card: Card) = onCard(card, "Archive") { account, boardId ->
        manageCardsUseCase.archiveCard(account, boardId, card.stackId, card.id)
    }

    fun assignToMe(card: Card) = onCard(card, "Assign to me") { account, boardId ->
        manageCardsUseCase.assignUser(account, boardId, card.stackId, card.id, account.username)
    }

    fun unassignMyself(card: Card) = onCard(card, "Unassign me") { account, boardId ->
        manageCardsUseCase.unassignUser(account, boardId, card.stackId, card.id, account.username)
    }

    fun updateCardTitle(card: Card, newTitle: String) = onCard(card, "Rename") { account, boardId ->
        manageCardsUseCase.updateCard(
            account = account,
            boardId = boardId,
            stackId = card.stackId,
            cardId = card.id,
            title = Patch.Set(cardTitleLimpio(newTitle)) // F5: un título es una línea
        )
    }

    fun deleteCard(card: Card) = onCard(card, "Delete") { account, boardId ->
        manageCardsUseCase.deleteCard(account, boardId, card.stackId, card.id)
    }

    fun moveCardToBoard(card: Card, targetBoardId: Int, targetStackId: Int) =
        onCard(card, "Move") { account, boardId ->
            manageCardsUseCase.moveCardToBoard(
                account = account,
                card = card,
                sourceBoardId = boardId,
                sourceStackId = card.stackId,
                targetBoardId = targetBoardId,
                targetStackId = targetStackId
            )
        }

    fun copyCardToBoard(card: Card, targetBoardId: Int, targetStackId: Int) =
        onCard(card, "Copy") { account, _ ->
            manageCardsUseCase.copyCardToBoard(account, card, targetBoardId, targetStackId)
        }

    /** Tableros donde se puede mover/copiar. */
    fun getAvailableBoards(): Flow<List<Board>> = observeBoardsUseCase.observeAvailableBoards()

    /**
     * Listas del tablero elegido en el diálogo de mover/copiar.
     *
     * Igual que en `BoardContentViewModel` (COMMON-13): si fallan, devolver una lista vacía sin más
     * hace que el tablero parezca que no tiene columnas. Aquí se registra al menos el fallo.
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> =
        observeBoardsUseCase.getStacksForBoard(boardId)
            .onFailure { e ->
                logger.e(e) { "No se pudieron leer las listas del tablero $boardId" }
                // F33 (QA 2026-11-13): sólo iba al log; el diálogo enseñaba un tablero sin listas.
                _actionError.value = "Couldn't load that board's lists: ${e.message ?: "network error"}"
            }
            .getOrDefault(emptyList())
}
