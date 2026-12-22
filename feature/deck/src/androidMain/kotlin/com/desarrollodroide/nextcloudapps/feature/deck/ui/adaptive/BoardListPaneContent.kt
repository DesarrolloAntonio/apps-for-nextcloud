package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.BoardListContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CloneBoardOptions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.DeleteBoardConfirmationDialog
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.EditBoardDialog
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.PendingSyncSheet
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppCreateFab
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.ui.R as UiR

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
    isRefreshing: Boolean = false,
    error: String?,
    showArchived: Boolean,
    pendingSyncCount: Int,
    boardsWithPendingSync: Set<Int>,
    pendingSyncItems: List<PendingSyncOperation>,
    selectedBoardId: Int?,
    isUpcomingSelected: Boolean = false,
    isExpanded: Boolean = false,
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
    onSyncAll: () -> Unit,
    onDiscardItem: (PendingSyncOperation) -> Unit,
    onRefresh: () -> Unit,
    onErrorShown: () -> Unit
) {
    // Dialog states
    var showCreateBoardDialog by rememberSaveable { mutableStateOf(false) }
    var editingBoard by remember { mutableStateOf<Board?>(null) }
    var cloningBoard by remember { mutableStateOf<Board?>(null) }
    var boardToDelete by remember { mutableStateOf<Board?>(null) }
    var showPendingSyncSheet by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    val backdropBlur = rememberBackdropBlurState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BackdropBlurTopBar(state = backdropBlur) {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.deck_boards),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        },
                        navigationIcon = {
                            FilledIconButton(
                                onClick = onBackClick,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(UiR.string.common_back)
                                )
                            }
                        },
                        actions = {
                            // Also on a tablet, where the board pane leaves this button to the list. This counter
                            // covers the whole app; the one of the board only has the lists and cards of the open one
                            // (`observePendingSyncCountForBoard`), so it would hide a board renamed or deleted
                            // offline, or a label.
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
                                    FilledIconButton(
                                        onClick = { showPendingSyncSheet = true },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudSync,
                                            contentDescription = stringResource(R.string.deck_pending_sync)
                                        )
                                    }
                                }
                            }

                            // On the phone this is a FAB; on a tablet the FAB would fall INSIDE the list pane, covering
                            // rows, and there is plenty of room up here.
                            if (isExpanded) {
                                FilledIconButton(
                                    onClick = { showCreateBoardDialog = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = stringResource(R.string.deck_add_board)
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent
                        )
                    )
                }
                }
            },
            floatingActionButton = {
                if (!isExpanded) {
                    AppCreateFab(
                        contentDescription = stringResource(R.string.deck_add_board),
                        onClick = { showCreateBoardDialog = true }
                    )
                }
            },
        ) { paddingValues ->
            val topInset = paddingValues.calculateTopPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (backdropBlur.isSupported) 0.dp else topInset)
                    .backdropBlurSource(backdropBlur)
            ) {
                BoardListContent(
                    boards = boards,
                    searchQuery = searchQuery,
                    onSearchQueryChange = onSearchQueryChange,
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    error = error,
                    showArchived = showArchived,
                    boardsWithPendingSync = boardsWithPendingSync,
                    selectedBoardId = selectedBoardId,
                    isUpcomingSelected = isUpcomingSelected,
                    topPadding = if (backdropBlur.isSupported) topInset else 0.dp,
                    bottomPadding = if (isExpanded) 0.dp else 88.dp, // room for the FAB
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
                    onRefresh = onRefresh,
                    onAddBoardClick = { showCreateBoardDialog = true },
                    onRetry = onRefresh,
                    onErrorShown = onErrorShown,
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
        },
        onDiscardItem = onDiscardItem
    )
}
