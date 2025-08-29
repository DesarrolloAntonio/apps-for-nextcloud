package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.BoardCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.CustomFloatingActionButton
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.EmptyBoardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Board
import kotlinx.coroutines.delay
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun DeckListBoardsScreen(
    viewModel: DeckViewModel,
    onBoardClick: (Long) -> Unit,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateBoardDialog by remember { mutableStateOf(false) }
    
    DeckListBoardsContent(
        boards = uiState.boards,
        searchQuery = uiState.searchQuery,
        isLoading = uiState.isLoading,
        error = uiState.error,
        showCreateBoardDialog = showCreateBoardDialog,
        onSearchQueryChange = { viewModel.updateSearchQuery(it) },
        onBoardClick = onBoardClick,
        onBackClick = onBackClick,
        onAddBoardClick = { showCreateBoardDialog = true },
        onCreateBoardDismiss = { showCreateBoardDialog = false },
        onCreateBoard = { title, color ->
            viewModel.createNewBoard(title, color)
            showCreateBoardDialog = false
        },
        onRetry = { viewModel.loadBoards() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeckListBoardsContent(
    boards: List<Board>,
    searchQuery: String,
    isLoading: Boolean,
    error: String?,
    showCreateBoardDialog: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onBoardClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    onAddBoardClick: () -> Unit,
    onCreateBoardDismiss: () -> Unit,
    onCreateBoard: (String, String) -> Unit,
    onRetry: () -> Unit
) {
    // State to track scroll and show/hide FAB
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableStateOf(0) }
    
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
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Boards",
                                fontWeight = FontWeight.Bold,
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
                            IconButton(onClick = { /* TODO: Navigate to settings */ }) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    )
                    
                    // Search bar
                    TextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp),
                        placeholder = { 
                            Text(
                                text = "Search boards...",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            ) 
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(28.dp),
                        singleLine = true
                    )
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = showFab && !isLoading && error == null,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it * 2 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it * 2 })
                ) {
                    FloatingActionButton(
                        onClick = onAddBoardClick,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Board"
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
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    
                    error != null -> {
                        ErrorContent(
                            error = error,
                            onRetry = onRetry
                        )
                    }
                    
                    boards.isEmpty() -> {
                        EmptyBoardsContent(
                            onCreateBoard = onAddBoardClick
                        )
                    }
                    
                    else -> {
                        // Create a LazyListState to track scroll
                        val listState = rememberLazyListState()
                        
                        // Track scroll direction to show/hide FAB
                        LaunchedEffect(listState.firstVisibleItemScrollOffset) {
                            val currentOffset = listState.firstVisibleItemScrollOffset
                            
                            // Only hide/show if we've scrolled a meaningful amount
                            if (kotlin.math.abs(currentOffset - previousScrollOffset) > 10) {
                                // Show FAB when scrolling up or at the top
                                showFab = currentOffset < previousScrollOffset || 
                                         listState.firstVisibleItemIndex == 0
                                previousScrollOffset = currentOffset
                            }
                        }
                        
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 16.dp,
                                bottom = 80.dp // Add padding for FAB
                            )
                        ) {
                            // Próximas tarjetas card
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                        .clickable { /* TODO: Navigate to upcoming tasks */ },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    elevation = CardDefaults.cardElevation(
                                        defaultElevation = 2.dp
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "Próximas tarjetas",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "Ver todas las tarjetas próximas",
                                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                            
                            // Lista de boards con animaciones
                            items(
                                items = boards.filter { !it.archived },
                                key = { it.id }
                            ) { board ->
                                val isVisible = remember(searchQuery, board) {
                                    searchQuery.isEmpty() || 
                                    board.title.contains(searchQuery, ignoreCase = true)
                                }
                                
                                AnimatedVisibility(
                                    visible = isVisible,
                                    enter = fadeIn() + slideInVertically(
                                        initialOffsetY = { -it / 4 }
                                    ),
                                    exit = fadeOut() + slideOutVertically(
                                        targetOffsetY = { -it / 4 }
                                    ),
                                    modifier = Modifier.padding(bottom = 12.dp)
                                ) {
                                    BoardCard(
                                        board = board,
                                        onClick = { onBoardClick(board.id) },
                                        onMenuClick = { /* TODO: Show board menu */ }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    
    if (showCreateBoardDialog) {
        CreateBoardDialog(
            onDismiss = onCreateBoardDismiss,
            onCreate = onCreateBoard
        )
    }
}

@Preview
@Composable
internal fun DeckListBoardsContentPreview() {
    MaterialTheme {
        DeckListBoardsContent(
            boards = listOf(
                DeckPreviewData.sampleBoard,
                DeckPreviewData.sampleBoardLongTitle,
                DeckPreviewData.sampleBoard.copy(
                    id = 4,
                    title = "Team Collaboration",
                    color = "#46ba61",
                    users = listOf(
                        DeckPreviewData.sampleOwner2,
                        DeckPreviewData.sampleOwner3
                    )
                )
            ),
            searchQuery = "",
            isLoading = false,
            error = null,
            showCreateBoardDialog = false,
            onSearchQueryChange = {},
            onBoardClick = {},
            onBackClick = {},
            onAddBoardClick = {},
            onCreateBoardDismiss = {},
            onCreateBoard = { _, _ -> },
            onRetry = {}
        )
    }
}
