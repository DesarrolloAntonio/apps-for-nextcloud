package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardTabsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.FilterPanel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardDisplayOptionsMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditCardTitleDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.MoveCopyCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.RenameStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteStackConfirmationDialog
import org.koin.compose.koinInject
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.getIconForType
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardContentViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardWorkspaceScreen(
    boardId: Int,
    boardContentViewModel: BoardContentViewModel,
    onBackClick: () -> Unit,
    onNavigateToCardDetails: (boardId: Int, cardId: Int) -> Unit = { _, _ -> }
) {
    val uiState by boardContentViewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by boardContentViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingSyncItems by boardContentViewModel.pendingSyncItems.collectAsStateWithLifecycle()
    val networkSession: NextcloudNetworkSession = koinInject()
    val sessionInfo = remember { networkSession.getSessionInfo() }

    var showAddStackDialog by remember { mutableStateOf(false) }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showFilterPanel by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<Card?>(null) }
    var moveCopyCard by remember { mutableStateOf<Card?>(null) }
    var renamingStack by remember { mutableStateOf<Stack?>(null) }
    var deletingStack by remember { mutableStateOf<Stack?>(null) }
    var showPendingSyncSheet by remember { mutableStateOf(false) }

    // Card menu actions implementation
    val cardMenuActions = remember(boardId) {
        object : CardMenuActions {
            override fun onCardDetails(card: Card) {
                onNavigateToCardDetails(boardId, card.id)
            }

            override fun onEditTitle(card: Card) {
                editingCard = card
            }

            override fun onAssignToMe(card: Card) {
                boardContentViewModel.assignCurrentUserToCard(card.id, card.stackId)
            }
            
            override fun onUnassignMyself(card: Card) {
                boardContentViewModel.unassignCurrentUserFromCard(card.id, card.stackId)
            }

            override fun onToggleMarkDone(card: Card) {
                val isDone = !card.done.isNullOrEmpty()
                boardContentViewModel.toggleCardDone(card.id, card.stackId, isDone)
            }

            override fun onMoveCopyCard(card: Card) {
                moveCopyCard = card
            }

            override fun onArchiveCard(card: Card) {
                boardContentViewModel.archiveCard(card.id, card.stackId)
            }

            override fun onUnarchiveCard(card: Card) {
                boardContentViewModel.unarchiveCard(card.id, card.stackId)
            }

            override fun onDeleteCard(card: Card) {
                boardContentViewModel.deleteCard(card.id, card.stackId)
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

    // Load the board when the screen is opened
    LaunchedEffect(boardId) {
        boardContentViewModel.loadBoard(boardId)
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradient
        GradientBackground()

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
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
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
                                IconButton(onClick = { showPendingSyncSheet = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudSync,
                                        contentDescription = "Sync pending changes",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }

                        // Filter icon with badge
                        val activeFiltersCount = boardContentViewModel.getActiveFiltersCount()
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
                            IconButton(onClick = { showFilterPanel = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.FilterList,
                                    contentDescription = "Filters",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        // View options menu
                        BoardDisplayOptionsMenu(
                            showArchivedCards = uiState.showArchivedCards,
                            isCompactMode = uiState.isCompactMode,
                            showCardCoverImages = uiState.showCardCoverImages,
                            onToggleArchivedCards = { boardContentViewModel.toggleShowArchivedCards() },
                            onToggleCompactMode = { boardContentViewModel.toggleCompactMode() },
                            onToggleCardCoverImages = { boardContentViewModel.toggleShowCardCoverImages() }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    // Show loading only if we don't have board data yet
                    uiState.isLoading && board == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Only show "Board not found" after initial load is complete and board is still null
                    board == null && uiState.initialLoadComplete -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Board not found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }

                    // Show loading while initial load is not complete and we have no board
                    board == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    else -> {
                        BoardTabsContent(
                            board = board,
                            stacks = uiState.stacks,
                            authHeader = networkSession.getAuthHeader(),
                            serverUrl = sessionInfo.baseUrl,
                            currentUserId = sessionInfo.username,
                            isCompactMode = uiState.isCompactMode,
                            showCardCoverImages = uiState.showCardCoverImages,
                            isDragDropEnabled = true,
                            stacksReady = uiState.stacksReady,
                            onCardClick = { card ->
                                onNavigateToCardDetails(boardId, card.id)
                            },
                            onAddCard = { stack ->
                                selectedStack = stack
                                showAddCardDialog = true
                            },
                            onAddStack = {
                                showAddStackDialog = true
                            },
                            onCardMoved = { card, fromStackId, toStackId, newIndex ->
                                boardContentViewModel.moveCard(card, fromStackId, toStackId, newIndex)
                            },
                            onRenameStack = { stack ->
                                renamingStack = stack
                            },
                            onArchiveAllCards = { stack ->
                                boardContentViewModel.archiveAllCardsInStack(stack.id)
                            },
                            onDeleteStack = { stack ->
                                deletingStack = stack
                            },
                            cardMenuActions = cardMenuActions,
                            onLoadStackImages = { stackId ->
                                boardContentViewModel.loadImagesForStack(stackId)
                            }
                        )
                    }
                }

                // Filter panel bottom sheet
                FilterPanel(
                    isVisible = showFilterPanel,
                    availableTags = allTags,
                    availableUsers = allUsers,
                    selectedTags = uiState.filterByTags,
                    selectedUsers = uiState.filterByUsers,
                    statusFilter = uiState.filterByStatus,
                    dueDateFilter = uiState.filterByDueDate,
                    onToggleTag = { boardContentViewModel.toggleTagFilter(it) },
                    onToggleUser = { boardContentViewModel.toggleUserFilter(it) },
                    onStatusFilterChange = { boardContentViewModel.setStatusFilter(it) },
                    onDueDateFilterChange = { boardContentViewModel.setDueDateFilter(it) },
                    onClearFilters = { boardContentViewModel.clearAllFilters() },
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
                            boardContentViewModel.syncAll()
                            showPendingSyncSheet = false
                        }
                    )
                }
            }
        }
    }

    // Dialogs
    if (showAddStackDialog && board != null) {
        AddStackDialog(
            onDismiss = { showAddStackDialog = false },
            onAdd = { title ->
                boardContentViewModel.createStack(title)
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
                boardContentViewModel.createCard(stack.id, title, description)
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
                boardContentViewModel.updateCardTitle(card, newTitle)
                editingCard = null
            }
        )
    }
    
    // Move/Copy card dialog
    moveCopyCard?.let { card ->
        val availableBoards by boardContentViewModel.getAvailableBoards()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        
        MoveCopyCardDialog(
            card = card,
            currentBoardId = boardId,
            availableBoards = availableBoards,
            onDismiss = {
                moveCopyCard = null
            },
            onMoveCard = { targetBoardId, targetStackId ->
                boardContentViewModel.moveCardToBoard(
                    card = card,
                    sourceBoardId = boardId,
                    sourceStackId = card.stackId,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCard = null
            },
            onCopyCard = { targetBoardId, targetStackId ->
                boardContentViewModel.copyCardToBoard(
                    card = card,
                    targetBoardId = targetBoardId,
                    targetStackId = targetStackId
                )
                moveCopyCard = null
            },
            onLoadBoardStacks = { selectedBoardId ->
                // Load stacks for the selected board
                boardContentViewModel.getStacksForBoard(selectedBoardId)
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
                boardContentViewModel.renameStack(stack.id, newTitle)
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
                boardContentViewModel.deleteStack(stack.id)
                deletingStack = null
            }
        )
    }
}
