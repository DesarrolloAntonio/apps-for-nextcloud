package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardListContent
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
import com.desarrollodroide.nextcloudapps.model.deck.Board
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun BoardListScreen(
    viewModel: BoardsListViewModel,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit = {},
    onUpcomingCardsClick: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val pendingSyncOperations by viewModel.pendingSyncItems.collectAsStateWithLifecycle()
    var showCreateBoardDialog by remember { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<Board?>(null) }
    var cloningBoard by remember { mutableStateOf<Board?>(null) }
    var boardToDelete by remember { mutableStateOf<Board?>(null) }
    var showPendingSyncSheet by remember { mutableStateOf(false) }
    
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
        showPendingSyncSheet = showPendingSyncSheet,
        pendingSyncItems = pendingSyncItems,
        onSearchQueryChange = { viewModel.updateSearchQuery(it) },
        onToggleShowArchived = { viewModel.toggleShowArchived() },
        onBoardClick = onBoardClick,
        onBackClick = onBackClick,
        onUpcomingCardsClick = onUpcomingCardsClick,
        onAddBoardClick = { showCreateBoardDialog = true },
        onPendingSyncClick = { showPendingSyncSheet = true },
        onPendingSyncDismiss = { showPendingSyncSheet = false },
        onSyncAll = { 
            viewModel.syncAll()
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
        onRetry = { viewModel.loadBoards() },
        onErrorShown = { viewModel.clearError() },
        onBoardMenuAction = { board, action ->
            when (action) {
                BoardMenuAction.Details -> onBoardClick(board.id)
                BoardMenuAction.ShowDetails -> onBoardDetailsClick(board.id)
                BoardMenuAction.Edit -> editingBoard = board
                BoardMenuAction.Clone -> cloningBoard = board
                BoardMenuAction.Archive -> viewModel.archiveBoard(board.id)
                BoardMenuAction.Unarchive -> viewModel.unarchiveBoard(board.id)
                BoardMenuAction.Delete -> boardToDelete = board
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
    showPendingSyncSheet: Boolean,
    pendingSyncItems: List<PendingSyncItem>,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowArchived: () -> Unit,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onUpcomingCardsClick: () -> Unit,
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
    onRetry: () -> Unit,
    onErrorShown: () -> Unit,
    onBoardMenuAction: (Board, BoardMenuAction) -> Unit
) {
    // State to track scroll and show/hide FAB
    var showFab by remember { mutableStateOf(true) }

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
        // Background gradient
        GradientBackground()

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
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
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
                                            imageVector = Icons.Outlined.CloudSync,
                                            contentDescription = "Pending sync",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                            
                            IconButton(onClick = { /* TODO: Navigate to settings */ }) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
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
                                Icons.Outlined.Search,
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
                            imageVector = Icons.Outlined.Add,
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
                BoardListContent(
                    boards = boards,
                    searchQuery = searchQuery,
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    error = error,
                    showArchived = showArchived,
                    boardsWithPendingSync = boardsWithPendingSync,
                    onBoardClick = onBoardClick,
                    onBoardMenuAction = onBoardMenuAction,
                    onUpcomingCardsClick = onUpcomingCardsClick,
                    onToggleShowArchived = onToggleShowArchived,
                    onRefresh = {
                        isRefreshing = true
                        onRetry()
                    },
                    onAddBoardClick = onAddBoardClick,
                    onRetry = onRetry,
                    onErrorShown = onErrorShown,
                    onScrollDirectionChanged = { isScrollingUp ->
                        showFab = isScrollingUp
                    },
                    snackbarHostState = snackbarHostState
                )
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
            boardsWithPendingSync = setOf(1, 4),
            showCreateBoardDialog = false,
            editingBoard = null,
            cloningBoard = null,
            boardToDelete = null,
            showPendingSyncSheet = false,
            pendingSyncItems = emptyList(),
            onSearchQueryChange = {},
            onToggleShowArchived = {},
            onBoardClick = {},
            onBackClick = {},
            onUpcomingCardsClick = {},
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
            onRetry = {},
            onErrorShown = {},
            onBoardMenuAction = { _, _ -> }
        )
    }
}
