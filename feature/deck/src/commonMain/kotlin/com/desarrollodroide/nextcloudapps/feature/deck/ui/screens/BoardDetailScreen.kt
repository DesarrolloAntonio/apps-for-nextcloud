package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDetailDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Stack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardDetailScreen(
    boardId: Long,
    viewModel: DeckViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddStackDialog by remember { mutableStateOf(false) }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showDropdownMenu by remember { mutableStateOf(false) }
    var showCloneBoardDialog by remember { mutableStateOf(false) }
    var showEditBoardDialog by remember { mutableStateOf(false) }
    
    LaunchedEffect(boardId) {
        viewModel.selectBoard(boardId)
    }
    
    val board = uiState.selectedBoard
    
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
                        IconButton(onClick = { showDropdownMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        
                        BoardDropdownMenu(
                            expanded = showDropdownMenu,
                            onDismiss = { showDropdownMenu = false },
                            onMenuAction = { action ->
                                when (action) {
                                    BoardMenuAction.Details -> {
                                        // Navigate to details screen
                                    }
                                    BoardMenuAction.Edit -> {
                                        showEditBoardDialog = true
                                    }
                                    BoardMenuAction.Clone -> {
                                        showCloneBoardDialog = true
                                    }
                                    BoardMenuAction.Archive -> {
                                        // Handle archive
                                        viewModel.archiveBoard(boardId)
                                    }
                                    BoardMenuAction.Export -> {
                                        // Handle export
                                    }
                                    BoardMenuAction.ToggleReminders -> {
                                        // Handle toggle reminders
                                    }
                                    BoardMenuAction.Delete -> {
                                        // Handle delete
                                        viewModel.deleteBoard(boardId)
                                        onBackClick()
                                    }
                                }
                            }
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
                            isCompactMode = false,
                            onCardClick = { card ->
                                viewModel.selectCard(card)
                            },
                            onAddCard = { stack ->
                                selectedStack = stack
                                showAddCardDialog = true
                            },
                            onAddStack = {
                                showAddStackDialog = true
                            }
                        )
                    }
                }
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
    
    // Clone board dialog
    if (showCloneBoardDialog && board != null) {
        CloneBoardDialog(
            boardTitle = board.title,
            onDismiss = { showCloneBoardDialog = false },
            onClone = { options ->
                viewModel.cloneBoard(boardId, options)
                showCloneBoardDialog = false
            }
        )
    }
    
    // Edit board dialog
    if (showEditBoardDialog && board != null) {
        EditBoardDialog(
            currentTitle = board.title,
            onDismiss = { showEditBoardDialog = false },
            onConfirm = { newTitle ->
                viewModel.updateBoard(board.copy(title = newTitle))
                showEditBoardDialog = false
            }
        )
    }
}
