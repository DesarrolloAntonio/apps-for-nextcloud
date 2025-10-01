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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.EmptyBoardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteBoardConfirmationDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.getIconForType
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.BoardsListViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Board
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun BoardListScreen(
    viewModel: BoardsListViewModel,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingSyncOperations by viewModel.pendingSyncItems.collectAsStateWithLifecycle()
    var showCreateBoardDialog by remember { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<Board?>(null) }
    var cloningBoard by remember { mutableStateOf<Board?>(null) }
    var boardToDelete by remember { mutableStateOf<Board?>(null) }
    var showPendingSyncSheet by remember { mutableStateOf(false) }

    var showExportMessage by remember { mutableStateOf(false) }
    var showToggleRemindersMessage by remember { mutableStateOf(false) }
    
    // Convert PendingSyncOperation to PendingSyncItem
    val pendingSyncItems = remember(pendingSyncOperations) {
        pendingSyncOperations.map { operation ->
            PendingSyncItem(
                type = operation.type,
                title = operation.title,
                description = operation.description,
                icon = getIconForType(operation.type)
            )
        }
    }
    
    // Create set of board IDs that have pending sync
    val boardsWithPendingSync = remember(pendingSyncOperations) {
        pendingSyncOperations
            .filter { it.type.name.startsWith("BOARD_") }
            .map { it.entityId }
            .toSet()
    }
    
    // Load boards when entering this screen
    LaunchedEffect(Unit) {
        viewModel.loadBoards()
    }
    
    DeckListBoardsContent(
        boards = uiState.boards,
        searchQuery = uiState.searchQuery,
        isLoading = uiState.isLoading,
        error = uiState.error,
        showArchived = uiState.showArchived,
        pendingSyncCount = pendingSyncCount,
        boardsWithPendingSync = boardsWithPendingSync,
        showCreateBoardDialog = showCreateBoardDialog,
        editingBoard = editingBoard,
        cloningBoard = cloningBoard,
        boardToDelete = boardToDelete,
        showExportMessage = showExportMessage,
        showToggleRemindersMessage = showToggleRemindersMessage,
        showPendingSyncSheet = showPendingSyncSheet,
        pendingSyncItems = pendingSyncItems,
        onSearchQueryChange = { viewModel.updateSearchQuery(it) },
        onToggleShowArchived = { viewModel.toggleShowArchived() },
        onBoardClick = onBoardClick,
        onBackClick = onBackClick,
        onAddBoardClick = { showCreateBoardDialog = true },
        onPendingSyncClick = { showPendingSyncSheet = true },
        onPendingSyncDismiss = { showPendingSyncSheet = false },
        onSyncAll = { 
            viewModel.loadBoards()
            showPendingSyncSheet = false
        },
        onCreateBoardDismiss = { showCreateBoardDialog = false },
        onCreateBoard = { title, color ->
            viewModel.createNewBoard(title, color)
            showCreateBoardDialog = false
        },
        onEditBoardDismiss = { editingBoard = null },
        onEditBoard = { board, newTitle ->
            viewModel.updateBoardTitle(board.id, newTitle)
            editingBoard = null
        },
        onCloneBoardDismiss = { cloningBoard = null },
        onCloneBoard = { board, options ->
            viewModel.cloneBoard(board.id, options)
            cloningBoard = null
        },
        onDeleteBoardDismiss = { boardToDelete = null },
        onDeleteBoardConfirm = {
            boardToDelete?.let { board ->
                viewModel.deleteBoard(board.id)
            }
            boardToDelete = null
        },
        onExportMessageDismiss = { showExportMessage = false },
        onToggleRemindersMessageDismiss = { showToggleRemindersMessage = false },
        onRetry = { viewModel.loadBoards() },
        onBoardMenuAction = { board, action ->
            when (action) {
                BoardMenuAction.Details -> onBoardClick(board.id) // Navigate to BoardWorkspaceScreen
                BoardMenuAction.ShowDetails -> onBoardDetailsClick(board.id) // Navigate to BoardDetailsScreen
                BoardMenuAction.Edit -> editingBoard = board
                BoardMenuAction.Clone -> cloningBoard = board
                BoardMenuAction.Archive -> viewModel.archiveBoard(board.id)
                BoardMenuAction.Unarchive -> viewModel.unarchiveBoard(board.id)
                BoardMenuAction.Delete -> boardToDelete = board
                BoardMenuAction.Export -> showExportMessage = true
                BoardMenuAction.ToggleReminders -> showToggleRemindersMessage = true
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeckListBoardsContent(
    boards: List<Board>,
    searchQuery: String,
    isLoading: Boolean,
    error: String?,
    showArchived: Boolean,
    pendingSyncCount: Int,
    boardsWithPendingSync: Set<Int>,
    showCreateBoardDialog: Boolean,
    editingBoard: Board?,
    cloningBoard: Board?,
    boardToDelete: Board?,
    showExportMessage: Boolean,
    showToggleRemindersMessage: Boolean,
    showPendingSyncSheet: Boolean,
    pendingSyncItems: List<PendingSyncItem>,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowArchived: () -> Unit,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onAddBoardClick: () -> Unit,
    onPendingSyncClick: () -> Unit,
    onPendingSyncDismiss: () -> Unit,
    onSyncAll: () -> Unit,
    onCreateBoardDismiss: () -> Unit,
    onCreateBoard: (String, String) -> Unit,
    onEditBoardDismiss: () -> Unit,
    onEditBoard: (Board, String) -> Unit,
    onCloneBoardDismiss: () -> Unit,
    onCloneBoard: (Board, CloneBoardOptions) -> Unit,
    onDeleteBoardDismiss: () -> Unit,
    onDeleteBoardConfirm: () -> Unit,
    onExportMessageDismiss: () -> Unit,
    onToggleRemindersMessageDismiss: () -> Unit,
    onRetry: () -> Unit,
    onBoardMenuAction: (Board, BoardMenuAction) -> Unit
) {
    // State to track scroll and show/hide FAB
    var showFab by remember { mutableStateOf(true) }
    var previousScrollOffset by remember { mutableStateOf(0) }
    
    // State for pull to refresh
    var isRefreshing by remember { mutableStateOf(false) }
    
    // Handle refresh completion
    LaunchedEffect(isLoading) {
        if (!isLoading) {
            isRefreshing = false
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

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
            snackbarHost = { SnackbarHost(snackbarHostState) },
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
                            // Pending sync count button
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
                                    IconButton(onClick = onPendingSyncClick) {
                                        Icon(
                                            imageVector = Icons.Default.CloudSync,
                                            contentDescription = "Pending sync",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                            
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
                    visible = showFab && error == null,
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
                LaunchedEffect(error, boards) {
                    if (error != null && boards.isNotEmpty()) {
                        snackbarHostState.showSnackbar(error)
                    }
                }

                when {
                    error != null && boards.isEmpty() -> {
                        ErrorContent(
                            error = error,
                            onRetry = onRetry
                        )
                    }
                    boards.isEmpty() && isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    
                    boards.isEmpty() -> {
                        EmptyBoardsContent(
                            onCreateBoard = onAddBoardClick
                        )
                    }
                    
                    else -> {
                        // Separate active and archived boards
                        val activeBoards = boards.filter { !it.archived }
                        val archivedBoards = boards.filter { it.archived }
                        
                        // Create a LazyListState to track scroll
                        val listState = rememberLazyListState()
                        
                        // Pull to refresh state
                        val pullToRefreshState = rememberPullToRefreshState()
                        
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
                        
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                isRefreshing = true
                                onRetry()
                            },
                            state = pullToRefreshState,
                            modifier = Modifier.fillMaxSize()
                        ) {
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
                            // Upcoming cards card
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
                                                text = "Upcoming cards",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "View all upcoming cards",
                                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                            
                            // Active boards
                            items(
                                items = activeBoards,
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
                                        onMenuClick = { action ->
                                            onBoardMenuAction(board, action)
                                        },
                                        hasPendingSync = boardsWithPendingSync.contains(board.id)
                                    )
                                }
                            }
                            
                            // Archived boards section
                            if (archivedBoards.isNotEmpty()) {
                                item {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .clickable { onToggleShowArchived() },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.secondary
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
                                                imageVector = if (showArchived) 
                                                    Icons.Default.ExpandLess 
                                                else 
                                                    Icons.Default.ExpandMore,
                                                contentDescription = if (showArchived) "Collapse" else "Expand",
                                                tint = MaterialTheme.colorScheme.onSecondary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Icon(
                                                imageVector = Icons.Default.Archive,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "Archived boards",
                                                    color = MaterialTheme.colorScheme.onSecondary,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "${archivedBoards.size} ${if (archivedBoards.size == 1) "board" else "boards"}",
                                                    color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.8f),
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                                
                                // Show archived boards if expanded
                                if (showArchived) {
                                    items(
                                        items = archivedBoards,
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
                                                onMenuClick = { action ->
                                                    onBoardMenuAction(board, action)
                                                },
                                                isArchived = true,
                                                hasPendingSync = boardsWithPendingSync.contains(board.id)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        } // End of PullToRefreshBox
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
    
    editingBoard?.let { board ->
        EditBoardDialog(
            currentTitle = board.title,
            onDismiss = onEditBoardDismiss,
            onConfirm = { newTitle ->
                onEditBoard(board, newTitle)
            }
        )
    }
    
    cloningBoard?.let { board: Board ->
        CloneBoardDialog(
            boardTitle = board.title,
            onDismiss = onCloneBoardDismiss,
            onClone = { options: CloneBoardOptions ->
                onCloneBoard(board, options)
            }
        )
    }
    
    boardToDelete?.let { board ->
        DeleteBoardConfirmationDialog(
            boardTitle = board.title,
            onDismiss = onDeleteBoardDismiss,
            onConfirm = onDeleteBoardConfirm
        )
    }
    
    if (showExportMessage) {
        AlertDialog(
            onDismissRequest = onExportMessageDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Export Board") },
            text = { 
                Text("Board export functionality will be available in a future update. This feature will allow you to export your board data in various formats.")
            },
            confirmButton = {
                TextButton(onClick = onExportMessageDismiss) {
                    Text("OK")
                }
            }
        )
    }
    
    if (showToggleRemindersMessage) {
        AlertDialog(
            onDismissRequest = onToggleRemindersMessageDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Due Date Reminders") },
            text = { 
                Text("Due date reminder settings will be available in a future update. This feature will allow you to manage notifications for card due dates.")
            },
            confirmButton = {
                TextButton(onClick = onToggleRemindersMessageDismiss) {
                    Text("OK")
                }
            }
        )
    }
    
    // Pending sync sheet
    PendingSyncSheet(
        isVisible = showPendingSyncSheet,
        pendingItems = pendingSyncItems,
        onDismiss = onPendingSyncDismiss,
        onSyncAll = onSyncAll
    )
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
                ),
                DeckPreviewData.sampleBoard.copy(
                    id = 5,
                    title = "Archived Board",
                    color = "#ff9800",
                    archived = true
                )
            ),
            searchQuery = "",
            isLoading = false,
            error = null,
            showArchived = false,
            pendingSyncCount = 3,
            boardsWithPendingSync = setOf(1, 4), // Sample boards with pending sync
            showCreateBoardDialog = false,
            editingBoard = null,
            cloningBoard = null,
            boardToDelete = null,
            showExportMessage = false,
            showToggleRemindersMessage = false,
            showPendingSyncSheet = false,
            pendingSyncItems = emptyList(),
            onSearchQueryChange = {},
            onToggleShowArchived = {},
            onBoardClick = {},
            onBackClick = {},
            onAddBoardClick = {},
            onPendingSyncClick = {},
            onPendingSyncDismiss = {},
            onSyncAll = {},
            onCreateBoardDismiss = {},
            onCreateBoard = { _, _ -> },
            onEditBoardDismiss = {},
            onEditBoard = { _, _ -> },
            onCloneBoardDismiss = {},
            onCloneBoard = { _, _ -> },
            onDeleteBoardDismiss = {},
            onDeleteBoardConfirm = {},
            onExportMessageDismiss = {},
            onToggleRemindersMessageDismiss = {},
            onRetry = {},
            onBoardMenuAction = { _, _ -> }
        )
    }
}
