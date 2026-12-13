package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.AnimatedVisibility
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardMemberAvatars
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardActionToolbar
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.FilterPanel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardDisplayOptionsMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardWorkspaceContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditCardTitleDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.MoveCopyCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.RenameStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteStackConfirmationDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.ReorderStacksSheet
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import org.koin.compose.koinInject

/**
 * Workspace pane content for the detail pane in the adaptive layout.
 * Shows the board's stacks and cards with all workspace functionality.
 *
 * @param boardId The ID of the board to display
 * @param viewModel ViewModel for board content
 * @param onCardClick Callback when a card is clicked
 * @param onBackClick Callback when back is pressed
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardWorkspacePaneContent(
    boardId: Int,
    viewModel: BoardContentViewModel,
    onCardClick: (Int) -> Unit,
    onBackClick: (() -> Unit)? = null,
    /** Detalles del tablero (pestañas de etiquetas y compartir). `null` = no se ofrece. */
    onBoardDetailsClick: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle() // AND-754
    val pendingSyncItems by viewModel.pendingSyncItems.collectAsStateWithLifecycle()
    val sessionUseCase: SessionUseCase = koinInject()
    val sessionInfo = remember { sessionUseCase.currentSessionInfo() }
    val authHeader = sessionUseCase.currentSessionInfo()?.authHeader.orEmpty()

    // QA17-06b-01: girar cerraba el diálogo y se llevaba lo tecleado. Lo mismo que en Bookmarks
    // (QA17-05-02): los interruptores y los **ids** se guardan con `rememberSaveable`; la tarjeta o
    // la lista se resuelven del estado, que no es `Parcelable`.
    var showAddStackDialog by rememberSaveable { mutableStateOf(false) }
    var selectedStackId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showAddCardDialog by rememberSaveable { mutableStateOf(false) }
    var showFilterPanel by rememberSaveable { mutableStateOf(false) }
    // Buscador dentro del tablero: barra M3 nativa abajo, SIEMPRE visible, filtrando
    // en vivo — el mismo trato que en iOS, donde `.searchable` a pelo se coloca abajo
    // en el iPhone. La consulta vuelve al ViewModel (`updateBoardSearchQuery`), así que
    // Android e iOS comparten otra vez el filtrado y se ve cómo el tablero se estrecha
    // mientras escribes.
    val searchFieldState = rememberTextFieldState()
    LaunchedEffect(searchFieldState) {
        snapshotFlow { searchFieldState.text.toString() }
            .collect { viewModel.updateBoardSearchQuery(it) }
    }
    // El ViewModel es único para todos los tableros: sin esto el filtro viaja al
    // siguiente tablero que abras (el mismo tropiezo que ya está anotado en iOS).
    DisposableEffect(boardId) {
        onDispose { viewModel.clearBoardSearch() }
    }

    var editingCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var moveCopyCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var renamingStackId by rememberSaveable { mutableStateOf<Int?>(null) }
    var deletingStackId by rememberSaveable { mutableStateOf<Int?>(null) }
    // Borrar una tarjeta desde el tablero llamaba a `deleteCard` **a pelo**, sin preguntar —
    // mientras la MISMA acción en «Upcoming cards» sí confirmaba (`UpcomingCardsPaneContent`).
    // La lista y el tablero también preguntan. Aquí faltaba.
    var deletingCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showPendingSyncSheet by rememberSaveable { mutableStateOf(false) }
    // El buscador ya no vive fijo abajo: lo abre la lupa de la barra de acciones. Si hay algo
    // escrito se queda a la vista pase lo que pase, o no habría forma de deshacer el filtro.
    var showSearchField by rememberSaveable { mutableStateOf(false) }
    var showReorderStacksSheet by rememberSaveable { mutableStateOf(false) }

    val listaPorId: (Int?) -> Stack? = { id -> id?.let { buscado -> uiState.stacks.find { it.id == buscado } } }
    val tarjetaPorId: (Int?) -> Card? = { id ->
        id?.let { buscada -> uiState.stacks.firstNotNullOfOrNull { pila -> pila.cards.find { it.id == buscada } } }
    }

    // Card menu actions implementation
    val cardMenuActions = remember(boardId) {
        object : CardMenuActions {
            override fun onCardDetails(card: Card) {
                onCardClick(card.id)
            }

            override fun onEditTitle(card: Card) {
                editingCardId = card.id
            }

            override fun onAssignToMe(card: Card) {
                viewModel.assignCurrentUserToCard(card.id, card.stackId)
            }

            override fun onUnassignMyself(card: Card) {
                viewModel.unassignCurrentUserFromCard(card.id, card.stackId)
            }

            override fun onToggleMarkDone(card: Card) {
                val isDone = !card.done.isNullOrEmpty()
                viewModel.toggleCardDone(card.id, card.stackId, isDone)
            }

            override fun onMoveCopyCard(card: Card) {
                moveCopyCardId = card.id
            }

            override fun onArchiveCard(card: Card) {
                viewModel.archiveCard(card.id, card.stackId)
            }

            override fun onUnarchiveCard(card: Card) {
                viewModel.unarchiveCard(card.id, card.stackId)
            }

            override fun onDeleteCard(card: Card) {
                deletingCardId = card.id
            }
        }
    }

    // Snackbar state for error messages
    val snackbarHostState = remember { SnackbarHostState() }

    // Show error message when it changes
    LaunchedEffect(uiState.error) {
        uiState.error?.let { errorMessage ->
            // COMMON-9: un tablero nunca descargado y sin red no es un tablero vacío; se dice y se
            // ofrece reintentar (autopass 2026-10-07).
            if (errorMessage == BoardContentViewModel.BOARD_NOT_DOWNLOADED) {
                val result = snackbarHostState.showSnackbar(
                    message = errorMessage,
                    actionLabel = "Retry",
                    duration = SnackbarDuration.Indefinite
                )
                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    viewModel.clearError()
                    viewModel.refresh()
                }
                return@let
            }
            snackbarHostState.showSnackbar(
                message = errorMessage,
                duration = SnackbarDuration.Long
            )
            // F48 (QA 2026-11-13): sin limpiarlo, el mismo fallo repetido (p. ej. «Show archived»
            // sin red, dos veces) dejaba `error` con el mismo valor, el efecto no se relanzaba y el
            // segundo fallo no decía nada.
            viewModel.clearError()
        }
    }

    val board = uiState.board

    // Collect all unique tags and users from cards
    val allTags = remember(uiState.stacks) {
        uiState.stacks
            .flatMap { stack -> stack.cards }
            .flatMap { card -> card.labels ?: emptyList() }
            .distinctBy { it.id }
    }

    val allUsers = remember(uiState.stacks) {
        uiState.stacks
            .flatMap { stack -> stack.cards }
            .flatMap { card -> card.assignedUsers?.map { it.participant } ?: emptyList() }
            .distinctBy { it.uid }
    }

    val backdropBlur = rememberBackdropBlurState()

    // El tablero es el panel de DETALLE de un list-detail scaffold, así que lo que manda es el
    // ancho del panel y no el de la ventana: en una tablet con la lista al lado, el panel puede
    // ser estrecho aunque la pantalla sea enorme. Por encima de 840dp caben las acciones arriba
    // y la barra flotante sobra.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val widePane = maxWidth >= 840.dp
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    snackbar = { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                )
            },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                // AND-754: la barra de progreso va SUPERPUESTA en un Box, no apilada en un Column:
                // así aparecer y desaparecer no cambia la altura del topBar y el tablero no pega un
                // salto de 4dp cada vez que se refresca.
                Column {
                Box {
                TopAppBar(
                    title = {
                        Text(
                            text = board?.title ?: "Board",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (onBackClick != null) {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        // Del lienzo: quién está en el tablero, sin tener que abrir los detalles.
                        BoardMemberAvatars(
                            names = board?.users.orEmpty().map { it.displayname?.takeIf(String::isNotBlank) ?: it.uid },
                            uids = board?.users.orEmpty().map { it.uid },
                            modifier = Modifier.padding(end = 4.dp)
                        )

                        // Pending sync button (conditional). Con los dos paneles a la vista (sin «atrás»)
                        // ya lo pinta la lista de tableros, con lo pendiente de toda la cuenta: aquí
                        // salía el segundo igual (tablet, 2026-10-08).
                        if (pendingSyncCount > 0 && onBackClick != null) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text(text = pendingSyncCount.toString())
                                    }
                                }
                            ) {
                                FilledIconButton(
                                    onClick = { showPendingSyncSheet = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = "Sync pending changes"
                                    )
                                }
                            }
                        }

                        // Add stack button (first action for easy access).
                        // Crear una columna pide `manage`, no basta con `edit`: en un tablero
                        // compartido sin ese permiso el servidor devuelve 403, así que el botón
                        // no se enseña en vez de ofrecer algo que va a fallar.
                        if (widePane && board?.permissions?.manage == true) {
                            FilledIconButton(
                                onClick = { showAddStackDialog = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add stack"
                                )
                            }
                        }

                        // Filter icon with badge (reactive via uiState — M11)
                        val activeFiltersCount = uiState.activeFiltersCount
                        if (widePane) {
                        if (onBoardDetailsClick != null) {
                            FilledIconButton(
                                onClick = onBoardDetailsClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = "Board details"
                                )
                            }
                        }
                        BadgedBox(
                            badge = {
                                if (activeFiltersCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Text(text = activeFiltersCount.toString())
                                    }
                                }
                            }
                        ) {
                            FilledIconButton(
                                onClick = { showFilterPanel = true },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filters"
                                )
                            }
                        }

                        // View options menu (last)
                        BoardDisplayOptionsMenu(
                            showArchivedCards = uiState.showArchivedCards,
                            isCompactMode = uiState.isCompactMode,
                            showCardCoverImages = uiState.showCardCoverImages,
                            onToggleArchivedCards = { viewModel.toggleShowArchivedCards() },
                            onToggleCompactMode = { viewModel.toggleCompactMode() },
                            onToggleCardCoverImages = { viewModel.toggleShowCardCoverImages() },
                            onReorderStacks = if (board?.permissions?.manage == true) {
                                { showReorderStacksSheet = true }
                            } else null,
                            onRefresh = { viewModel.refresh() } // AND-754
                        )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
                if (isRefreshing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                    )
                }
                }

                // Material define la search bar como «un campo persistente y prominente ARRIBA»,
                // y para pantallas grandes manda `DockedSearchBar` en vez de `SearchBar`: la
                // expansión a pantalla completa no tiene sentido en un panel ancho. Además así
                // el panel del tablero se lee igual que el de la lista, que ya tenía su buscador
                // arriba — antes había dos buscadores en la misma pantalla, uno arriba a la
                // izquierda y otro abajo a la derecha.
                //
                // En móvil se queda abajo a propósito: allí manda el alcance del pulgar, y es lo
                // mismo que hace iOS con `.searchable` en el iPhone.
                if (widePane) {
                    BoardDockedSearch(
                        state = searchFieldState,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    )
                }

                }
                }
            },
            bottomBar = {
                // `safeDrawing` de abajo cubre de una vez la barra de gestos y el teclado;
                // poner `navigationBarsPadding()` + `imePadding()` los suma y con el teclado
                // abierto la barra queda flotando.
                Column(
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                    )
                ) {
                    // Con texto escrito el buscador se queda a la vista pase lo que pase: si no,
                    // no habría forma de deshacer el filtro.
                    val searchOpen = showSearchField || searchFieldState.text.isNotEmpty()
                    // En panel ancho el buscador NO va aquí abajo: sube al top bar como
                    // `DockedSearchBar` (ver más arriba). Abajo se queda sólo en móvil.
                    AnimatedVisibility(
                        visible = !widePane && searchOpen,
                        // Entra creciendo desde abajo y se va por donde vino, así que se lee como
                        // que sale de la propia barra de acciones y no como una barra que
                        // aparece de la nada encima.
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            expandFrom = Alignment.Bottom
                        ) + fadeIn(),
                        exit = shrinkVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            shrinkTowards = Alignment.Bottom
                        ) + fadeOut(),
                    ) {
                        BoardSearchInputBar(
                            state = searchFieldState,
                            onClose = { showSearchField = false }
                        )
                    }
                    if (!widePane) {
                        BoardActionToolbar(
                            onSearchClick = { showSearchField = true },
                            onFilterClick = { showFilterPanel = true },
                            activeFiltersCount = uiState.activeFiltersCount,
                            onAddClick = if (board?.permissions?.manage == true) {
                                { showAddStackDialog = true }
                            } else null,
                            onDetailsClick = onBoardDetailsClick,
                            overflow = {
                                BoardDisplayOptionsMenu(
                                    showArchivedCards = uiState.showArchivedCards,
                                    isCompactMode = uiState.isCompactMode,
                                    showCardCoverImages = uiState.showCardCoverImages,
                                    onToggleArchivedCards = { viewModel.toggleShowArchivedCards() },
                                    onToggleCompactMode = { viewModel.toggleCompactMode() },
                                    onToggleCardCoverImages = { viewModel.toggleShowCardCoverImages() },
                                    onReorderStacks = if (board?.permissions?.manage == true) {
                                { showReorderStacksSheet = true }
                            } else null,
                                    onRefresh = { viewModel.refresh() },
                                    plain = true
                                )
                            }
                        )
                    }
                }
            }
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // No top padding here on purpose: the inset is applied
                    // INSIDE `BoardWorkspaceContent` (via its `topPadding`
                    // param) so the Haze source still extends behind the
                    // top bar to give it real content to blur.
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    // Sin margen abajo A PROPÓSITO: la barra de acciones FLOTA y las tarjetas
                    // tienen que pasar por debajo. El hueco para que la última tarjeta pueda
                    // subir por encima de ella va como `contentPadding` de cada columna
                    // (`bottomPadding`), no como margen del contenedor.
                    .backdropBlurSource(backdropBlur)
            ) {
                BoardWorkspaceContent(
                    board = board,
                    topPadding = if (backdropBlur.isSupported) topInset else 0.dp,
                    bottomPadding = paddingValues.calculateBottomPadding(),
                    stacks = uiState.stacks,
                    authHeader = authHeader,
                    serverUrl = sessionInfo?.baseUrl.orEmpty(),
                    currentUserId = sessionInfo?.username.orEmpty(),
                    isLoading = uiState.isLoading,
                    initialLoadComplete = uiState.initialLoadComplete,
                    isCompactMode = uiState.isCompactMode,
                    showCardCoverImages = uiState.showCardCoverImages,
                    stacksReady = uiState.stacksReady,
                    searchQuery = uiState.boardSearchQuery,
                    useHorizontalScroll = true, // Tablet: horizontal scroll with multiple columns
                    columnWidth = 320, // Column width for tablet
                    onCardClick = { card ->
                        onCardClick(card.id)
                    },
                    onAddCard = { stack ->
                        selectedStackId = stack.id
                        showAddCardDialog = true
                    },
                    onAddStack = {
                        showAddStackDialog = true
                    },
                    onCardMoved = { card, fromStackId, toStackId, newIndex ->
                        viewModel.moveCard(card, fromStackId, toStackId, newIndex)
                    },
                    onStacksReordered = { reorderedStacks ->
                        viewModel.reorderStacks(reorderedStacks)
                    },
                    onRenameStack = { stack ->
                        renamingStackId = stack.id
                    },
                    onArchiveAllCards = { stack ->
                        viewModel.archiveAllCardsInStack(stack.id)
                    },
                    onDeleteStack = { stack ->
                        deletingStackId = stack.id
                    },
                    cardMenuActions = cardMenuActions,
                    onLoadStackImages = { stackId ->
                        viewModel.loadImagesForStack(stackId)
                    }
                )

                // 749/678/AND-50: con un campo de texto siempre presente, el pane le
                // regala el foco inicial y el teclado sale solo al entrar al tablero.
                // Este sumidero de 1 dp se lo queda antes.
                FocusSink()

                // Filter panel bottom sheet
                FilterPanel(
                    isVisible = showFilterPanel,
                    availableTags = allTags,
                    availableUsers = allUsers,
                    selectedTags = uiState.filterByTags,
                    selectedUsers = uiState.filterByUsers,
                    statusFilter = uiState.filterByStatus,
                    dueDateFilter = uiState.filterByDueDate,
                    onToggleTag = { viewModel.toggleTagFilter(it) },
                    onToggleUser = { viewModel.toggleUserFilter(it) },
                    onStatusFilterChange = { viewModel.setStatusFilter(it) },
                    onDueDateFilterChange = { viewModel.setDueDateFilter(it) },
                    onClearFilters = { viewModel.clearAllFilters() },
                    onDismiss = { showFilterPanel = false }
                )

                // Pending sync sheet
                if (showPendingSyncSheet) {
                    PendingSyncSheet(
                        isVisible = showPendingSyncSheet,
                        pendingItems = pendingSyncItems,
                        onDismiss = { showPendingSyncSheet = false },
                        onSyncAll = {
                            viewModel.syncAll()
                            showPendingSyncSheet = false
                        },
                        onDiscardItem = { viewModel.discardPendingOperation(it) }
                    )
                }
            }
        }
    }

    // Sheets
    ReorderStacksSheet(
        isVisible = showReorderStacksSheet,
        // QA-A5-11: el tablero entero, no lo que deje ver la búsqueda.
        stacks = uiState.allStacks,
        onDismiss = { showReorderStacksSheet = false },
        onReorderStacks = { reorderedStacks ->
            viewModel.reorderStacks(reorderedStacks)
        }
    )

    // Dialogs
    if (showAddStackDialog && board != null) {
        AddStackDialog(
            onDismiss = { showAddStackDialog = false },
            onAdd = { title ->
                viewModel.createStack(title)
                showAddStackDialog = false
            }
        )
    }

    listaPorId(selectedStackId)?.takeIf { showAddCardDialog }?.let { stack ->
        AddCardDialog(
            stackTitle = stack.title,
            onDismiss = {
                showAddCardDialog = false
                selectedStackId = null
            },
            onAdd = { title, description ->
                viewModel.createCard(stack.id, title, description)
                showAddCardDialog = false
                selectedStackId = null
            }
        )
    }

    tarjetaPorId(editingCardId)?.let { card ->
        EditCardTitleDialog(
            currentTitle = card.title,
            onDismiss = {
                editingCardId = null
            },
            onConfirm = { newTitle ->
                viewModel.updateCardTitle(card, newTitle)
                editingCardId = null
            }
        )
    }

    // Move/Copy card dialog
    tarjetaPorId(moveCopyCardId)?.let { card ->
        val availableBoards by viewModel.getAvailableBoards()
            .collectAsStateWithLifecycle(initialValue = emptyList())

        MoveCopyCardDialog(
            card = card,
            currentBoardId = boardId,
            availableBoards = availableBoards,
            onDismiss = {
                moveCopyCardId = null
            },
            onMoveCard = { targetBoardId, targetStackId ->
                viewModel.moveCardToBoard(
                    card = card,
                    sourceBoardId = boardId,
                    sourceStackId = card.stackId,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCardId = null
            },
            onCopyCard = { targetBoardId, targetStackId ->
                viewModel.copyCardToBoard(
                    card = card,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCardId = null
            },
            onLoadBoardStacks = { selectedBoardId ->
                viewModel.getStacksForBoard(selectedBoardId)
            }
        )
    }

    // Rename stack dialog
    listaPorId(renamingStackId)?.let { stack ->
        RenameStackDialog(
            currentTitle = stack.title,
            onDismiss = {
                renamingStackId = null
            },
            onConfirm = { newTitle ->
                viewModel.renameStack(stack.id, newTitle)
                renamingStackId = null
            }
        )
    }

    // Delete stack confirmation dialog
    listaPorId(deletingStackId)?.let { stack ->
        DeleteStackConfirmationDialog(
            stackTitle = stack.title,
            onDismiss = {
                deletingStackId = null
            },
            onConfirm = {
                viewModel.deleteStack(stack.id)
                deletingStackId = null
            }
        )
    }

    // Delete card confirmation dialog — mismo texto que en «Upcoming cards».
    tarjetaPorId(deletingCardId)?.let { card ->
        AlertDialog(
            onDismissRequest = { deletingCardId = null },
            title = { Text("Delete card") },
            text = { Text("Delete \"${card.title}\"? This can't be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCard(card.id, card.stackId)
                        deletingCardId = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCardId = null }) { Text("Cancel") }
            }
        )
    }
}
}

