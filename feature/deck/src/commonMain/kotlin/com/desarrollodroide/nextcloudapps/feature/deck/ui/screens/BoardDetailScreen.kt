package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var selectedView by remember { mutableStateOf("Board") }
    var showAddStackDialog by remember { mutableStateOf(false) }
    var selectedStack by remember { mutableStateOf<Stack?>(null) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showNewMenu by remember { mutableStateOf(false) }
    
    LaunchedEffect(boardId) {
        viewModel.selectBoard(boardId)
    }
    
    val board = uiState.selectedBoard
    
    Scaffold(
        topBar = {
            Column {
                BoardDetailTopBar(
                    boardTitle = board?.title ?: "Board",
                    onBackClick = onBackClick,
                    onNewClick = { showNewMenu = !showNewMenu }
                )
                
                // View tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Start
                ) {
                    listOf("Board", "All Tasks", "Calendar").forEach { view ->
                        TextButton(
                            onClick = { selectedView = view },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = if (selectedView == view) 
                                    MaterialTheme.colorScheme.primary 
                                else 
                                    MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = when(view) {
                                    "Board" -> Icons.Default.ViewKanban
                                    "All Tasks" -> Icons.AutoMirrored.Filled.List
                                    "Calendar" -> Icons.Default.CalendarMonth
                                    else -> Icons.Default.ViewKanban
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = view,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    thickness = 0.5.dp
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF5F5F5))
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
                    when (selectedView) {
                        "Board" -> {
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
                        "All Tasks" -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("List view coming soon")
                            }
                        }
                        "Calendar" -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Calendar view coming soon")
                            }
                        }
                    }
                }
            }
            
            // New menu dropdown
            if (showNewMenu) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 56.dp, end = 8.dp)
                ) {
                    Card(
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column {
                            DropdownMenuItem(
                                text = { Text("New Stack", fontSize = 14.sp) },
                                onClick = {
                                    showNewMenu = false
                                    showAddStackDialog = true
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.ViewColumn, 
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                            if (uiState.boardStacks.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("New Card", fontSize = 14.sp) },
                                    onClick = {
                                        showNewMenu = false
                                        selectedStack = uiState.boardStacks.first()
                                        showAddCardDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Add, 
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                            }
                        }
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardDetailTopBar(
    boardTitle: String,
    onBackClick: () -> Unit,
    onNewClick: () -> Unit
) {
    TopAppBar(
        title = { 
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.RocketLaunch,
                    contentDescription = null,
                    tint = Color(0xFFE57373),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = boardTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        actions = {
            Row {
                IconButton(onClick = { /* TODO: Implement filter */ }) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = "Filter",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { /* TODO: Implement search */ }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { /* TODO: Settings */ }) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        modifier = Modifier.size(20.dp)
                    )
                }
                
                Spacer(modifier = Modifier.width(4.dp))
                
                Button(
                    onClick = onNewClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text("New", fontSize = 14.sp)
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}
