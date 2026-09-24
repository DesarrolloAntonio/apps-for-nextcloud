package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    onSyncPendingClick: (Boolean) -> Unit,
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
                                text = "Boards",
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
                                    contentDescription = "Back"
                                )
                            }
                        },
                        actions = {
                            // QA-A13-06: esto estaba escondido en tablet «porque ya está en el
                            // panel del tablero», y no es lo mismo: el del tablero cuenta SÓLO las
                            // columnas y tarjetas del tablero abierto
                            // (`observePendingSyncCountForBoard`). Con un tablero renombrado o
                            // borrado sin red —o una etiqueta— el contador de allí es 0, el botón
                            // no sale, y en la tablet no quedaba NINGUNA forma de ver esa cola ni
                            // de descartarla. Aquí el contador es el de toda la app.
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
                                            contentDescription = "Pending sync"
                                        )
                                    }
                                }
                            }

                            // AND-51: en el teléfono esto es un FAB; en tablet el FAB caería DENTRO
                            // del panel de lista, tapando filas, y aquí arriba sobra sitio.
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
                                        contentDescription = "Add board"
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
                        contentDescription = "Add board",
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
                    bottomPadding = if (isExpanded) 0.dp else 88.dp, // AND-51: hueco para el FAB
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