/**
 * La barra de búsqueda del tablero: pegada abajo y siempre visible, como el
 * `.searchable` nativo de iOS en el iPhone.
 *
 * Usa el campo del componente de búsqueda de Material 3 —`SearchBarDefaults.InputField`—
 * y no el `SearchBar` entero a propósito: `SearchBar` se expande a una superficie de
 * sugerencias que taparía justo lo que aquí queremos ver, el tablero estrechándose
 * mientras escribes. Por eso `expanded = false` y `onExpandedChange` vacío: se queda
 * en su forma de píldora y sólo recoge texto.
 *
 * Abajo y no arriba porque es donde llega el pulgar, y porque el tablero se desplaza
 * en horizontal: una barra atada al scroll vertical aquí no serviría de nada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardDockedSearch(
    state: TextFieldState,
    modifier: Modifier = Modifier
) {
    // `expanded` fijo a false y contenido vacío: el buscador filtra el tablero EN VIVO, no
    // despliega una lista de sugerencias. Lo que se quiere del componente es su forma acoplada
    // y su ancho contenido, no el panel de resultados.
    DockedSearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                state = state,
                onSearch = {},
                expanded = false,
                onExpandedChange = {},
                placeholder = { Text("Search cards and lists") },
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (state.text.isNotEmpty()) {
                        IconButton(
                            onClick = { state.clearText() },
                            modifier = Modifier.testTag("board_search_close")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                }
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier,
        content = {}
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardSearchInputBar(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    /**
     * Qué hacer con la X además de vaciar el campo. En móvil cierra el buscador; en panel ancho
     * es `null`, porque allí el buscador está siempre puesto y no hay nada que cerrar.
     */
    onClose: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // El `InputField` de M3 viene con el contenedor TRANSPARENTE porque, dentro de
        // un `SearchBar`, la superficie la pone el padre. Suelto se veía plano sobre el
        // fondo, así que aquí se le pone la misma envoltura que le pondría el `SearchBar`:
        // su forma y su color de contenedor, ni inventados ni a ojo.
        Surface(
            shape = SearchBarDefaults.inputFieldShape,
            color = SearchBarDefaults.colors().containerColor,
            tonalElevation = SearchBarDefaults.TonalElevation,
            shadowElevation = SearchBarDefaults.ShadowElevation,
            modifier = Modifier.fillMaxWidth()
        ) {
        SearchBarDefaults.InputField(
            state = state,
            onSearch = {},
            expanded = false,
            onExpandedChange = {},
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search cards and lists") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null
                )
            },
            trailingIcon = {
                if (state.text.isNotEmpty() || onClose != null) {
                    IconButton(
                        onClick = {
                            state.clearText()
                            onClose?.invoke()
                        },
                        modifier = Modifier.testTag("board_search_close")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = if (onClose != null) "Close search" else "Clear search"
                        )
                    }
                }
            }
        )
        }
    }
}
