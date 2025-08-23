package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddCardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.AddStackDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CardDetailDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import com.desarrollodroide.nextcloudapps.model.deck.Stack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardDetailScreen(
    boardId: Long,
    viewModel: DeckViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isCompactMode by remember { mutableStateOf(false) }
    var showAddStackDialog by remember { mutableStateOf(false) }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    
    LaunchedEffect(boardId) {
        viewModel.selectBoard(boardId)
    }
    
    val board = uiState.selectedBoard
    
    Scaffold(
        topBar = {
            BoardDetailTopBar(
                boardTitle = board?.title ?: "Board",
                isCompactMode = isCompactMode,
                onBackClick = onBackClick,
                onToggleCompactMode = { isCompactMode = !isCompactMode }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { 
                    if (board != null && uiState.boardStacks.isNotEmpty()) {
                        selectedStack = uiState.boardStacks.first()
                        showAddCardDialog = true
                    } else {
                        showAddStackDialog = true
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add"
                )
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
                        CircularProgressIndicator()
                    }
                }
                
                board == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Board not found")
                    }
                }
                
                else -> {
                    BoardContent(
                        board = board,
                        stacks = uiState.boardStacks,
                        isCompactMode = isCompactMode,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardDetailTopBar(
    boardTitle: String,
    isCompactMode: Boolean,
    onBackClick: () -> Unit,
    onToggleCompactMode: () -> Unit
) {
    TopAppBar(
        title = { 
            Text(
                text = boardTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
        },
        actions = {
            IconButton(onClick = { /* TODO: Implement search */ }) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search"
                )
            }
            IconButton(onClick = { /* TODO: Implement filter */ }) {
                Icon(
                    imageVector = Icons.Default.FilterList,
                    contentDescription = "Filter"
                )
            }
            IconButton(onClick = onToggleCompactMode) {
                Icon(
                    imageVector = if (isCompactMode) Icons.Default.ViewAgenda else Icons.Default.ViewColumn,
                    contentDescription = if (isCompactMode) "Normal View" else "Compact View"
                )
            }
            IconButton(onClick = { /* TODO: Board options */ }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More options"
                )
            }
        }
    )
}
