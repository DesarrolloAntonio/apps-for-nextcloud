package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardListContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteBoardConfirmationDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Board

/**
 * Content for the list pane in the adaptive layout.
 * Contains the TopAppBar, SearchBar, BoardListContent, FAB, and all dialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardListPaneContent(
    boards: List<Board>,
    searchQuery: String,
    isLoading: Boolean,
    error: String?,
    showArchived: Boolean,
    pendingSyncCount: Int,
    boardsWithPendingSync: Set<Int>,
    pendingSyncItems: List<PendingSyncItem>,
    selectedBoardId: Int?,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowArchived: () -> Unit,
    onBoardClick: (Int) -> Unit,
    onBackClick: () -> Unit,
    onUpcomingCardsClick: () -> Unit,
    onBoardDetailsClick: (Int) -> Unit,
    onCreateBoard: (String, String) -> Unit,
    onEditBoard: (Int, String) -> Unit,
    onCloneBoard: (Int, CloneBoardOptions) -> Unit,
    onArchiveBoard: (Int) -> Unit,
    onUnarchiveBoard: (Int) -> Unit,
    onDeleteBoard: (Int) -> Unit,
    onSyncPendingClick: (Boolean) -> Unit,
    onSyncAll: () -> Unit,
    onRefresh: () -> Unit,
    onErrorShown: () -> Unit
) {
    // Dialog states
    var showCreateBoardDialog by remember { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<Board?>(null) }
    var cloningBoard by remember { mutableStateOf<Board?>(null) }
    var boardToDelete by remember { mutableStateOf<Board?>(null) }
    var showPendingSyncSheet by remember { mutableStateOf(false) }

    // State for FAB visibility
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

    // Clear focus and hide keyboard when this composable is first displayed
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusManager.clearFocus()
        keyboardController?.hide()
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
                                    IconButton(onClick = { showPendingSyncSheet = true }) {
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

                    // Search bar with controlled focus to prevent auto-focus on screen entry
                    // searchCanFocus starts as false and becomes true after initial composition
                    var searchCanFocus by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        // Small delay to allow initial composition without focus
                        kotlinx.coroutines.delay(300)
                        searchCanFocus = true
                    }

                    TextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                            .focusProperties { canFocus = searchCanFocus },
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
                        trailingIcon = {
                            // Show clear button when there's text
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    onSearchQueryChange("")
                                    focusManager.clearFocus()
                                }) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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
                        onClick = { showCreateBoardDialog = true },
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
                    selectedBoardId = selectedBoardId,
                    onBoardClick = onBoardClick,
                    onBoardMenuAction = { board, action ->
                        when (action) {
                            BoardMenuAction.Details -> onBoardClick(board.id)
                            BoardMenuAction.ShowDetails -> onBoardDetailsClick(board.id)
                            BoardMenuAction.Edit -> editingBoard = board
                            BoardMenuAction.Clone -> cloningBoard = board
                            BoardMenuAction.Archive -> onArchiveBoard(board.id)
                            BoardMenuAction.Unarchive -> onUnarchiveBoard(board.id)
                            BoardMenuAction.Delete -> boardToDelete = board
                        }
                    },
                    onUpcomingCardsClick = onUpcomingCardsClick,
                    onToggleShowArchived = onToggleShowArchived,
                    onRefresh = {
                        isRefreshing = true
                        onRefresh()
                    },
                    onAddBoardClick = { showCreateBoardDialog = true },
                    onRetry = onRefresh,
                    onErrorShown = onErrorShown,
                    onScrollDirectionChanged = { isScrollingUp ->
                        showFab = isScrollingUp
                    },
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }

    // Dialogs
    if (showCreateBoardDialog) {
        CreateBoardDialog(
            onDismiss = { showCreateBoardDialog = false },
            onCreate = { title, color ->
                onCreateBoard(title, color)
                showCreateBoardDialog = false
            }
        )
    }

    editingBoard?.let { board ->
        EditBoardDialog(
            currentTitle = board.title,
            onDismiss = { editingBoard = null },
            onConfirm = { newTitle ->
                onEditBoard(board.id, newTitle)
                editingBoard = null
            }
        )
    }

    cloningBoard?.let { board: Board ->
        CloneBoardDialog(
            boardTitle = board.title,
            onDismiss = { cloningBoard = null },
            onClone = { options: CloneBoardOptions ->
                onCloneBoard(board.id, options)
                cloningBoard = null
            }
        )
    }

    boardToDelete?.let { board ->
        DeleteBoardConfirmationDialog(
            boardTitle = board.title,
            onDismiss = { boardToDelete = null },
            onConfirm = {
                onDeleteBoard(board.id)
                boardToDelete = null
            }
        )
    }

    // Pending sync sheet
    PendingSyncSheet(
        isVisible = showPendingSyncSheet,
        pendingItems = pendingSyncItems,
        onDismiss = { showPendingSyncSheet = false },
        onSyncAll = {
            onSyncAll()
            showPendingSyncSheet = false
        }
    )
}
