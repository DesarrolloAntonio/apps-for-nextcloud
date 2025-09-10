package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.FilterPanel
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.ViewMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDetailDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Stack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardWorkspaceScreen(
    boardId: Long,
    viewModel: DeckViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddStackDialog by remember { mutableStateOf(false) }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showFilterPanel by remember { mutableStateOf(false) }
    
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
    
    LaunchedEffect(boardId) {
        viewModel.selectBoard(boardId)
    }
    
    val board = uiState.selectedBoard
    
    // Collect all unique tags and users from cards
    val allTags = remember(uiState.boardStacks) {
        uiState.boardStacks
            .flatMap { stack -> stack.cards }
            .flatMap { card -> card.labels ?: emptyList() }
            .distinctBy { it.id }
    }
    
    val allUsers = remember(uiState.boardStacks) {
        uiState.boardStacks
            .flatMap { stack -> stack.cards }
            .flatMap { card -> card.assignedUsers?.map { it.participant } ?: emptyList() }
            .distinctBy { it.uid }
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradients
        GradientBackground()
        
        // Bottom gradient
        BottomGradientBackground(
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        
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
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        // View options menu
                        ViewMenu(
                            showArchivedCards = uiState.showArchivedCards,
                            isCompactMode = uiState.isCompactMode,
                            showCardCoverImages = uiState.showCardCoverImages,
                            hasActiveFilters = viewModel.hasActiveFilters(),
                            onToggleArchivedCards = { viewModel.toggleShowArchivedCards() },
                            onToggleCompactMode = { viewModel.toggleCompactMode() },
                            onToggleCardCoverImages = { viewModel.toggleShowCardCoverImages() },
                            onOpenFilters = { showFilterPanel = true }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            },
            floatingActionButton = {
                // Always visible FAB - no animations based on scroll
                if (!uiState.isLoading && board != null) {
                    FloatingActionButton(
                        onClick = { showAddStackDialog = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Stack"
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    
                    board == null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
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
                    
                    else -> {
                        BoardContent(
                            board = board,
                            stacks = uiState.boardStacks,
                            isCompactMode = uiState.isCompactMode,
                            showArchivedCards = uiState.showArchivedCards,
                            showCardCoverImages = uiState.showCardCoverImages,
                            filterByTags = uiState.filterByTags,
                            filterByUsers = uiState.filterByUsers,
                            filterByStatus = uiState.filterByStatus,
                            filterByDueDate = uiState.filterByDueDate,
                            isDragDropEnabled = true,
                            onCardClick = { card ->
                                viewModel.selectCard(card)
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
                    onToggleTag = { viewModel.toggleTagFilter(it) },
                    onToggleUser = { viewModel.toggleUserFilter(it) },
                    onStatusFilterChange = { viewModel.setStatusFilter(it) },
                    onDueDateFilterChange = { viewModel.setDueDateFilter(it) },
                    onClearFilters = { viewModel.clearAllFilters() },
                    onDismiss = { showFilterPanel = false }
                )
            }
        }
    }
    
    // Dialogs
    if (showAddStackDialog && board != null) {
        AddStackDialog(
            onDismiss = { showAddStackDialog = false },
            onAdd = { title ->
                viewModel.createNewStack(board.id, title)
                showAddStackDialog = false
            }
        )
    }
    
    if (showAddCardDialog && selectedStack != null) {
        AddCardDialog(
            stackTitle = selectedStack!!.title,
            onDismiss = { 
                showAddCardDialog = false
                selectedStack = null
            },
            onAdd = { title, description ->
                viewModel.createNewCard(selectedStack!!.id, title, description)
                showAddCardDialog = false
                selectedStack = null
            }
        )
    }
    
    // Show card detail if selected
    uiState.selectedCard?.let { card ->
        CardDetailDialog(
            card = card,
            onDismiss = { viewModel.clearSelectedCard() }
        )
    }
}
