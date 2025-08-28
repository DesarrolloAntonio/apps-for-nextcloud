package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardsList
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.EmptyBoardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckBoardsScreen(
    viewModel: DeckViewModel,
    onBoardClick: (Long) -> Unit,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateBoardDialog by remember { mutableStateOf(false) }
    
    Scaffold(
        containerColor = Color(0xFFFAFAFA),
        topBar = {
            DeckBoardsTopBar(
                onBackClick = onBackClick
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateBoardDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Board",
                    modifier = Modifier.size(24.dp)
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
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                
                uiState.error != null -> {
                    ErrorContent(
                        error = uiState.error!!,
                        onRetry = { viewModel.loadBoards() }
                    )
                }
                
                uiState.boards.isEmpty() -> {
                    EmptyBoardsContent(
                        onCreateBoard = { showCreateBoardDialog = true }
                    )
                }
                
                else -> {
                    BoardsList(
                        boards = uiState.boards,
                        onBoardClick = onBoardClick
                    )
                }
            }
        }
    }
    
    if (showCreateBoardDialog) {
        CreateBoardDialog(
            onDismiss = { showCreateBoardDialog = false },
            onCreate = { title, color ->
                viewModel.createNewBoard(title, color)
                showCreateBoardDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckBoardsTopBar(
    onBackClick: () -> Unit
) {
    CenterAlignedTopAppBar(
        title = { 
            Text(
                text = "Deck",
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF37352F),
                letterSpacing = (-0.01).sp
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color(0xFF37352F)
                )
            }
        },
        actions = {
            IconButton(onClick = { /* TODO: Open settings */ }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color(0xFF37352F).copy(alpha = 0.7f)
                )
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = Color.White
        )
    )
}
