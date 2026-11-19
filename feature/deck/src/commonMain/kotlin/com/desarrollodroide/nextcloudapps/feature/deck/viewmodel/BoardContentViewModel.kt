package com.desarrollodroide.nextcloudapps.feature.deck.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.DeckPreferencesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.LoadCardImagesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageAttachmentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCommentsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.feature.deck.utils.cardTitleLimpio
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.CardFilterStatus
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DueDateFilter
import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.common.utils.countOf

class BoardContentViewModel(
    private val sessionUseCase: SessionUseCase,
    private val preferencesUseCase: DeckPreferencesUseCase,
    private val observeBoardsUseCase: ObserveBoardsUseCase,
    private val loadBoardUseCase: LoadBoardUseCase,
    private val loadCardImagesUseCase: LoadCardImagesUseCase,
    private val manageCardsUseCase: ManageCardsUseCase,
    private val manageStacksUseCase: ManageStacksUseCase,
    private val syncPendingOperationsUseCase: SyncPendingOperationsUseCase,
    private val manageBoardUseCase: ManageBoardUseCase,
    private val manageCommentsUseCase: ManageCommentsUseCase,
    private val manageAttachmentsUseCase: ManageAttachmentsUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BoardContentViewModel")

    private val _boardId = MutableStateFlow<Int?>(null)

    /**
     * El tablero y si su carga ya terminó, en UN solo flujo: lo que se lee junto se escribe junto.
     *
     * Eran dos `MutableStateFlow` que llegaban a [uiState] por caminos distintos: el tablero
     * directo e `initialLoadComplete` a través de `loadingState`, un `combine` más — y cada
     * `combine` cede con `yield()`, que en `Main.immediate` se va a la cola del Handler. Al cambiar
     * de tablero `loadBoard` ponía los dos a cero, pero el null del tablero llegaba antes: durante
     * un fotograma la tablet veía `board = null` con el `initialLoadComplete = true` del tablero
     * ANTERIOR y pintaba «Board not found» (vídeo de promoción, 2026-11-19).
     */
    private data class BoardLoad(val board: Board? = null, val initialLoadComplete: Boolean = false)
    private val _boardLoad = MutableStateFlow(BoardLoad())
    private val _isLoading = MutableStateFlow(true) // Start as loading to avoid showing "Board not found" initially
    private val _error = MutableStateFlow<String?>(null)
    private val _apiLoadComplete = MutableStateFlow(false) // True when API call has finished

    /**
     * AND-754: recarga manual en curso.
     *
     * Va aparte y NO dentro de [BoardUiState] a propósito: ese data class lo construye a mano
     * `BoardWorkspaceView.swift`, y los valores por defecto de Kotlin no cruzan a Obj-C — añadirle
     * un campo rompería la compilación de iOS en silencio (Android compilaría igual).
     */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /**
     * Cuántas escrituras de tarjeta hay en vuelo. Es un CONTADOR y no un booleano porque se pueden
     * solapar —marcar hecha y cambiar el color casi a la vez— y con un booleano la primera en
     * terminar apagaría el indicador con la otra todavía en camino.
     */
    private val _cardWritesInFlight = MutableStateFlow(0)

    /**
     * ¿Se está guardando algo de la tarjeta ahora mismo?
     *
     * Toda escritura va contra el servidor y tarda lo que tarde la red; hasta hoy la pantalla no
     * decía nada mientras tanto, así que poner una etiqueta o una fecha parecía que se había
     * quedado colgado. Reportado por el usuario el 2026-09-09.
     */
    val isSavingCard: StateFlow<Boolean> = _cardWritesInFlight
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Lanza una escritura de tarjeta contando que está en vuelo. */
    private fun launchCardWrite(block: suspend () -> Unit): Job = viewModelScope.launch {
        _cardWritesInFlight.update { it + 1 }
        try {
            block()
        } finally {
            _cardWritesInFlight.update { it - 1 }
        }
    }

    private val loadingStacks = mutableSetOf<String>()
    private var currentLoadingBoardId: Int? = null
    private var autoLoadImagesJob: Job? = null

    /**
     * COMMON-3: la carga de tablero en curso.
     *
     * Este VM es un Koin `single` compartido entre tableros, y `loadBoard` no guardaba su Job: al
     * cambiar de tablero rápido, la carga del anterior seguía viva y sus escrituras tardías
     * (`_boardLoad`, `_apiLoadComplete`, `_error`) pisaban las del nuevo. El guard de
     * `currentLoadingBoardId` no bastaba, porque solo evita relanzar el MISMO tablero.
     */
    private var loadBoardJob: Job? = null

    // Stacks derived from boardId using flatMapLatest - Room emits automatically on changes (SSOT)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val _stacks: StateFlow<List<Stack>> = _boardId
        .flatMapLatest { boardId ->
            if (boardId == null) {
                flowOf(emptyList())
            } else {
                observeBoardsUseCase.observeStacks(boardId)
                    .onStart { emit(emptyList()) }
                    .map { stacks ->
                        stacks.map { it.copy(cards = it.cards.sortedBy { c -> c.order }) }
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /**
     * Buscador dentro del tablero: filtra columnas y tarjetas por texto.
     *
     * Se combina con los filtros que ya había (etiquetas, usuarios, estado, fecha) en vez de
     * sustituirlos: buscar «factura» dentro de «sólo las mías» es justo lo que uno espera.
     */
    private val _boardSearchQuery = MutableStateFlow("")
    val boardSearchQuery: StateFlow<String> = _boardSearchQuery.asStateFlow()

    private val _filterByTags = MutableStateFlow<Set<Label>>(emptySet())
    private val _filterByUsers = MutableStateFlow<Set<Owner>>(emptySet())
    private val _filterByStatus = MutableStateFlow(CardFilterStatus.ALL)
    private val _filterByDueDate = MutableStateFlow(DueDateFilter.ALL)

    private val showArchivedCards = preferencesUseCase.getShowArchivedCards()
    private val showCardCoverImages = preferencesUseCase.getShowCardCoverImages()
    private val isCompactMode = preferencesUseCase.getCompactMode()

    // --- Intermediate Flows for Clean Architecture ---

    private val filterState: Flow<BoardFilters> = combine(
        _filterByTags,
        _filterByUsers,
        _filterByStatus,
        _filterByDueDate,
        _boardSearchQuery
    ) { tags, users, status, dueDate, searchQuery ->
        BoardFilters(tags, users, status, dueDate, searchQuery)
    }

    private val preferencesState: Flow<BoardPreferences> = combine(
        showArchivedCards,
        showCardCoverImages,
        isCompactMode
    ) { archived, covers, compact ->
        BoardPreferences(archived, covers, compact)
    }

    // stacksReady is true when:
    // 1. We have real cached CONTENT (at least one card) — se puede pintar ya.
    // 2. API load has completed (confirming that an empty state is real).
    //
    // AND-745: antes bastaba con `stacks.isNotEmpty()`, y ahí estaba el fallo. Las filas de
    // `stacks` llegan del sync de tableros ANTES que sus tarjetas, así que al cambiar de tablero
    // Room emitía columnas vacías, esto las daba por "listas" y cada columna pintaba su
    // "No cards yet" — tarjetas que sí existen, anunciadas como inexistentes. Y como
    // `stacksReady` ya era true, tampoco se veía indicador de carga por ninguna parte.
    // Una columna sin tarjetas no distingue "vacía" de "aún sin cargar": sólo el API lo sabe.
    private val loadingState: Flow<LoadingState> = combine(
        _isLoading,
        _error,
        _apiLoadComplete,
        _stacks
    ) { loading, error, apiComplete, stacks ->
        val hasLocalContent = stacks.any { it.cards.isNotEmpty() }
        val stacksReady = hasLocalContent || apiComplete
        LoadingState(loading, error, stacksReady, apiComplete)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingSyncCount: StateFlow<Int> = combine(
        _boardId,
        _stacks
    ) { boardId, stacks ->
        boardId to stacks.map { it.id }.toSet()
    }.flatMapLatest { (boardId, stackIds) ->
        if (boardId == null) {
            flowOf(0)
        } else {
            syncPendingOperationsUseCase.observePendingSyncCountForBoard(boardId, stackIds)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val pendingSyncItems: StateFlow<List<com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation>> =
        syncPendingOperationsUseCase.observePendingSyncItems()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    // Combined UI State
    val uiState: StateFlow<BoardUiState> = combine(
        _boardLoad,
        _stacks,
        filterState,
        preferencesState,
        loadingState
    ) { boardLoad, stacks, filters, prefs, loadState ->
        val searchQuery = filters.searchQuery

        // FIX: Only stop loading when we are truly ready (have cards OR API finished)
        // This prevents the "No cards yet" flash when local board exists but stacks haven't emitted yet.
        val effectiveIsLoading = !loadState.stacksReady

        val filteredStacks = stacks.map { stack ->
            stack.copy(
                cards = filterCards(
                    cards = stack.cards,
                    showArchived = prefs.showArchived,
                    filterByTags = filters.tags,
                    filterByUsers = filters.users,
                    filterByStatus = filters.status,
                    filterByDueDate = filters.dueDate
                )
            )
        }.let { searched -> applyBoardSearch(searched, searchQuery) }

        BoardUiState(
            board = boardLoad.board,
            stacks = filteredStacks,
            allStacks = stacks,
            isLoading = effectiveIsLoading,
            error = loadState.error,
            showArchivedCards = prefs.showArchived,
            showCardCoverImages = prefs.showCoverImages,
            isCompactMode = prefs.isCompact,
            filterByTags = filters.tags,
            filterByUsers = filters.users,
            filterByStatus = filters.status,
            filterByDueDate = filters.dueDate,
            boardSearchQuery = searchQuery,
            hasActiveFilters = hasActiveFilters(
                filters.tags,
                filters.users,
                filters.status,
                filters.dueDate
            ),
            activeFiltersCount = countActiveFilters(
                filters.tags,
                filters.users,
                filters.status,
                filters.dueDate
            ),
            initialLoadComplete = boardLoad.initialLoadComplete,
            stacksReady = loadState.stacksReady
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BoardUiState()
    )

    init {
        // Automatically load images when stacks are populated with cards that need attachments
        observeStacksForAutoImageLoading()
    }

    /**
     * Observes stack changes and automatically triggers image loading for stacks that have
     * cards with attachmentCount > 0 but no attachments loaded yet.
     * This ensures images are loaded even if SwiftUI's onAppear fires before stacks are ready.
     */
    private fun observeStacksForAutoImageLoading() {
        autoLoadImagesJob?.cancel()
        autoLoadImagesJob = viewModelScope.launch {
            _stacks
                .map { stacks ->
                    // Get IDs of stacks that need image loading
                    stacks.filter { stack ->
                        stack.cards.any { card ->
                            (card.attachmentCount ?: 0) > 0 && card.attachments.isNullOrEmpty()
                        }
                    }.map { it.id }.toSet()
                }
                .distinctUntilChanged()
                .collect { stackIdsNeedingImages ->
                    if (stackIdsNeedingImages.isNotEmpty() && showCardCoverImages.value) {
                        logger.d { "🖼️ Auto-loading images for stacks: $stackIdsNeedingImages" }
                        val currentStacks = _stacks.value
                        stackIdsNeedingImages.forEach { stackId ->
                            loadImagesForStackInternal(stackId, currentStacks)
                        }
                    }
                }
        }
    }

    fun loadBoard(boardId: Int) {
        // Prevent duplicate loads for the same board
        if (currentLoadingBoardId == boardId) {
            logger.d { "⏭️ Skipping duplicate loadBoard call for board $boardId" }
            return
        }
        currentLoadingBoardId = boardId

        // Reset states when changing to a different board
        val isNewBoard = _boardId.value != boardId
        if (isNewBoard) {
            _apiLoadComplete.value = false
            _boardLoad.value = BoardLoad() // tablero y «carga terminada», a cero a la vez
            // C8 fix: this VM is a Koin `single` shared across boards (both
            // Android and iOS rely on the shared instance), so filter state
            // would bleed from one board into the next. Reset it on every
            // board switch.
            clearAllFilters()
        }

        loadingStacks.clear()
        _boardId.value = boardId

        // COMMON-3: cancelar la carga anterior antes de lanzar la nueva.
        loadBoardJob?.cancel()
        loadBoardJob = viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    logger.d { "🔄 Loading board $boardId" }

                    // COMMON-3: el error del tablero anterior no puede sobrevivir al cambio.
                    _error.value = null

                    // FIRST: Load board from local cache immediately to avoid "Board not found" flash
                    val localBoard = observeBoardsUseCase.getBoard(boardId)
                    if (localBoard != null) {
                        _boardLoad.update { it.copy(board = localBoard) }
                        _isLoading.value = false // We have local data, hide loading
                        logger.d { "📦 Loaded board from local cache: ${localBoard.title}" }
                    }

                    // SECOND: Fetch from API to get latest data (stacks will update reactively)
                    loadBoardUseCase(boardId)
                        .onSuccess {
                            _apiLoadComplete.value = true
                        }
                        .onFailure { error ->
                            // COMMON-9 (autopass 2026-10-07): `LoadBoardUseCase` sólo falla cuando
                            // no hay NADA del tablero en local. Antes se callaba si el tablero
                            // estaba en la lista (siempre lo está: por eso se ha podido abrir) y se
                            // veían sus listas vacías como si no tuviera tarjetas.
                            _error.value = if (_boardLoad.value.board == null) error.message else BOARD_NOT_DOWNLOADED
                            logger.e(error) { "Error loading board from API" }
                            _apiLoadComplete.value = true // Mark as complete even on failure
                        }

                    // If "Show archived" is enabled, also fetch archived cards
                    // since /stacks endpoint doesn't return them
                    if (showArchivedCards.value) {
                        loadBoardUseCase.fetchArchivedCards(boardId)
                            .onFailure { error ->
                                logger.e(error) { "Failed to fetch archived cards on board load" }
                            }
                    }

                    // THIRD: Update board with fresh data from API
                    val updatedBoard = observeBoardsUseCase.getBoard(boardId)
                    if (updatedBoard != null) {
                        _boardLoad.update { it.copy(board = updatedBoard) }
                    }
                }
            } finally {
                // COMMON-3: solo el load VIGENTE puede tocar el estado compartido. Si mientras
                // tanto se pidió otro tablero, esta corrutina ya no manda.
                if (_boardId.value == boardId) {
                    currentLoadingBoardId = null
                    _isLoading.value = false
                    _boardLoad.update { it.copy(initialLoadComplete = true) }
                }
            }
        }
    }

    /**
     * AND-754: vuelve a pedir el tablero abierto al servidor.
     *
     * No había NINGUNA forma de refrescar desde dentro de un tablero — el pull-to-refresh sólo
     * existe en la lista de tableros. Mover tarjetas desde la web y no verlo en el móvil hasta
     * salir y volver a entrar era exactamente eso: `loadBoard` sólo se dispara al montar el pane,
     * así que salir y entrar era el único "refresh" que había.
     *
     * Un pull-to-refresh vertical aquí no vale: el kanban ya scrollea en horizontal y cada columna
     * en vertical, y el gesto pelearía con el drag & drop de tarjetas. Va como acción del menú.
     */
    fun refresh() {
        val boardId = _boardId.value ?: return
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                loadBoardUseCase(boardId, forceRefresh = true)
                    .onFailure { error ->
                        logger.e(error) { "Refresh failed for board $boardId" }
                        // Mismo criterio que en loadBoard: el caso de uso sólo falla sin nada local.
                        _error.value = null
                        _error.value = BOARD_NOT_DOWNLOADED
                    }
                if (showArchivedCards.value) {
                    loadBoardUseCase.fetchArchivedCards(boardId)
                        .onFailure { error ->
                            logger.e(error) { "Failed to fetch archived cards on refresh" }
                            _error.value = ARCHIVED_NOT_LOADED // F32: el refresco lo pidió el usuario
                        }
                }
                observeBoardsUseCase.getBoard(boardId)?.let { fresh -> _boardLoad.update { it.copy(board = fresh) } }
            } finally {
                // Si mientras tanto el usuario cambió de tablero, el indicador es del otro: apagarlo
                // igualmente, que lo contrario deja la barra girando para siempre.
                _isRefreshing.value = false
            }
        }
    }

    fun loadImagesForStack(stackId: Int) {
        loadImagesForStackInternal(stackId, _stacks.value)
    }

    private fun loadImagesForStackInternal(stackId: Int, stacks: List<Stack>) {
        if (!showCardCoverImages.value) return

        val boardId = _boardId.value ?: return
        val stack = stacks.find { it.id == stackId } ?: return

        // Check if all cards already have their attachments loaded
        val needsLoading = stack.cards.any { card ->
            (card.attachmentCount ?: 0) > 0 && card.attachments.isNullOrEmpty()
        }
        if (!needsLoading) return

        // Use boardId+stackId as key to handle board changes properly
        val loadKey = "$boardId-$stackId"
        if (loadKey in loadingStacks) return
        loadingStacks.add(loadKey)

        viewModelScope.launch {
            // LoadCardImagesUseCase fetches attachments and saves them to DB
            // observeStacks() will automatically emit updated stacks with attachments
            loadCardImagesUseCase(boardId, stackId, stack.cards)
                .onFailure { error ->
                    logger.w { "Failed to load images for stack $stackId: ${error.message}" }
                }
            loadingStacks.remove(loadKey)
        }
    }


    private fun filterCards(
        cards: List<Card>,
        showArchived: Boolean,
        filterByTags: Set<Label>,
        filterByUsers: Set<Owner>,
        filterByStatus: CardFilterStatus,
        filterByDueDate: DueDateFilter
    ): List<Card> {
        return cards.filter { card ->
            when (filterByStatus) {
                CardFilterStatus.ACTIVE -> {
                    if (!card.done.isNullOrEmpty() || card.archived) {
                        return@filter false
                    }
                }
                CardFilterStatus.COMPLETED -> {
                    if (card.done.isNullOrEmpty() || card.archived) {
                        return@filter false
                    }
                }
                CardFilterStatus.ARCHIVED -> {
                    if (!card.archived) {
                        return@filter false
                    }
                }
                CardFilterStatus.ALL -> {
                    if (!showArchived && card.archived) {
                        return@filter false
                    }
                }
            }

            if (filterByTags.isNotEmpty()) {
                val cardLabelIds = card.labels?.map { it.id }?.toSet() ?: emptySet()
                val filterLabelIds = filterByTags.map { it.id }.toSet()
                if (!cardLabelIds.any { it in filterLabelIds }) {
                    return@filter false
                }
            }

            if (filterByUsers.isNotEmpty()) {
                val cardUserUids =
                    card.assignedUsers?.map { it.participant.uid }?.toSet() ?: emptySet()
                val filterUserUids = filterByUsers.map { it.uid }.toSet()
                if (!cardUserUids.any { it in filterUserUids }) {
                    return@filter false
                }
            }

            when (filterByDueDate) {
                DueDateFilter.NO_DUE_DATE -> {
                    if (!card.duedate.isNullOrEmpty()) {
                        return@filter false
                    }
                }
                DueDateFilter.OVERDUE -> {
                    if (!DateUtils.isOverdue(card.duedate)) return@filter false
                }
                DueDateFilter.TODAY -> {
                    if (!DateUtils.isToday(card.duedate)) return@filter false
                }
                DueDateFilter.WEEK -> {
                    if (!DateUtils.isDueWithinDays(card.duedate, 7)) return@filter false
                }
                DueDateFilter.MONTH -> {
                    if (!DateUtils.isDueWithinDays(card.duedate, 30)) return@filter false
                }
                DueDateFilter.ALL, DueDateFilter.NO_FILTER -> {
                }
            }

            true
        }
    }

    fun createStack(title: String) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.createStack(
                        account = account,
                        boardId = boardId,
                        title = title
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId, forceRefresh = true)
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error creating stack"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun createCard(stackId: Int, title: String, description: String = "") {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.createCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        title = title,
                        description = description
                    )
                        .onFailure { error ->
                            _error.value = error.message ?: "Error creating card"
                        }
                    // No need to call loadBoardUseCase - optimistic card is already in Room
                    // and observeStacks() will emit the update automatically
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun moveCard(card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.moveCard(
                        account = account,
                        boardId = boardId,
                        stackId = fromStackId,
                        cardId = card.id,
                        newStackId = if (fromStackId != toStackId) toStackId else fromStackId,
                        position = newIndex
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            logger.w { "Move card failed but saved locally: ${error.message}" }
                        }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error moving card: ${e.message}" }
            }
        }
    }

    /**
     * IOS-7: reordenar una lista entera en UNA sola pasada, secuencial.
     *
     * La hoja de reordenar de iOS disparaba un `moveCard` por cada carta cuyo índice cambiaba, y
     * cada uno abre su propia corrutina. El repositorio re-numera el stack COMPLETO en cada
     * llamada (`CardRepositoryImpl.reorderCard`) leyendo un estado que las otras están mutando a
     * la vez, y además emite un PUT por carta sin orden garantizado: con `[A,B,C,D,E]`, mover A al
     * final eran 5 escrituras en paralelo y un resultado distinto en cada intento.
     *
     * Aquí se aplican una a una y **esperando** a la anterior. Cada paso ve el estado ya
     * actualizado por el anterior, así que recorrer los índices de destino en orden ascendente
     * converge al orden pedido en vez de a una carrera. Un fallo intermedio corta: seguir
     * colocando cartas sobre un stack que ya no es el que creíamos deja algo peor que parar.
     */
    fun reorderCardsInStack(stackId: Int, orderedCardIds: List<Int>) {
        val boardId = _boardId.value ?: return
        if (orderedCardIds.isEmpty()) return

        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            orderedCardIds.forEachIndexed { targetIndex, cardId ->
                val result = manageCardsUseCase.moveCard(
                    account = account,
                    boardId = boardId,
                    stackId = stackId,
                    cardId = cardId,
                    newStackId = stackId,
                    position = targetIndex
                )
                if (result.isFailure) {
                    logger.w {
                        "Reorder interrumpido en la posición $targetIndex (card $cardId): " +
                            "${result.exceptionOrNull()?.message}"
                    }
                    return@launch
                }
            }
            _error.value = null
        }
    }

    fun deleteCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.deleteCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId
                    )
                        .onFailure { error ->
                            _error.value = error.message ?: "Error deleting card"
                        }
                    // deleteCard already updates Room (delete or mark PENDING_DELETE)
                    // observeStacks() will emit the update automatically
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun toggleShowArchivedCards() {
        viewModelScope.launch {
            val newValue = !showArchivedCards.value
            preferencesUseCase.setShowArchivedCards(newValue)

            // When enabling "Show archived", fetch archived cards from the server
            // since the regular /stacks endpoint does not return them
            if (newValue) {
                val boardId = _boardId.value ?: return@launch
                loadBoardUseCase.fetchArchivedCards(boardId)
                    .onFailure { error ->
                        logger.e(error) { "Failed to fetch archived cards" }
                        // F32 (QA 2026-11-13): el interruptor se encendía y no salía ninguna archivada,
                        // sin decir por qué. Las archivadas sólo vienen del servidor.
                        _error.value = ARCHIVED_NOT_LOADED
                    }
            }
        }
    }

    fun toggleCompactMode() {
        viewModelScope.launch {
            preferencesUseCase.setCompactMode(!isCompactMode.value)
        }
    }

    fun toggleShowCardCoverImages() {
        viewModelScope.launch {
            preferencesUseCase.setShowCardCoverImages(!showCardCoverImages.value)
        }
    }

    fun toggleTagFilter(label: Label) {
        _filterByTags.update { tags ->
            if (tags.contains(label)) {
                tags - label
            } else {
                tags + label
            }
        }
    }

    fun toggleUserFilter(user: Owner) {
        _filterByUsers.update { users ->
            if (users.contains(user)) {
                users - user
            } else {
                users + user
            }
        }
    }

    fun setStatusFilter(status: CardFilterStatus) {
        _filterByStatus.value = status
    }

    fun setDueDateFilter(filter: DueDateFilter) {
        _filterByDueDate.value = filter
    }

    fun updateBoardSearchQuery(query: String) {
        _boardSearchQuery.value = query
    }

    fun clearBoardSearch() {
        _boardSearchQuery.value = ""
    }

    fun clearAllFilters() {
        _boardSearchQuery.value = ""

        _filterByTags.value = emptySet()
        _filterByUsers.value = emptySet()
        _filterByStatus.value = CardFilterStatus.ALL
        _filterByDueDate.value = DueDateFilter.ALL
    }

    fun hasActiveFilters(): Boolean {
        return hasActiveFilters(
            _filterByTags.value,
            _filterByUsers.value,
            _filterByStatus.value,
            _filterByDueDate.value
        )
    }

    fun getActiveFiltersCount(): Int {
        return countActiveFilters(
            _filterByTags.value,
            _filterByUsers.value,
            _filterByStatus.value,
            _filterByDueDate.value
        )
    }

    private fun hasActiveFilters(
        tags: Set<Label>,
        users: Set<Owner>,
        status: CardFilterStatus,
        dueDate: DueDateFilter
    ): Boolean {
        return tags.isNotEmpty() ||
                users.isNotEmpty() ||
                status != CardFilterStatus.ALL ||
                dueDate != DueDateFilter.ALL
    }

    private fun countActiveFilters(
        tags: Set<Label>,
        users: Set<Owner>,
        status: CardFilterStatus,
        dueDate: DueDateFilter
    ): Int {
        var count = 0
        count += tags.size
        count += users.size
        if (status != CardFilterStatus.ALL) count++
        if (dueDate != DueDateFilter.ALL) count++
        return count
    }

    private var titleSaveJob: Job? = null

    fun updateCardTitle(card: Card, newTitle: String) {
        val boardId = _boardId.value ?: return
        // F5: un título es una línea. El parámetro conserva su nombre: Swift lo llama por etiqueta.
        @Suppress("NAME_SHADOWING") val newTitle = cardTitleLimpio(newTitle)

        // Skip empty titles — server rejects blanks and the editable TopAppBar in the
        // detail screen fires onValueChange while the user is clearing the field.
        if (newTitle.isBlank()) return
        // No-op if nothing actually changed (BasicTextField may re-emit the current value
        // on recomposition).
        if (card.title == newTitle) return

        // M3: the editable title fires onValueChange per keystroke, which issued
        // one PUT + DB write per key — and N in-flight PUTs could land out of
        // order, persisting a stale title. Debounce so only the final value
        // (after a typing pause) is saved.
        titleSaveJob?.cancel()
        titleSaveJob = launchCardWrite {
            delay(400)
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // Patch only the title — the repository preserves description / due date /
                    // done / colour / order from the cached card (CARD-PUT-001).
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = card.stackId,
                        cardId = card.id,
                        title = Patch.Set(newTitle)
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error updating card title"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    /** [colorHex] is a hex without '#', or null to remove the card's colour. */
    fun setCardColor(card: Card, colorHex: String?) {
        val boardId = _boardId.value ?: return
        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // Patch.Set(colorHex): a null here means "clear the colour", which the
                    // repository must not confuse with "leave it alone".
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = card.stackId,
                        cardId = card.id,
                        color = Patch.Set(colorHex)
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error updating card color"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun toggleCardDone(cardId: Int, stackId: Int, currentlyDone: Boolean) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.toggleCardDone(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            isDone = currentlyDone
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating card status"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun archiveCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.archiveCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error archiving card"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun unarchiveCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.unarchiveCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error unarchiving card"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun assignCurrentUserToCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.assignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = account.username
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error assigning user to card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun unassignCurrentUserFromCard(cardId: Int, stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.unassignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = account.username
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error unassigning user from card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun assignUserToCard(cardId: Int, stackId: Int, user: Owner) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.assignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = user.uid
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error assigning user to card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun unassignUserFromCard(cardId: Int, stackId: Int, userId: String) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.unassignUser(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        userId = userId
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error unassigning user from card"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun getAvailableBoardUsers(): List<Owner> {
        val board = _boardLoad.value.board ?: return emptyList()
        val users = mutableListOf<Owner>()

        // Add owner
        users.add(board.owner)

        // Add all users with access from board.users
        board.users.forEach { user ->
            if (users.none { it.uid == user.uid }) {
                users.add(user)
            }
        }

        return users
    }

    /**
     * Un aviso que se pueda leer para las etiquetas (QA-A5-13).
     *
     * Son **sólo online**: no hay cola, así que sin red la casilla no llega a cambiar. El texto
     * crudo de la excepción no dice eso —y muchas veces es `null`, con lo que no salía nada—.
     */
    /**
     * Desde QA-A13-05 las etiquetas se encolan sin red, así que llegar aquí ya no es «estás
     * offline»: es que el servidor ha dicho que no (tablero compartido sin permiso). El texto crudo
     * de la excepción a veces es nulo, o sea **nada**, y ése era el fallo QA-A5-13.
     */
    private fun mensajeDeEtiqueta(error: Throwable, queFallo: String): String {
        val detalle = error.message?.takeIf { it.isNotBlank() }
        return if (detalle == null) {
            "$queFallo — the server turned it down."
        } else {
            "$queFallo: $detalle"
        }
    }

    fun clearError() {
        _error.value = null
    }

    /** Para fallos que la pantalla detecta por su cuenta (cargar comentarios, actividad…) — F31. */
    fun reportError(message: String) {
        _error.value = message
    }

    fun syncCurrentBoard() {
        val boardId = _boardId.value ?: return
        viewModelScope.launch {
            loadBoardUseCase(boardId, forceRefresh = true)
        }
    }

    fun renameStack(stackId: Int, newTitle: String) {
        val boardId = _boardId.value ?: return
        // The Deck API requires both title and order on PUT requests
        val currentOrder = _stacks.value.find { it.id == stackId }?.order

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.updateStack(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        title = newTitle,
                        order = currentOrder
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId, forceRefresh = true)
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error renaming stack"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun archiveAllCardsInStack(stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val stack = _stacks.value.find { it.id == stackId }
                    if (stack != null) {
                        // COMMON-20: el resultado de cada archivado se tiraba. Si el servidor
                        // rechazaba la mitad —permisos en un tablero compartido, una tarjeta que ya
                        // no existe— el tablero se recargaba y las que quedaban parecían un
                        // capricho de la app. Ahora se cuentan y se dicen.
                        var failed = 0
                        var lastError: String? = null
                        stack.cards.forEach { card ->
                            if (!card.archived) {
                                manageCardsUseCase.archiveCard(
                                    account = account,
                                    boardId = boardId,
                                    stackId = stackId,
                                    cardId = card.id
                                ).onFailure { e ->
                                    failed++
                                    lastError = e.message
                                }
                            }
                        }
                        loadBoardUseCase(boardId, forceRefresh = true)
                        if (failed > 0) {
                            _error.value = "$failed card(s) couldn't be archived" +
                                (lastError?.let { ": $it" } ?: "")
                        }
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun reorderStacks(reorderedStacks: List<Stack>) {
        val boardId = _boardId.value ?: return
        val currentStacks = _stacks.value

        // QA-A5-11: con el buscador puesto, el tablero enseña un SUBCONJUNTO de columnas. Numerar
        // ese subconjunto 0..n-1 deja a las escondidas con sus números viejos y el orden que acaba
        // en el servidor no es ni el de antes ni el que el usuario acaba de dejar. Reordenar pide
        // ver el tablero entero.
        if (reorderedStacks.size != currentStacks.size) {
            _error.value = "Clear the search to reorder lists"
            return
        }

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // El orden entero va a local de una vez ANTES de subir nada. Si no, cada PUT
                    // guardaba su respuesta por separado y la pantalla pasaba por órdenes
                    // intermedios: la columna volvía un instante a su sitio y luego saltaba
                    // (tablet, 2026-10-08).
                    manageStacksUseCase.applyLocalOrder(boardId, reorderedStacks.map { it.id })

                    // Se sube toda columna cuyo `order` no sea ya su posición, no sólo las que se
                    // han movido: los tableros reales traen empates y huecos (0, 0, 999), y una
                    // columna quieta con su número viejo podía empatar con la que llegaba.
                    val currentOrderById = currentStacks.associate { it.id to it.order }

                    // COMMON-20: igual que arriba. Reordenar columnas y que alguna no suba deja
                    // el tablero en un orden que NO es el que el usuario acaba de dejar, y sin el
                    // aviso parece que la app se ha inventado el orden ella sola.
                    var failed = 0
                    var lastError: String? = null
                    reorderedStacks.forEachIndexed { newOrder, stack ->
                        if (currentOrderById[stack.id] != newOrder) {
                            manageStacksUseCase.updateStack(
                                account = account,
                                boardId = boardId,
                                stackId = stack.id,
                                title = stack.title,
                                order = newOrder
                            ).onFailure { e ->
                                failed++
                                lastError = e.message
                            }
                        }
                    }

                    loadBoardUseCase(boardId, forceRefresh = true)
                    if (failed > 0) {
                        _error.value = "$failed list(s) couldn't be reordered" +
                            (lastError?.let { ": $it" } ?: "")
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun deleteStack(stackId: Int) {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageStacksUseCase.deleteStack(
                        account = account,
                        boardId = boardId,
                        stackId = stackId
                    )
                        .onSuccess {
                            loadBoardUseCase(boardId, forceRefresh = true)
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error deleting stack"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun getAvailableBoards(): Flow<List<Board>> {
        return observeBoardsUseCase.observeAvailableBoards()
    }

    /**
     * COMMON-13: si no se pueden leer las listas del tablero, **se dice**. Devolver una lista vacía
     * sin más hacía que el selector de mover/copiar pareciera un tablero sin columnas.
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> {
        return observeBoardsUseCase.getStacksForBoard(boardId)
            .onFailure { e -> _error.value = e.message ?: "Couldn't load the lists for that board" }
            .getOrDefault(emptyList())
    }

    fun moveCardToBoard(
        card: Card,
        sourceBoardId: Int,
        sourceStackId: Int,
        targetBoardId: Int,
        targetStackId: Int
    ) {
        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.moveCardToBoard(
                        account = account,
                        card = card,
                        sourceBoardId = sourceBoardId,
                        sourceStackId = sourceStackId,
                        targetBoardId = targetBoardId,
                        targetStackId = targetStackId
                    )
                        .onSuccess {
                            // No need to refresh the source board: deleteCard is now
                            // optimistic (marks PENDING_DELETE first → Room flow emits
                            // instantly → UI hides the card). The copy path is also
                            // optimistic in createCard. The board view stays consistent
                            // via observeStacks() without an extra forceRefresh call.
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = "Failed to move card: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error moving card: ${e.message}"
            }
        }
    }

    fun copyCardToBoard(
        card: Card,
        targetBoardId: Int,
        targetStackId: Int
    ) {
        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    manageCardsUseCase.copyCardToBoard(
                        account = account,
                        card = card,
                        targetBoardId = targetBoardId,
                        targetStackId = targetStackId
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = "Failed to copy card: ${error.message}"
                        }
                }
            } catch (e: Exception) {
                _error.value = "Error copying card: ${e.message}"
            }
        }
    }

    /**
     * Tirar un cambio pendiente sin subirlo.
     *
     * `BoardsListViewModel` ya tenía su gemelo desde hacía tiempo, pero **ningún sitio lo llamaba**
     * y aquí ni siquiera existía: la hoja de pendientes no ofrecía descartar en Android. Ver
     * `PendingSyncSheet`.
     */
    fun discardPendingOperation(operation: PendingSyncOperation) {
        viewModelScope.launch {
            syncPendingOperationsUseCase.discardPendingOperation(operation)
                .onSuccess {
                    logger.d { "Discarded pending operation: ${operation.type} for ${operation.entityId}" }
                    _boardId.value?.let { loadBoard(it) }
                }
                .onFailure { error ->
                    _error.value = "Failed to discard: ${error.message}"
                }
        }
    }

    fun syncAll() {
        val boardId = _boardId.value ?: return

        viewModelScope.launch {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    _isLoading.value = true
                    _error.value = null

                    syncPendingOperationsUseCase.syncPendingOperations(account)
                        .onSuccess { syncedCount ->
                            logger.d { "✅ Synced $syncedCount operations" }
                            // DATA-2: el drenaje captura la excepción de cada sub-operación con
                            // un logger.e y sigue, así que syncPendingOperations devuelve
                            // Result.success aunque hayan fallado TODAS. El contador `synced` se
                            // queda a 0 y nadie se entera: el usuario cierra el diálogo creyendo
                            // que ha sincronizado. Pasó de verdad el 2026-07-16, con el NAS
                            // devolviendo 429 a las 12 operaciones encoladas.
                            //
                            // Se comprueba lo único que no miente: cuántas quedan pendientes
                            // después. Es el mismo criterio que ya usa Bookmarks.
                            val leftover = syncPendingOperationsUseCase.getPendingSyncCount()
                            if (leftover > 0) {
                                _error.value =
                                    "${countOf(leftover, "change")} could not be synced. They are still queued."
                            }
                            loadBoardUseCase(boardId, forceRefresh = true)
                        }
                        .onFailure { error ->
                            logger.e(error) { "❌ Sync failed" }
                            _error.value = "Sync failed: ${error.message}"
                        }
                } else {
                    _error.value = "No active account found"
                }
            } catch (e: Exception) {
                _error.value = "Error syncing: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun getCardById(cardId: Int): Card? {
        return _stacks.value.flatMap { it.cards }.find { it.id == cardId }
    }

    fun updateCardDueDate(cardId: Int, stackId: Int, dueDate: String?) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        // Patch.Set(dueDate): a null here means "clear the due date", which the
                        // repository must not confuse with "leave it alone".
                        manageCardsUseCase.updateCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            dueDate = Patch.Set(dueDate)
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating due date"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun updateCardStartDate(cardId: Int, stackId: Int, startDate: String?) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    // Patch.Set(startDate): a null here means "clear the start date", which the
                    // repository must not confuse with "leave it alone".
                    manageCardsUseCase.updateCard(
                        account = account,
                        boardId = boardId,
                        stackId = stackId,
                        cardId = cardId,
                        startDate = Patch.Set(startDate)
                    )
                        .onSuccess {
                            _error.value = null
                        }
                        .onFailure { error ->
                            _error.value = error.message ?: "Error updating start date"
                        }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }

    fun updateCardDescription(cardId: Int, stackId: Int, newDescription: String) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            try {
                val account = sessionUseCase.getCurrentSession()
                if (account != null) {
                    val card = _stacks.value
                        .flatMap { it.cards }
                        .find { it.id == cardId }

                    if (card != null) {
                        manageCardsUseCase.updateCard(
                            account = account,
                            boardId = boardId,
                            stackId = stackId,
                            cardId = cardId,
                            description = Patch.Set(newDescription)
                        )
                            .onSuccess {
                                _error.value = null
                            }
                            .onFailure { error ->
                                _error.value = error.message ?: "Error updating description"
                            }
                    } else {
                        _error.value = "Card not found"
                    }
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Unknown error"
            }
        }
    }


    fun assignLabelToCard(stackId: Int, cardId: Int, labelId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            val account = sessionUseCase.getCurrentSession() ?: return@launchCardWrite
            manageCardsUseCase.assignLabel(account, boardId, stackId, cardId, labelId)
                .onFailure { error ->
                    logger.e(error) { "Failed to assign label" }
                    _error.value = mensajeDeEtiqueta(error, "Couldn't add the label")
                }
        }
    }

    fun removeLabelFromCard(stackId: Int, cardId: Int, labelId: Int) {
        val boardId = _boardId.value ?: return

        launchCardWrite {
            val account = sessionUseCase.getCurrentSession() ?: return@launchCardWrite
            manageCardsUseCase.removeLabel(account, boardId, stackId, cardId, labelId)
                .onFailure { error ->
                    logger.e(error) { "Failed to remove label" }
                    _error.value = mensajeDeEtiqueta(error, "Couldn't remove the label")
                }
        }
    }

    suspend fun getCardActivity(cardId: Int): Result<List<Activity>> {
        return manageBoardUseCase.getCardActivity(cardId)
    }

    // Comments operations
    suspend fun getComments(cardId: Int): Result<List<Comment>> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageCommentsUseCase.getComments(account, cardId)
    }

    suspend fun createComment(cardId: Int, message: String, parentId: Int? = null): Result<Comment> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageCommentsUseCase.createComment(account, cardId, message, parentId)
    }

    suspend fun deleteComment(cardId: Int, commentId: Int): Result<Unit> {
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageCommentsUseCase.deleteComment(account, cardId, commentId)
    }

    // Attachments operations
    suspend fun getAttachments(cardId: Int, stackId: Int): Result<List<Attachment>> {
        val boardId = _boardId.value
            ?: return Result.failure(IllegalStateException("No board loaded"))
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageAttachmentsUseCase.getAttachments(account, boardId, stackId, cardId)
    }

    /**
     * Sube un fichero como adjunto de la tarjeta. AND-744: lo estrena el «pegar
     * imagen del portapapeles», pero la ruta sirve para cualquier fichero.
     */
    suspend fun uploadAttachment(
        cardId: Int,
        stackId: Int,
        fileName: String,
        fileData: ByteArray
    ): Result<Attachment> {
        val boardId = _boardId.value
            ?: return Result.failure(IllegalStateException("No board loaded"))
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageAttachmentsUseCase.uploadAttachment(
            account = account,
            boardId = boardId,
            stackId = stackId,
            cardId = cardId,
            fileName = fileName,
            fileData = fileData
        )
    }

    suspend fun deleteAttachment(
        cardId: Int,
        stackId: Int,
        attachmentId: Int,
        type: String = "deck_file"
    ): Result<Unit> {
        val boardId = _boardId.value
            ?: return Result.failure(IllegalStateException("No board loaded"))
        val account = sessionUseCase.getCurrentSession()
            ?: return Result.failure(IllegalStateException("No active session"))
        return manageAttachmentsUseCase.deleteAttachment(account, boardId, stackId, cardId, attachmentId, type)
    }

    companion object {
        /** F32: las tarjetas archivadas sólo vienen del servidor. */
        const val ARCHIVED_NOT_LOADED = "Couldn't load the archived cards — they're only on the server. Check your connection."
        /**
         * El tablero está en la lista pero nunca se han descargado sus tarjetas, y no hay red
         * (COMMON-9). La pantalla lo enseña con «Retry».
         */
        const val BOARD_NOT_DOWNLOADED = "This board hasn't been downloaded yet. Connect and try again."
    }
}

/**
 * Aplica el buscador del tablero a las columnas ya filtradas.
 *
 * Reglas, pensadas para lo que uno espera al teclear:
 * - Si el texto coincide con el **título de la columna**, la columna se enseña **entera**: has
 *   encontrado la lista, no quieres que además te esconda sus tarjetas.
 * - Si no, la columna se queda sólo con las tarjetas que coincidan (título o descripción), y si no
 *   queda ninguna, la columna desaparece del todo. Enseñar columnas vacías al buscar es ruido.
 * - Sin texto, no se toca nada.
 */
private fun applyBoardSearch(stacks: List<Stack>, query: String): List<Stack> {
    val needle = query.trim()
    if (needle.isEmpty()) return stacks
    return stacks.mapNotNull { stack ->
        if (stack.title.contains(needle, ignoreCase = true)) {
            stack
        } else {
            val matching = stack.cards.filter { card ->
                card.title.contains(needle, ignoreCase = true) ||
                    card.description?.contains(needle, ignoreCase = true) == true
            }
            if (matching.isEmpty()) null else stack.copy(cards = matching)
        }
    }
}

data class BoardUiState(
    val board: Board? = null,
    val stacks: List<Stack> = emptyList(),
    /**
     * Las columnas **sin filtrar**, para lo que necesita el tablero entero.
     *
     * QA-A5-11: la hoja de «Reorder lists» recibía `stacks`, que viene filtrado por la búsqueda.
     * Con un texto en el buscador se reordenaba un subconjunto numerándolo 0..n-1, y las columnas
     * escondidas se quedaban con sus números viejos: el orden que acababa en el servidor no era ni
     * el de antes ni el que el usuario acababa de dejar.
     */
    val allStacks: List<Stack> = emptyList(),
    val isLoading: Boolean = true, // Start as true to show loading initially
    val error: String? = null,
    val showArchivedCards: Boolean = false,
    val showCardCoverImages: Boolean = true,
    val isCompactMode: Boolean = false,
    val filterByTags: Set<Label> = emptySet(),
    val filterByUsers: Set<Owner> = emptySet(),
    val filterByStatus: CardFilterStatus = CardFilterStatus.ALL,
    val filterByDueDate: DueDateFilter = DueDateFilter.ALL,
    val hasActiveFilters: Boolean = false,
    /** Texto del buscador del tablero (vacío = sin buscar). */
    val boardSearchQuery: String = "",
    /** Reactive filter-badge count (M11): derived in the uiState combine so the
     * badge recomposes when filters change, unlike the plain getter. */
    val activeFiltersCount: Int = 0,
    val initialLoadComplete: Boolean = false,
    val stacksReady: Boolean = false // True when stacks for current board have loaded
)

data class BoardFilters(
    val tags: Set<Label>,
    val users: Set<Owner>,
    val status: CardFilterStatus,
    val dueDate: DueDateFilter,
    /** Texto del buscador del tablero; viaja con los filtros porque se aplica junto a ellos. */
    val searchQuery: String = ""
)

data class BoardPreferences(
    val showArchived: Boolean,
    val showCoverImages: Boolean,
    val isCompact: Boolean
)

data class LoadingState(
    val isLoading: Boolean,
    val error: String?,
    // Sin `initialLoadComplete`: va con el tablero en `BoardLoad` (ver `_boardLoad`).
    val stacksReady: Boolean,
    val apiLoadComplete: Boolean
)
