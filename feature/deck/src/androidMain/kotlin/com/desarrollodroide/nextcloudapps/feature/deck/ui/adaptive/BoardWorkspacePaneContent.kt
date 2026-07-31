package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.ReorderStacksSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.getIconForType
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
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
    onBackClick: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle() // AND-754
    val pendingSyncItems by viewModel.pendingSyncItems.collectAsStateWithLifecycle()
    val networkSession: NextcloudNetworkSession = koinInject()
    val sessionInfo = remember { networkSession.getSessionInfo() }

    var showAddStackDialog by remember { mutableStateOf(false) }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showFilterPanel by remember { mutableStateOf(false) }
    // Buscador dentro del tablero, igual que en el móvil.
    var showBoardSearch by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<Card?>(null) }
    var moveCopyCard by remember { mutableStateOf<Card?>(null) }
    var renamingStack by remember { mutableStateOf<Stack?>(null) }
    var deletingStack by remember { mutableStateOf<Stack?>(null) }
    var showPendingSyncSheet by remember { mutableStateOf(false) }
    var showReorderStacksSheet by remember { mutableStateOf(false) }

    // Card menu actions implementation
    val cardMenuActions = remember(boardId) {
        object : CardMenuActions {
            override fun onCardDetails(card: Card) {
                onCardClick(card.id)
            }

            override fun onEditTitle(card: Card) {
                editingCard = card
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
                moveCopyCard = card
            }

            override fun onArchiveCard(card: Card) {
                viewModel.archiveCard(card.id, card.stackId)
            }

            override fun onUnarchiveCard(card: Card) {
                viewModel.unarchiveCard(card.id, card.stackId)
            }

            override fun onDeleteCard(card: Card) {
                viewModel.deleteCard(card.id, card.stackId)
            }
        }
    }

    // Snackbar state for error messages
    val snackbarHostState = remember { SnackbarHostState() }

    // Show error message when it changes
    LaunchedEffect(uiState.error) {
        uiState.error?.let { errorMessage ->
            snackbarHostState.showSnackbar(
                message = errorMessage,
                duration = SnackbarDuration.Long
            )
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
                        // Cerrar la búsqueda limpia el texto: si no, el tablero se quedaría
                        // filtrado con la lupa apagada, que es un filtro invisible.
                        FilledIconButton(
                            onClick = {
                                if (showBoardSearch) viewModel.clearBoardSearch()
                                showBoardSearch = !showBoardSearch
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = if (showBoardSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = if (showBoardSearch) "Close search" else "Search cards and lists"
                            )
                        }

                        // Pending sync button (conditional)
                        if (pendingSyncCount > 0) {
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

                        // Add stack button (first action for easy access)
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

                        // Filter icon with badge (reactive via uiState — M11)
                        val activeFiltersCount = uiState.activeFiltersCount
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
                            onReorderStacks = { showReorderStacksSheet = true },
                            onRefresh = { viewModel.refresh() } // AND-754
                        )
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

                // AND-743: la búsqueda del tablero vivía DENTRO del `title` del TopAppBar, o sea
                // en el hueco que queda entre la flecha de atrás y cuatro botones de acción: unos
                // pocos centímetros, sin fondo, sin lupa y sin botón de borrar. De ahí lo de
                // "es minúsculo" y "no parece una barra de search". Se saca abajo, a ancho
                // completo, con la misma forma y el mismo `surfaceContainer` que las barras de
                // Notes, News y la lista de tableros — que es "lo nativo mejor" que ya teníamos en
                // casa. Además el título del tablero deja de desaparecer al buscar.
                if (showBoardSearch) {
                    TextField(
                        value = uiState.boardSearchQuery,
                        onValueChange = { viewModel.updateBoardSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        placeholder = {
                            Text(
                                text = "Search cards and lists",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        trailingIcon = {
                            if (uiState.boardSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateBoardSearchQuery("") }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Clear,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(28.dp),
                        singleLine = true
                    )
                }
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
                    .backdropBlurSource(backdropBlur)
            ) {
                BoardWorkspaceContent(
                    board = board,
                    topPadding = if (backdropBlur.isSupported) topInset else 0.dp,
                    stacks = uiState.stacks,
                    authHeader = networkSession.getAuthHeader(),
                    serverUrl = sessionInfo.baseUrl,
                    currentUserId = sessionInfo.username,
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
                        selectedStack = stack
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
                        renamingStack = stack
                    },
                    onArchiveAllCards = { stack ->
                        viewModel.archiveAllCardsInStack(stack.id)
                    },
                    onDeleteStack = { stack ->
                        deletingStack = stack
                    },
                    cardMenuActions = cardMenuActions,
                    onLoadStackImages = { stackId ->
                        viewModel.loadImagesForStack(stackId)
                    }
                )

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
                    val displayItems = remember(pendingSyncItems) {
                        pendingSyncItems.map { operation ->
                            PendingSyncItem(
                                type = operation.type,
                                title = operation.title,
                                description = operation.description,
                                icon = getIconForType(operation.type)
                            )
                        }
                    }

                    PendingSyncSheet(
                        isVisible = showPendingSyncSheet,
                        pendingItems = displayItems,
                        onDismiss = { showPendingSyncSheet = false },
                        onSyncAll = {
                            viewModel.syncAll()
                            showPendingSyncSheet = false
                        }
                    )
                }
            }
        }
    }

    // Sheets
    ReorderStacksSheet(
        isVisible = showReorderStacksSheet,
        stacks = uiState.stacks,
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

    selectedStack?.takeIf { showAddCardDialog }?.let { stack ->
        AddCardDialog(
            stackTitle = stack.title,
            onDismiss = {
                showAddCardDialog = false
                selectedStack = null
            },
            onAdd = { title, description ->
                viewModel.createCard(stack.id, title, description)
                showAddCardDialog = false
                selectedStack = null
            }
        )
    }

    editingCard?.let { card ->
        EditCardTitleDialog(
            currentTitle = card.title,
            onDismiss = {
                editingCard = null
            },
            onConfirm = { newTitle ->
                viewModel.updateCardTitle(card, newTitle)
                editingCard = null
            }
        )
    }

    // Move/Copy card dialog
    moveCopyCard?.let { card ->
        val availableBoards by viewModel.getAvailableBoards()
            .collectAsStateWithLifecycle(initialValue = emptyList())

        MoveCopyCardDialog(
            card = card,
            currentBoardId = boardId,
            availableBoards = availableBoards,
            onDismiss = {
                moveCopyCard = null
            },
            onMoveCard = { targetBoardId, targetStackId ->
                viewModel.moveCardToBoard(
                    card = card,
                    sourceBoardId = boardId,
                    sourceStackId = card.stackId,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCard = null
            },
            onCopyCard = { targetBoardId, targetStackId ->
                viewModel.copyCardToBoard(
                    card = card,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCard = null
            },
            onLoadBoardStacks = { selectedBoardId ->
                viewModel.getStacksForBoard(selectedBoardId)
            }
        )
    }

    // Rename stack dialog
    renamingStack?.let { stack ->
        RenameStackDialog(
            currentTitle = stack.title,
            onDismiss = {
                renamingStack = null
            },
            onConfirm = { newTitle ->
                viewModel.renameStack(stack.id, newTitle)
                renamingStack = null
            }
        )
    }

    // Delete stack confirmation dialog
    deletingStack?.let { stack ->
        DeleteStackConfirmationDialog(
            stackTitle = stack.title,
            onDismiss = {
                deletingStack = null
            },
            onConfirm = {
                viewModel.deleteStack(stack.id)
                deletingStack = null
            }
        )
    }
}
